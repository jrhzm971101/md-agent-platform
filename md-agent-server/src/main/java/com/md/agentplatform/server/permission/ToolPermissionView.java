package com.md.agentplatform.server.permission;

import java.util.List;

/** Agent 最终有效工具及其权限规则投影。 */
public record ToolPermissionView(
        String toolName,
        String beanName,
        boolean directlyBound,
        List<String> toolGroups,
        List<PermissionRuleMatchView> matchingRules) {
}
