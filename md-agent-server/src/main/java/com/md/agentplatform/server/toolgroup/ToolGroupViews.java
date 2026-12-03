package com.md.agentplatform.server.toolgroup;

import java.util.List;

/** 工具组页面的输入/输出契约。字段名直接对应前端 v-model，不做二次命名。 */
public final class ToolGroupViews {

    private ToolGroupViews() {
    }

    /**
     * 组内工具。库中只存 beanName，这里补出模型侧工具名与说明，页面不需要再自己 join 工具目录。
     */
    public record ToolRow(
            String toolName,
            String beanName,
            String description
    ) {
    }

    /**
     * 一个工具组的完整编辑视图。
     *
     * @param tools 按成员 sortOrder 返回
     */
    public record ToolGroupView(
            String groupKey,
            String displayName,
            String description,
            String skillName,
            boolean enabled,
            List<ToolRow> tools,
            Long createdAtMs,
            Long updatedAtMs,
            String createdBy,
            String updatedBy
    ) {
    }

    /**
     * 新增 / 保存请求。
     *
     * <p>工具成员是整体替换：请求里没出现的工具即移除。Agent 绑定属于 AgentDefinitionBundle，
     * 不在工具组请求中维护。工具值必须是 Spring bean 名。
     */
    public record ToolGroupUpsert(
            String groupKey,
            String displayName,
            String description,
            String skillName,
            Boolean enabled,
            List<String> toolBeanNames
    ) {
    }
}
