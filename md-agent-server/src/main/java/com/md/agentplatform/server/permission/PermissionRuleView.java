package com.md.agentplatform.server.permission;

import java.util.List;

/** PermissionRule 的完整读模型。 */
public record PermissionRuleView(
        String ruleKey,
        String displayName,
        String description,
        String behavior,
        String ruleContent,
        boolean enabled,
        int version,
        List<PermissionRuleTargetRef> targets,
        Long createdAtMs,
        Long updatedAtMs,
        String createdBy,
        String updatedBy) {
}
