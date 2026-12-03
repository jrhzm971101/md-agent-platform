package com.md.agentplatform.server.toolgroup;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.md.agentplatform.server.agent.ToolCatalog;
import com.md.agentplatform.server.agent.ToolMeta;
import com.md.agentplatform.server.controlplane.store.ControlPlaneValidationException;
import com.md.agentplatform.server.controlplane.store.entity.AgentToolGroupEntity;
import com.md.agentplatform.server.controlplane.store.entity.SkillMetaEntity;
import com.md.agentplatform.server.controlplane.store.entity.ToolGroupEntity;
import com.md.agentplatform.server.controlplane.store.entity.ToolGroupMemberEntity;
import com.md.agentplatform.server.controlplane.store.mapper.AgentToolGroupMapper;
import com.md.agentplatform.server.controlplane.store.mapper.SkillMetaMapper;
import com.md.agentplatform.server.controlplane.store.mapper.ToolGroupMapper;
import com.md.agentplatform.server.controlplane.store.mapper.ToolGroupMemberMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 工具组治理服务。
 *
 * <p>职责边界只有两件事：
 * <ol>
 *   <li>维护工具组本身；</li>
 *   <li>整体替换组内工具成员。</li>
 * </ol>
 *
 * <p>Agent 与工具组的绑定归 Agent 域维护，保存入口是 AgentDefinitionBundle。
 * 本服务只保留一条反向查询用于删除保护。
 *
 * <p>Agent 仍可通过 {@code md_agent_ref.tools} 直接挂工具。两条来源不互斥，
 * 装配期由 {@code AgentDefinitionResolver} 取并集并去重。
 */
@Service
public class ToolGroupAdminService {

    private static final Logger log = LoggerFactory.getLogger(ToolGroupAdminService.class);
    private static final Pattern GROUP_KEY = Pattern.compile("[A-Za-z0-9_-]{1,128}");

    private final ToolGroupMapper groupMapper;
    private final ToolGroupMemberMapper memberMapper;
    private final AgentToolGroupMapper agentBindingMapper;
    private final SkillMetaMapper skillMetaMapper;
    private final ToolCatalog toolCatalog;

    public ToolGroupAdminService(
            ToolGroupMapper groupMapper,
            ToolGroupMemberMapper memberMapper,
            AgentToolGroupMapper agentBindingMapper,
            SkillMetaMapper skillMetaMapper,
            ToolCatalog toolCatalog) {
        this.groupMapper = groupMapper;
        this.memberMapper = memberMapper;
        this.agentBindingMapper = agentBindingMapper;
        this.skillMetaMapper = skillMetaMapper;
        this.toolCatalog = toolCatalog;
    }

    /** 列表按最近修改倒序；成员与绑定通过批量查询组装，避免每组两次 N+1。 */
    public List<ToolGroupViews.ToolGroupView> list() {
        List<ToolGroupEntity> groups = groupMapper.selectList(Wrappers.<ToolGroupEntity>lambdaQuery()
                .orderByDesc(ToolGroupEntity::getUpdatedAtMs)
                .orderByAsc(ToolGroupEntity::getGroupKey));
        if (groups.isEmpty()) {
            return List.of();
        }

        Set<String> keys = new LinkedHashSet<>();
        for (ToolGroupEntity group : groups) {
            keys.add(group.getGroupKey());
        }
        Map<String, ToolMeta> catalog = toolCatalog.byBeanName();
        Map<String, List<ToolGroupMemberEntity>> members = groupMembers(keys);
        List<ToolGroupViews.ToolGroupView> result = new ArrayList<>(groups.size());
        for (ToolGroupEntity group : groups) {
            result.add(toView(
                    group,
                    members.getOrDefault(group.getGroupKey(), List.of()),
                    catalog));
        }
        return result;
    }

    public ToolGroupViews.ToolGroupView find(String groupKey) {
        ToolGroupEntity group = normalizeKey(groupKey) == null ? null : groupMapper.selectById(groupKey.trim());
        return group == null ? null : toView(group);
    }

    /**
     * 新建工具组。
     *
     * @return false = groupKey 已存在
     */
    @Transactional
    public boolean create(ToolGroupViews.ToolGroupUpsert input, String operator) {
        Normalized normalized = normalizeAndValidate(input, null);
        if (groupMapper.selectById(normalized.groupKey()) != null) {
            return false;
        }
        long now = System.currentTimeMillis();
        String actor = actor(operator);
        ToolGroupEntity group = new ToolGroupEntity();
        group.setGroupKey(normalized.groupKey());
        group.setDisplayName(normalized.displayName());
        group.setDescription(normalized.description());
        group.setSkillName(normalized.skillName());
        group.setEnabled(normalized.enabled());
        group.setCreatedAtMs(now);
        group.setUpdatedAtMs(now);
        group.setCreatedBy(actor);
        group.setUpdatedBy(actor);
        groupMapper.insert(group);
        replaceMembers(normalized.groupKey(), normalized.toolBeanNames());
        log.info("[ToolGroup] 新建 {}，skill={}，工具 {} 个，operator={}",
                normalized.groupKey(), normalized.skillName(), normalized.toolBeanNames().size(), actor);
        return true;
    }

    /**
     * 保存工具组。路径上的 groupKey 是权威；组内工具整体替换。
     *
     * @return false = 目标工具组不存在
     */
    @Transactional
    public boolean update(String groupKey, ToolGroupViews.ToolGroupUpsert input, String operator) {
        String key = normalizeKey(groupKey);
        if (key == null || groupMapper.selectById(key) == null) {
            return false;
        }
        Normalized normalized = normalizeAndValidate(input, key);
        ToolGroupEntity group = groupMapper.selectById(key);
        group.setDisplayName(normalized.displayName());
        group.setDescription(normalized.description());
        group.setSkillName(normalized.skillName());
        group.setEnabled(normalized.enabled());
        group.setUpdatedAtMs(System.currentTimeMillis());
        group.setUpdatedBy(actor(operator));
        groupMapper.updateById(group);
        replaceMembers(key, normalized.toolBeanNames());
        log.info("[ToolGroup] 保存 {}，skill={}，工具 {} 个，operator={}",
                key, normalized.skillName(), normalized.toolBeanNames().size(), actor(operator));
        return true;
    }

    /**
     * 删除工具组。仍被 Agent 绑定时拒绝，并一次返回全部引用方。
     */
    @Transactional
    public void delete(String groupKey) {
        String key = normalizeKey(groupKey);
        if (key == null || groupMapper.selectById(key) == null) {
            throw new ControlPlaneValidationException("工具组不存在: " + groupKey);
        }
        List<String> agents = agentBindingMapper.findAgentNamesByGroup(key);
        if (!agents.isEmpty()) {
            throw new ControlPlaneValidationException(
                    "工具组仍被 " + agents.size() + " 个 Agent 绑定，不能删除: " + String.join(", ", agents));
        }
        memberMapper.delete(Wrappers.<ToolGroupMemberEntity>lambdaQuery()
                .eq(ToolGroupMemberEntity::getGroupKey, key));
        groupMapper.deleteById(key);
        log.info("[ToolGroup] 删除 {}", key);
    }

    /**
     * 装配期读取一个 Agent 的有效工具组配置。
     *
     * <p>停用组整体跳过；组内顺序先按 Agent 绑定顺序、再按成员 sortOrder，
     * 最终由调用方与直接工具做去重并集。
     */
    public ToolGroupRuntimeConfig runtimeConfig(String agentName, List<String> boundGroupKeys) {
        if (agentName == null || agentName.isBlank()) {
            return ToolGroupRuntimeConfig.empty();
        }
        if (boundGroupKeys == null || boundGroupKeys.isEmpty()) {
            return ToolGroupRuntimeConfig.empty();
        }
        Set<String> keys = new LinkedHashSet<>();
        for (String groupKey : boundGroupKeys) {
            if (groupKey != null && !groupKey.isBlank()) {
                keys.add(groupKey.trim());
            }
        }
        if (keys.isEmpty()) {
            return ToolGroupRuntimeConfig.empty();
        }
        Map<String, ToolGroupEntity> groups = new HashMap<>();
        for (ToolGroupEntity group : groupMapper.selectBatchIds(keys)) {
            groups.put(group.getGroupKey(), group);
        }
        Map<String, List<ToolGroupMemberEntity>> members = groupMembers(keys);

        List<ToolGroupSpec> enabledGroups = new ArrayList<>();
        LinkedHashSet<String> tools = new LinkedHashSet<>();
        LinkedHashSet<String> skills = new LinkedHashSet<>();
        for (String key : keys) {
            ToolGroupEntity group = groups.get(key);
            if (group == null || Boolean.FALSE.equals(group.getEnabled())) {
                log.warn("[ToolGroup] Agent {} 绑定的工具组 {} 不存在或已停用，本次跳过", agentName, key);
                continue;
            }
            List<String> groupTools = new ArrayList<>();
            for (ToolGroupMemberEntity member : members.getOrDefault(key, List.of())) {
                tools.add(member.getToolBeanName());
                groupTools.add(member.getToolBeanName());
            }
            enabledGroups.add(new ToolGroupSpec(
                    group.getGroupKey(),
                    group.getDisplayName(),
                    group.getDescription(),
                    group.getSkillName(),
                    List.copyOf(groupTools)));
            skills.add(group.getSkillName());
        }
        return new ToolGroupRuntimeConfig(
                List.copyOf(enabledGroups),
                List.copyOf(tools),
                List.copyOf(skills));
    }

    private ToolGroupViews.ToolGroupView toView(ToolGroupEntity group) {
        String key = group.getGroupKey();
        List<ToolGroupMemberEntity> members = memberMapper.selectList(
                Wrappers.<ToolGroupMemberEntity>lambdaQuery()
                        .eq(ToolGroupMemberEntity::getGroupKey, key)
                        .orderByAsc(ToolGroupMemberEntity::getSortOrder)
                        .orderByAsc(ToolGroupMemberEntity::getToolBeanName));
        return toView(group, members, toolCatalog.byBeanName());
    }

    private static ToolGroupViews.ToolGroupView toView(
            ToolGroupEntity group,
            List<ToolGroupMemberEntity> members,
            Map<String, ToolMeta> catalog) {
        List<ToolGroupViews.ToolRow> tools = new ArrayList<>(members.size());
        for (ToolGroupMemberEntity member : members) {
            ToolMeta meta = catalog.get(member.getToolBeanName());
            tools.add(new ToolGroupViews.ToolRow(
                    meta == null ? member.getToolBeanName() : meta.name(),
                    member.getToolBeanName(),
                    meta == null ? null : meta.description()));
        }
        return new ToolGroupViews.ToolGroupView(
                group.getGroupKey(),
                group.getDisplayName(),
                group.getDescription(),
                group.getSkillName(),
                Boolean.TRUE.equals(group.getEnabled()),
                List.copyOf(tools),
                group.getCreatedAtMs(),
                group.getUpdatedAtMs(),
                group.getCreatedBy(),
                group.getUpdatedBy());
    }

    private void replaceMembers(String groupKey, List<String> toolBeanNames) {
        memberMapper.delete(Wrappers.<ToolGroupMemberEntity>lambdaQuery()
                .eq(ToolGroupMemberEntity::getGroupKey, groupKey));
        int order = 0;
        for (String beanName : toolBeanNames) {
            ToolGroupMemberEntity member = new ToolGroupMemberEntity();
            member.setGroupKey(groupKey);
            member.setToolBeanName(beanName);
            member.setSortOrder(order++);
            memberMapper.insert(member);
        }
    }

    private Map<String, List<ToolGroupMemberEntity>> groupMembers(Collection<String> groupKeys) {
        Map<String, List<ToolGroupMemberEntity>> grouped = new LinkedHashMap<>();
        for (ToolGroupMemberEntity member : memberMapper.selectList(
                Wrappers.<ToolGroupMemberEntity>lambdaQuery()
                        .in(ToolGroupMemberEntity::getGroupKey, groupKeys)
                        .orderByAsc(ToolGroupMemberEntity::getGroupKey)
                        .orderByAsc(ToolGroupMemberEntity::getSortOrder)
                        .orderByAsc(ToolGroupMemberEntity::getToolBeanName))) {
            grouped.computeIfAbsent(member.getGroupKey(), ignored -> new ArrayList<>()).add(member);
        }
        return grouped;
    }

    private Normalized normalizeAndValidate(ToolGroupViews.ToolGroupUpsert input, String authoritativeKey) {
        if (input == null) {
            throw new ControlPlaneValidationException("工具组请求体不能为空");
        }
        List<String> problems = new ArrayList<>();
        String key = authoritativeKey == null ? normalizeKey(input.groupKey()) : authoritativeKey;
        if (key == null) {
            problems.add("group-key 不能为空，且只允许字母、数字、下划线、连字符，最长 128");
        }
        String displayName = trim(input.displayName());
        if (displayName == null) {
            problems.add("展示名不能为空");
        }
        String skillName = trim(input.skillName());
        if (skillName == null) {
            problems.add("必须绑定一个 Skill（SkillToolGroup 的激活条件）");
        } else {
            SkillMetaEntity skill = skillMetaMapper.selectById(skillName);
            if (skill == null) {
                problems.add("Skill 不存在: " + skillName);
            } else if (Boolean.FALSE.equals(skill.getEnabled())) {
                problems.add("Skill 已停用: " + skillName);
            }
        }
        List<String> toolBeanNames = uniqueTrimmed(input.toolBeanNames());
        if (toolBeanNames.isEmpty()) {
            problems.add("至少选择一个工具");
        }
        Map<String, ToolMeta> catalog = toolCatalog.byBeanName();
        for (String beanName : toolBeanNames) {
            if (!catalog.containsKey(beanName)) {
                problems.add("工具 bean 不存在或没有 @Tool 方法: " + beanName);
            }
        }
        if (!problems.isEmpty()) {
            throw new ControlPlaneValidationException(problems);
        }
        return new Normalized(
                key,
                displayName,
                trim(input.description()),
                skillName,
                input.enabled() == null || input.enabled(),
                toolBeanNames);
    }

    private static String normalizeKey(String raw) {
        String value = trim(raw);
        return value != null && GROUP_KEY.matcher(value).matches() ? value : null;
    }

    private static String trim(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
    }

    private static List<String> uniqueTrimmed(List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> values = new LinkedHashSet<>();
        for (String item : raw) {
            String value = trim(item);
            if (value != null) {
                values.add(value);
            }
        }
        return List.copyOf(values);
    }

    private static String actor(String raw) {
        return raw == null || raw.isBlank() ? "console" : raw.trim();
    }

    private record Normalized(
            String groupKey,
            String displayName,
            String description,
            String skillName,
            boolean enabled,
            List<String> toolBeanNames) {
    }
}
