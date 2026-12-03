package com.md.agentplatform.server.permission;

/** 一条规则对某个具体工具的命中信息。 */
public record PermissionRuleMatchView(
        String ruleKey,
        String displayName,
        String behavior,
        String ruleContent,
        String matchSource) {
}
