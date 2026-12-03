package com.md.agentplatform.server.permission;

/**
 * 权限规则目标引用。
 *
 * @param targetType TOOL | TOOL_GROUP
 * @param targetKey  TOOL 使用模型侧 @Tool 名；TOOL_GROUP 使用 group_key
 */
public record PermissionRuleTargetRef(
        String targetType,
        String targetKey) {
}
