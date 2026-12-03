package com.md.agentplatform.server.chat;

import io.agentscope.core.message.ToolUseBlock;

import java.util.List;

/** 服务端缓存的待确认工具调用；前端不能提交或修改这里的工具参数。 */
public record PendingConfirmation(
        String confirmationId,
        String agentId,
        String sessionId,
        String userId,
        String replyId,
        List<ToolUseBlock> toolCalls,
        long expiresAtMs) {
}
