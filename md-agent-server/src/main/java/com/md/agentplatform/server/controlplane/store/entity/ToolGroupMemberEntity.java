package com.md.agentplatform.server.controlplane.store.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/**
 * {@code md_tool_group_member}：工具组成员。
 *
 * <p>存 Spring bean 名而不是 {@code @Tool} 名，因为装配器按 bean 名解析工具实例。
 * 页面展示时再由工具目录补出模型侧工具名与说明。
 */
@Getter
@Setter
@TableName("md_tool_group_member")
public class ToolGroupMemberEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String groupKey;

    private String toolBeanName;

    private Integer sortOrder;
}
