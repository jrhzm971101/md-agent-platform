package com.md.agentplatform.server.toolgroup;

import java.util.List;

/**
 * 一个 Agent 的启用工具组装配快照。
 *
 * @param groups        启用组及其成员
 * @param toolBeanNames 全部组内工具 bean 的并集，供 Agent 统一注册
 * @param skillNames    组绑定 Skill 的并集，需并入 Agent 可加载 Skill 清单
 */
public record ToolGroupRuntimeConfig(
        List<ToolGroupSpec> groups,
        List<String> toolBeanNames,
        List<String> skillNames) {

    public static ToolGroupRuntimeConfig empty() {
        return new ToolGroupRuntimeConfig(List.of(), List.of(), List.of());
    }
}
