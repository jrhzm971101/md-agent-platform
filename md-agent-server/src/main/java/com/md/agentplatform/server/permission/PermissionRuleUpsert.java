package com.md.agentplatform.server.permission;

import java.util.List;

/** PermissionRule 新增/保存请求；目标列表采用整体替换语义。 */
public record PermissionRuleUpsert(
        String ruleKey,
        String displayName,
        String description,
        String behavior,
        String ruleContent,
        Boolean enabled,
        List<PermissionRuleTargetRef> targets) {
}
