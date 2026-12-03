package com.md.agentplatform.server.controlplane.store.entity;

import lombok.Getter;
import lombok.Setter;

/**
 * {@code md_permission_rule_target}：规则目标关系。
 *
 * <p>表使用复合主键，因此不继承 MyBatis-Plus BaseMapper；查询和写入由
 * {@code PermissionRuleTargetMapper} 的显式 SQL 完成。
 */
@Getter
@Setter
public class PermissionRuleTargetEntity {

    private String ruleKey;

    /** TOOL | TOOL_GROUP。 */
    private String targetType;

    /** TOOL 为模型侧 @Tool 名；TOOL_GROUP 为 group_key。 */
    private String targetKey;
}
