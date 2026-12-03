package com.md.agentplatform.server.permission;

import io.agentscope.core.permission.PermissionContextState;

import java.util.List;
import java.util.Map;

/**
 * 规则编译结果。
 *
 * @param context                传给 AgentScope Builder 的权限上下文
 * @param preview                Agent 有效权限只读投影
 * @param parameterRuleContents  工具名 → 非空 ruleContent 列表，用于包装注解式工具的参数匹配
 */
public record CompiledAgentPermission(
        PermissionContextState context,
        AgentPermissionView preview,
        Map<String, List<String>> parameterRuleContents) {
}
