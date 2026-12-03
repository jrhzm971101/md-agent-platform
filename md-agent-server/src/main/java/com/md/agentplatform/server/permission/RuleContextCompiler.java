package com.md.agentplatform.server.permission;

import com.md.agentplatform.server.agent.AgentDefinition;
import com.md.agentplatform.server.agent.ToolCatalog;
import com.md.agentplatform.server.agent.ToolMeta;
import com.md.agentplatform.server.toolgroup.ToolGroupSpec;
import io.agentscope.core.permission.PermissionBehavior;
import io.agentscope.core.permission.PermissionContextState;
import io.agentscope.core.permission.PermissionMode;
import io.agentscope.core.permission.PermissionRule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 将数据库 PermissionRule 编译为 AgentScope PermissionContextState。
 *
 * <p>ToolGroup 规则会展开为对成员 Tool 的规则。与 Agent 直接绑定的工具发生重叠时，
 * 直接绑定优先：不把该工具加入 SkillToolGroup，也不应用对应 ToolGroup 规则。
 */
@Component
public class RuleContextCompiler {

    private static final Logger log = LoggerFactory.getLogger(RuleContextCompiler.class);

    private final PermissionRuleAdminService ruleService;
    private final ToolCatalog toolCatalog;
    /**
     * 每个 Agent 最近一次编译出的基础权限上下文。
     *
     * <p>ReAct 会把 PermissionContext 随会话状态持久化，已有会话再次加载时优先使用状态库中的旧值。
     * 这里保留装配期结果，供每次调用前增量同步已有会话，避免规则变更后只有新会话生效。
     */
    private final Map<String, PermissionContextState> latestContexts = new ConcurrentHashMap<>();

    public RuleContextCompiler(PermissionRuleAdminService ruleService, ToolCatalog toolCatalog) {
        this.ruleService = ruleService;
        this.toolCatalog = toolCatalog;
    }

    public CompiledAgentPermission compile(AgentDefinition definition) {
        PermissionMode mode = parseMode(definition.getPermissionMode());
        Map<String, List<ToolMeta>> catalog = toolCatalog.groupedByBeanName();
        Map<String, ToolAccumulator> tools = effectiveTools(definition, catalog);
        Map<String, List<RuleMatch>> matches = new LinkedHashMap<>();
        for (String toolName : tools.keySet()) {
            matches.put(toolName, new ArrayList<>());
        }

        for (PermissionRuleView rule : ruleService.list()) {
            if (!rule.enabled()) {
                continue;
            }
            applyDirectToolTarget(rule, matches);
            applyGroupTargets(rule, definition, tools, catalog, matches);
        }

        PermissionContextState.Builder context = PermissionContextState.builder().mode(mode);
        Map<String, List<String>> parameterRuleContents = new LinkedHashMap<>();
        List<ToolPermissionView> toolViews = new ArrayList<>();
        for (Map.Entry<String, ToolAccumulator> entry : tools.entrySet()) {
            String toolName = entry.getKey();
            ToolAccumulator tool = entry.getValue();
            List<RuleMatch> toolMatches = dedupe(matches.getOrDefault(toolName, List.of()));
            for (RuleMatch match : toolMatches) {
                PermissionBehavior behavior = parseBehavior(match.rule().behavior());
                PermissionRule permissionRule = new PermissionRule(
                        toolName,
                        match.rule().ruleContent(),
                        behavior,
                        match.rule().ruleKey());
                switch (behavior) {
                    case ALLOW -> context.addAllowRule(toolName, permissionRule);
                    case ASK -> context.addAskRule(toolName, permissionRule);
                    case DENY -> context.addDenyRule(toolName, permissionRule);
                    case PASSTHROUGH -> {
                        // 数据库 API 不接受 PASSTHROUGH，不会走到这里。
                    }
                }
                if (match.rule().ruleContent() != null && !match.rule().ruleContent().isBlank()) {
                    parameterRuleContents.computeIfAbsent(toolName, ignored -> new ArrayList<>())
                            .add(match.rule().ruleContent());
                }
            }
            toolViews.add(new ToolPermissionView(
                    toolName,
                    tool.beanName,
                    tool.directlyBound,
                    List.copyOf(tool.toolGroups),
                    toolMatches.stream().map(RuleMatch::toView).toList()));
        }
        AgentPermissionView preview = new AgentPermissionView(
                definition.getName(),
                mode.name(),
                List.copyOf(toolViews));
        PermissionContextState state = context.build();
        log.info("[Permission] Agent {} mode={} tools={} denyRules={} askRules={} allowRules={}",
                definition.getName(), mode, toolViews.size(),
                state.getDenyRules().size(), state.getAskRules().size(), state.getAllowRules().size());
        return new CompiledAgentPermission(state, preview, immutableContents(parameterRuleContents));
    }

    /** Agent 装配成功后发布运行期上下文；预览编译不会调用本方法。 */
    public void publishRuntimeContext(String agentName, PermissionContextState context) {
        latestContexts.put(agentName, context);
    }

    /** 返回当前 Agent 最近一次装配得到的权限上下文；尚未装配时返回 null。 */
    public PermissionContextState latestContext(String agentName) {
        return latestContexts.get(agentName);
    }

    /** Agent 被移除时同步释放策略缓存。 */
    public void evict(String agentName) {
        latestContexts.remove(agentName);
    }

    private void applyDirectToolTarget(
            PermissionRuleView rule,
            Map<String, List<RuleMatch>> matches) {
        for (PermissionRuleTargetRef target : rule.targets()) {
            if ("TOOL".equals(target.targetType()) && matches.containsKey(target.targetKey())) {
                matches.get(target.targetKey()).add(new RuleMatch(rule, "TOOL"));
            }
        }
    }

    private void applyGroupTargets(
            PermissionRuleView rule,
            AgentDefinition definition,
            Map<String, ToolAccumulator> tools,
            Map<String, List<ToolMeta>> catalog,
            Map<String, List<RuleMatch>> matches) {
        Set<String> directBeans = new LinkedHashSet<>(definition.getDirectTools());
        for (ToolGroupSpec group : definition.getToolGroups()) {
            boolean targeted = rule.targets().stream().anyMatch(
                    target -> "TOOL_GROUP".equals(target.targetType())
                            && group.groupKey().equals(target.targetKey()));
            if (!targeted) {
                continue;
            }
            for (String beanName : group.toolBeanNames()) {
                if (directBeans.contains(beanName)) {
                    continue;
                }
                for (ToolMeta meta : catalog.getOrDefault(beanName, List.of())) {
                    if (tools.containsKey(meta.name())) {
                        matches.get(meta.name()).add(new RuleMatch(rule, "TOOL_GROUP:" + group.groupKey()));
                    }
                }
            }
        }
    }

    private Map<String, ToolAccumulator> effectiveTools(
            AgentDefinition definition,
            Map<String, List<ToolMeta>> catalog) {
        Map<String, ToolAccumulator> tools = new LinkedHashMap<>();
        for (String beanName : definition.getDirectTools()) {
            for (ToolMeta meta : catalog.getOrDefault(beanName, List.of())) {
                addTool(tools, meta, true, null);
            }
        }
        for (ToolGroupSpec group : definition.getToolGroups()) {
            for (String beanName : group.toolBeanNames()) {
                for (ToolMeta meta : catalog.getOrDefault(beanName, List.of())) {
                    addTool(tools, meta, false, group.groupKey());
                }
            }
        }
        return tools;
    }

    private static void addTool(
            Map<String, ToolAccumulator> tools,
            ToolMeta meta,
            boolean direct,
            String groupKey) {
        if (meta == null) {
            return;
        }
        ToolAccumulator tool = tools.computeIfAbsent(
                meta.name(),
                ignored -> new ToolAccumulator(meta.name(), meta.beanName()));
        if (direct) {
            tool.directlyBound = true;
        }
        if (groupKey != null && !tool.toolGroups.contains(groupKey)) {
            tool.toolGroups.add(groupKey);
        }
    }

    private static List<RuleMatch> dedupe(List<RuleMatch> matches) {
        Map<String, RuleMatch> unique = new LinkedHashMap<>();
        for (RuleMatch match : matches) {
            unique.putIfAbsent(match.rule().ruleKey(), match);
        }
        return List.copyOf(unique.values());
    }

    private static Map<String, List<String>> immutableContents(
            Map<String, List<String>> contents) {
        Map<String, List<String>> copy = new LinkedHashMap<>();
        contents.forEach((key, values) -> copy.put(key, List.copyOf(values)));
        return Map.copyOf(copy);
    }

    private static PermissionMode parseMode(String raw) {
        if (raw == null || raw.isBlank()) {
            return PermissionMode.BYPASS;
        }
        try {
            return PermissionMode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            log.warn("[Permission] 非法 permissionMode={}，按 BYPASS 处理", raw);
            return PermissionMode.BYPASS;
        }
    }

    private static PermissionBehavior parseBehavior(String raw) {
        return PermissionBehavior.valueOf(raw.trim().toUpperCase(Locale.ROOT));
    }

    private static final class ToolAccumulator {
        private final String toolName;
        private final String beanName;
        private boolean directlyBound;
        private final LinkedHashSet<String> toolGroups = new LinkedHashSet<>();

        private ToolAccumulator(String toolName, String beanName) {
            this.toolName = toolName;
            this.beanName = beanName;
        }
    }

    private record RuleMatch(PermissionRuleView rule, String source) {
        private PermissionRuleMatchView toView() {
            return new PermissionRuleMatchView(
                    rule.ruleKey(),
                    rule.displayName(),
                    rule.behavior(),
                    rule.ruleContent(),
                    source);
        }
    }
}
