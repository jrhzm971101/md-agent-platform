package com.md.agentplatform.server.permission;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.md.agentplatform.server.agent.ToolCatalog;
import com.md.agentplatform.server.agent.ToolMeta;
import com.md.agentplatform.server.controlplane.store.ControlPlaneValidationException;
import com.md.agentplatform.server.controlplane.store.entity.PermissionRuleEntity;
import com.md.agentplatform.server.controlplane.store.entity.PermissionRuleTargetEntity;
import com.md.agentplatform.server.controlplane.store.entity.ToolGroupEntity;
import com.md.agentplatform.server.controlplane.store.mapper.PermissionRuleMapper;
import com.md.agentplatform.server.controlplane.store.mapper.PermissionRuleTargetMapper;
import com.md.agentplatform.server.controlplane.store.mapper.ToolGroupMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * PermissionRule 配置管理。
 *
 * <p>本类负责规则与目标的持久化、校验和 CRUD；事务提交后的 Agent 定向重载由
 * {@link PermissionRuleReloadService} 负责，避免缓存实例继续使用旧 PermissionContext。
 */
@Service
public class PermissionRuleAdminService {

    private static final Logger log = LoggerFactory.getLogger(PermissionRuleAdminService.class);
    private static final Pattern RULE_KEY = Pattern.compile("[A-Za-z0-9_-]{1,128}");
    private static final Set<String> BEHAVIORS = Set.of("ALLOW", "ASK", "DENY");
    private static final String TARGET_TOOL = "TOOL";
    private static final String TARGET_TOOL_GROUP = "TOOL_GROUP";
    private static final Set<String> TARGET_TYPES = Set.of(TARGET_TOOL, TARGET_TOOL_GROUP);

    private final PermissionRuleMapper ruleMapper;
    private final PermissionRuleTargetMapper targetMapper;
    private final ToolGroupMapper toolGroupMapper;
    private final ToolCatalog toolCatalog;

    public PermissionRuleAdminService(
            PermissionRuleMapper ruleMapper,
            PermissionRuleTargetMapper targetMapper,
            ToolGroupMapper toolGroupMapper,
            ToolCatalog toolCatalog) {
        this.ruleMapper = ruleMapper;
        this.targetMapper = targetMapper;
        this.toolGroupMapper = toolGroupMapper;
        this.toolCatalog = toolCatalog;
    }

    public List<PermissionRuleView> list() {
        List<PermissionRuleEntity> rules = ruleMapper.selectList(
                Wrappers.<PermissionRuleEntity>lambdaQuery()
                        .orderByDesc(PermissionRuleEntity::getUpdatedAtMs)
                        .orderByAsc(PermissionRuleEntity::getRuleKey));
        if (rules.isEmpty()) {
            return List.of();
        }
        Set<String> keys = new LinkedHashSet<>();
        for (PermissionRuleEntity rule : rules) {
            keys.add(rule.getRuleKey());
        }
        Map<String, List<PermissionRuleTargetRef>> targets = targetsByRule(keys);
        List<PermissionRuleView> result = new ArrayList<>(rules.size());
        for (PermissionRuleEntity rule : rules) {
            result.add(toView(rule, targets.getOrDefault(rule.getRuleKey(), List.of())));
        }
        return result;
    }

    public PermissionRuleView find(String ruleKey) {
        String key = normalizeKey(ruleKey);
        if (key == null) {
            return null;
        }
        PermissionRuleEntity rule = ruleMapper.selectById(key);
        return rule == null ? null : toView(rule, targetsByRule(List.of(key)).getOrDefault(key, List.of()));
    }

    /** @return false = ruleKey 已存在 */
    @Transactional
    public boolean create(PermissionRuleUpsert input, String operator) {
        Normalized normalized = normalizeAndValidate(input, null);
        if (ruleMapper.selectById(normalized.ruleKey()) != null) {
            return false;
        }
        long now = System.currentTimeMillis();
        String actor = actor(operator);
        PermissionRuleEntity rule = new PermissionRuleEntity();
        rule.setRuleKey(normalized.ruleKey());
        rule.setDisplayName(normalized.displayName());
        rule.setDescription(normalized.description());
        rule.setBehavior(normalized.behavior());
        rule.setRuleContent(normalized.ruleContent());
        rule.setEnabled(normalized.enabled());
        rule.setVersion(1);
        rule.setCreatedAtMs(now);
        rule.setUpdatedAtMs(now);
        rule.setCreatedBy(actor);
        rule.setUpdatedBy(actor);
        ruleMapper.insert(rule);
        replaceTargets(normalized.ruleKey(), normalized.targets());
        log.info("[PermissionRule] 新建 {} behavior={} targetCount={} operator={}",
                normalized.ruleKey(), normalized.behavior(), normalized.targets().size(), actor);
        return true;
    }

    /** @return false = ruleKey 不存在 */
    @Transactional
    public boolean update(String ruleKey, PermissionRuleUpsert input, String operator) {
        String key = normalizeKey(ruleKey);
        PermissionRuleEntity current = key == null ? null : ruleMapper.selectById(key);
        if (current == null) {
            return false;
        }
        Normalized normalized = normalizeAndValidate(input, key);
        current.setDisplayName(normalized.displayName());
        current.setDescription(normalized.description());
        current.setBehavior(normalized.behavior());
        current.setRuleContent(normalized.ruleContent());
        current.setEnabled(normalized.enabled());
        current.setVersion(current.getVersion() == null ? 2 : current.getVersion() + 1);
        current.setUpdatedAtMs(System.currentTimeMillis());
        current.setUpdatedBy(actor(operator));
        ruleMapper.updateById(current);
        replaceTargets(key, normalized.targets());
        log.info("[PermissionRule] 保存 {} behavior={} targetCount={} operator={}",
                key, normalized.behavior(), normalized.targets().size(), actor(operator));
        return true;
    }

    @Transactional
    public void delete(String ruleKey) {
        String key = normalizeKey(ruleKey);
        if (key == null || ruleMapper.selectById(key) == null) {
            throw new ControlPlaneValidationException("权限规则不存在: " + ruleKey);
        }
        targetMapper.deleteByRuleKey(key);
        ruleMapper.deleteById(key);
        log.info("[PermissionRule] 删除 {}", key);
    }

    private Normalized normalizeAndValidate(PermissionRuleUpsert input, String authoritativeKey) {
        if (input == null) {
            throw new ControlPlaneValidationException("权限规则请求体不能为空");
        }
        List<String> problems = new ArrayList<>();
        String ruleKey = authoritativeKey == null ? normalizeKey(input.ruleKey()) : authoritativeKey;
        if (ruleKey == null) {
            problems.add("rule-key 不能为空，且只允许字母、数字、下划线、连字符，最长 128");
        }
        String displayName = trim(input.displayName());
        if (displayName == null) {
            problems.add("展示名不能为空");
        }
        String behavior = normalizeBehavior(input.behavior());
        if (behavior == null) {
            problems.add("behavior 只能是 ALLOW、ASK 或 DENY");
        }
        List<PermissionRuleTargetEntity> targets = normalizeTargets(input.targets(), problems);
        String ruleContent = trim(input.ruleContent());
        boolean hasGroupTarget = targets.stream()
                .anyMatch(target -> TARGET_TOOL_GROUP.equals(target.getTargetType()));
        if (hasGroupTarget && ruleContent != null) {
            problems.add("包含 ToolGroup 目标的规则不能配置 rule-content；参数规则请只绑定 Tool");
        } else if (ruleContent != null) {
            try {
                RuleContentMatcher.validate(ruleContent);
            } catch (IllegalArgumentException e) {
                problems.add(e.getMessage());
            }
        }
        if (!problems.isEmpty()) {
            throw new ControlPlaneValidationException(problems);
        }
        return new Normalized(
                ruleKey,
                displayName,
                trim(input.description()),
                behavior,
                ruleContent,
                input.enabled() == null || input.enabled(),
                targets);
    }

    private List<PermissionRuleTargetEntity> normalizeTargets(
            List<PermissionRuleTargetRef> input,
            List<String> problems) {
        if (input == null || input.isEmpty()) {
            problems.add("至少绑定一个 Tool 或 ToolGroup 目标");
            return List.of();
        }
        Set<String> tools = new LinkedHashSet<>();
        for (ToolMeta tool : toolCatalog.list()) {
            tools.add(tool.name());
        }
        Set<String> seen = new LinkedHashSet<>();
        List<PermissionRuleTargetEntity> result = new ArrayList<>();
        for (PermissionRuleTargetRef target : input) {
            if (target == null) {
                continue;
            }
            String type = normalizeTargetType(target.targetType());
            String key = trim(target.targetKey());
            if (type == null) {
                problems.add("target-type 只能是 TOOL 或 TOOL_GROUP");
                continue;
            }
            if (key == null) {
                problems.add("target-key 不能为空");
                continue;
            }
            if (!seen.add(type + '\u0000' + key)) {
                continue;
            }
            if (TARGET_TOOL.equals(type) && !tools.contains(key)) {
                problems.add("工具不存在或没有 @Tool 方法: " + key);
                continue;
            }
            if (TARGET_TOOL_GROUP.equals(type)) {
                ToolGroupEntity group = toolGroupMapper.selectById(key);
                if (group == null) {
                    problems.add("工具组不存在: " + key);
                    continue;
                }
            }
            PermissionRuleTargetEntity row = new PermissionRuleTargetEntity();
            row.setTargetType(type);
            row.setTargetKey(key);
            result.add(row);
        }
        if (result.isEmpty() && problems.isEmpty()) {
            problems.add("至少绑定一个有效目标");
        }
        return List.copyOf(result);
    }

    private void replaceTargets(String ruleKey, List<PermissionRuleTargetEntity> targets) {
        targetMapper.deleteByRuleKey(ruleKey);
        for (PermissionRuleTargetEntity target : targets) {
            target.setRuleKey(ruleKey);
            targetMapper.insert(target);
        }
    }

    private Map<String, List<PermissionRuleTargetRef>> targetsByRule(Collection<String> ruleKeys) {
        Map<String, List<PermissionRuleTargetRef>> grouped = new LinkedHashMap<>();
        for (PermissionRuleTargetEntity target : targetMapper.findByRuleKeys(ruleKeys)) {
            grouped.computeIfAbsent(target.getRuleKey(), ignored -> new ArrayList<>())
                    .add(new PermissionRuleTargetRef(target.getTargetType(), target.getTargetKey()));
        }
        return grouped;
    }

    private static PermissionRuleView toView(
            PermissionRuleEntity rule,
            List<PermissionRuleTargetRef> targets) {
        return new PermissionRuleView(
                rule.getRuleKey(),
                rule.getDisplayName(),
                rule.getDescription(),
                rule.getBehavior(),
                rule.getRuleContent(),
                Boolean.TRUE.equals(rule.getEnabled()),
                rule.getVersion() == null ? 1 : rule.getVersion(),
                List.copyOf(targets),
                rule.getCreatedAtMs(),
                rule.getUpdatedAtMs(),
                rule.getCreatedBy(),
                rule.getUpdatedBy());
    }

    private static String normalizeKey(String raw) {
        String value = trim(raw);
        return value != null && RULE_KEY.matcher(value).matches() ? value : null;
    }

    private static String normalizeBehavior(String raw) {
        String value = trim(raw);
        if (value == null) {
            return null;
        }
        String normalized = value.toUpperCase(Locale.ROOT);
        return BEHAVIORS.contains(normalized) ? normalized : null;
    }

    private static String normalizeTargetType(String raw) {
        String value = trim(raw);
        if (value == null) {
            return null;
        }
        String normalized = value.toUpperCase(Locale.ROOT);
        return TARGET_TYPES.contains(normalized) ? normalized : null;
    }

    private static String trim(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
    }

    private static String actor(String raw) {
        return raw == null || raw.isBlank() ? "console" : raw.trim();
    }

    private record Normalized(
            String ruleKey,
            String displayName,
            String description,
            String behavior,
            String ruleContent,
            boolean enabled,
            List<PermissionRuleTargetEntity> targets) {
    }
}
