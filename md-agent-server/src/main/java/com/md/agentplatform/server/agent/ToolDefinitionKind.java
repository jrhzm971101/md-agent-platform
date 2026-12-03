package com.md.agentplatform.server.agent;

/** 工具定义的注册形态。 */
public enum ToolDefinitionKind {

    /** 普通 Spring Bean，通过方法上的 {@code @Tool} 声明。 */
    ANNOTATION,

    /** Bean 本身实现 {@code AgentTool/ToolBase}。 */
    AGENT_TOOL
}
