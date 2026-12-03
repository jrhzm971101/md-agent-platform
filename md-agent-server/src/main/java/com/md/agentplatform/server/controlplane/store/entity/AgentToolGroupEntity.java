package com.md.agentplatform.server.controlplane.store.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/**
 * {@code md_agent_tool_group}：Agent 与工具组的绑定。
 *
 * <p>它与 {@code md_agent_ref.tools} 是两条并行能力来源；装配时取并集并去重。
 */
@Getter
@Setter
@TableName("md_agent_tool_group")
public class AgentToolGroupEntity {

    @TableId(value = "agent_name", type = IdType.INPUT)
    private String agentName;

    private String groupKey;

    private Integer sortOrder;
}
