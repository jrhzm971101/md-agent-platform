package com.md.agentplatform.server.permission;

import java.util.List;

/** Agent 有效权限预览。 */
public record AgentPermissionView(
        String agentName,
        String permissionMode,
        List<ToolPermissionView> tools) {
}
