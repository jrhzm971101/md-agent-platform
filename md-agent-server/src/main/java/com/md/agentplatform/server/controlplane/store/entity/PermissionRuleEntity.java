package com.md.agentplatform.server.controlplane.store.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/**
 * {@code md_permission_rule}：工具调用权限规则。
 *
 * <p>规则本身不保存目标；Tool/ToolGroup 关系位于
 * {@link PermissionRuleTargetEntity}。
 */
@Getter
@Setter
@TableName("md_permission_rule")
public class PermissionRuleEntity {

    @TableId(value = "rule_key", type = IdType.INPUT)
    private String ruleKey;

    private String displayName;

    private String description;

    /** ALLOW | ASK | DENY。 */
    private String behavior;

    /** 参数匹配表达式；ToolGroup 级规则必须为 null。 */
    private String ruleContent;

    private Boolean enabled;

    private Integer version;

    private Long createdAtMs;

    private Long updatedAtMs;

    private String createdBy;

    private String updatedBy;
}
