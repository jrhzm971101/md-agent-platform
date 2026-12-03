package com.md.agentplatform.server.permission;

import com.md.agentplatform.server.agent.AgentDefinition;
import com.md.agentplatform.server.agent.AgentDefinitionResolver;
import com.md.agentplatform.server.agent.AgentManager;
import com.md.agentplatform.server.agent.ToolCatalog;
import com.md.agentplatform.server.agent.ToolMeta;
import com.md.agentplatform.server.toolgroup.ToolGroupSpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 权限规则变化后的 Agent 定向重载。
 *
 * <p>权限上下文在 Agent 装配时编译并随实例缓存，规则 CRUD 只写数据库不会自动改变
 * 已运行实例。本服务负责在规则提交后找出有效工具与 Tool/ToolGroup 目标相交的
 * Agent，并只重建这些实例。
 *
 * <p>ToolGroup 目标与 {@link RuleContextCompiler} 保持同一语义：直接绑定的工具优先，
 * 组规则只作用于该组中未被 Agent 直接声明的成员。
 */
@Service
public class PermissionRuleReloadService {

    private static final Logger log = LoggerFactory.getLogger(PermissionRuleReloadService.class);
    private static final String TARGET_TOOL = "TOOL";
    private static final String TARGET_TOOL_GROUP = "TOOL_GROUP";

    private final AgentDefinitionResolver definitionResolver;
    private final AgentManager agentManager;
    private final ToolCatalog toolCatalog;

    public PermissionRuleReloadService(
            AgentDefinitionResolver definitionResolver,
            AgentManager agentManager,
            ToolCatalog toolCatalog) {
        this.definitionResolver = definitionResolver;
        this.agentManager = agentManager;
        this.toolCatalog = toolCatalog;
    }

    /**
     * 重载受目标集合影响且当前已装配的 Agent。
     *
     * @param targets 规则变更前后目标的并集；删除规则时传删除前目标，更新规则时传旧新并集
     * @return 已重建 Agent 与失败详情；重载失败不回滚已经提交的规则变更
     */
    public ReloadResult reloadAffected(Collection<PermissionRuleTargetRef> targets) {
        Set<String> toolTargets = new LinkedHashSet<>();
        Set<String> groupTargets = new LinkedHashSet<>();
        if (targets != null) {
            for (PermissionRuleTargetRef target : targets) {
                if (target == null || target.targetKey() == null) {
                    continue;
                }
                if (TARGET_TOOL.equalsIgnoreCase(target.targetType())) {
                    toolTargets.add(target.targetKey());
                } else if (TARGET_TOOL_GROUP.equalsIgnoreCase(target.targetType())) {
                    groupTargets.add(target.targetKey());
                }
            }
        }
        if (toolTargets.isEmpty() && groupTargets.isEmpty()) {
            return new ReloadResult(List.of(), List.of());
        }

        List<String> reloaded = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        try {
            Map<String, List<ToolMeta>> catalog = toolCatalog.groupedByBeanName();
            for (AgentDefinition definition : definitionResolver.resolveAll()) {
                if (!agentManager.exists(definition.getName())
                        || !affects(definition, catalog, toolTargets, groupTargets)) {
                    continue;
                }
                try {
                    if (agentManager.reloadIfPresent(definition.getName()) != null) {
                        reloaded.add(definition.getName());
                    }
                } catch (Exception e) {
                    log.error("[PermissionRule] 规则变更后重建 Agent 失败: {} — {}",
                            definition.getName(), e.getMessage(), e);
                    failures.add(definition.getName() + ": " + e.getMessage());
                }
            }
        } catch (Exception e) {
            // 规则已经落库，不能因为运行期重载失败把接口伪装成“保存失败”。
            log.error("[PermissionRule] 定位受影响 Agent 失败，规则已保存但实例可能仍是旧权限: {}",
                    e.getMessage(), e);
            failures.add("定位受影响 Agent 失败: " + e.getMessage());
        }

        log.info("[PermissionRule] 规则变更后定向重载完成: tools={} groups={} reloaded={} failures={}",
                toolTargets, groupTargets, reloaded, failures);
        return new ReloadResult(List.copyOf(reloaded), List.copyOf(failures));
    }

    private static boolean affects(
            AgentDefinition definition,
            Map<String, List<ToolMeta>> catalog,
            Set<String> toolTargets,
            Set<String> groupTargets) {
        Set<String> effectiveTools = new LinkedHashSet<>();
        for (String beanName : definition.getTools()) {
            for (ToolMeta meta : catalog.getOrDefault(beanName, List.of())) {
                effectiveTools.add(meta.name());
            }
        }
        if (effectiveTools.stream().anyMatch(toolTargets::contains)) {
            return true;
        }

        Set<String> directBeans = new LinkedHashSet<>(definition.getDirectTools());
        for (ToolGroupSpec group : definition.getToolGroups()) {
            if (!groupTargets.contains(group.groupKey())) {
                continue;
            }
            for (String beanName : group.toolBeanNames()) {
                if (!directBeans.contains(beanName)
                        && !catalog.getOrDefault(beanName, List.of()).isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 定向重载结果。
     *
     * @param reloadedAgents 成功替换的运行时实例
     * @param failures       单个 Agent 或受影响范围定位失败；不回滚规则写入
     */
    public record ReloadResult(List<String> reloadedAgents, List<String> failures) {
    }
}
