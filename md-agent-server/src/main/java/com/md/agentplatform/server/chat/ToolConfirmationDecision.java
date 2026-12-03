package com.md.agentplatform.server.chat;

/** 用户对一条待确认工具调用的决定。 */
public record ToolConfirmationDecision(
        String toolCallId,
        boolean approved,
        Boolean applyToolRule) {

    public ToolConfirmationDecision(String toolCallId, boolean approved) {
        this(toolCallId, approved, false);
    }
}
