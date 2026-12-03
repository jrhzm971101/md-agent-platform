package com.md.agentplatform.server.controlplane.store.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/**
 * {@code md_tool_group}：可跨 Agent 复用的工具集合。
 *
 * <p>{@code group_key} 是稳定业务键，创建后不允许修改。页面改名只改展示名，
 * 避免已经写入 Agent 绑定的键集体失效。
 */
@Getter
@Setter
@TableName("md_tool_group")
public class ToolGroupEntity {

    @TableId(value = "group_key", type = IdType.INPUT)
    private String groupKey;

    private String displayName;

    private String description;

    /** 绑定 Skill，用来创建 AgentScope SkillToolGroup；加载该 Skill 后激活组内工具。 */
    private String skillName;

    private Boolean enabled;

    private Long createdAtMs;

    private Long updatedAtMs;

    private String createdBy;

    private String updatedBy;
}
