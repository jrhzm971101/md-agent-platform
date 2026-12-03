package com.md.agentplatform.server.agent;

import com.md.agentplatform.server.permission.RuleContentMatcher;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.permission.PermissionContextState;
import io.agentscope.core.permission.PermissionDecision;
import io.agentscope.core.permission.PermissionRule;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.ToolBase;
import io.agentscope.core.tool.ToolCallParam;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

/**
 * 为注解式工具补充参数级 ruleContent 匹配。
 *
 * <p>AgentScope 的 ReflectiveFunctionTool 默认 matchRule 只支持 ruleContent 为空。
 * 这里包装原工具，既保留调用与元数据，又在原工具 matcher 未命中时使用平台定义的
 * 确定性表达式语法。
 */
final class PermissionAwareTool extends ToolBase {

    private final AgentTool delegate;

    PermissionAwareTool(AgentTool delegate) {
        super(baseBuilder(delegate));
        this.delegate = delegate;
    }

    @Override
    public Mono<ToolResultBlock> callAsync(ToolCallParam param) {
        return delegate.callAsync(param);
    }

    @Override
    public Boolean getStrict() {
        return delegate.getStrict();
    }

    @Override
    public Map<String, Object> getOutputSchema() {
        return delegate.getOutputSchema();
    }

    @Override
    public boolean matchRule(String ruleContent, Map<String, Object> toolInput) {
        if (delegate instanceof ToolBase tool && tool.matchRule(ruleContent, toolInput)) {
            return true;
        }
        return RuleContentMatcher.matches(ruleContent, toolInput);
    }

    @Override
    public Mono<PermissionDecision> checkPermissions(
            Map<String, Object> toolInput,
            PermissionContextState context) {
        if (delegate instanceof ToolBase tool) {
            return tool.checkPermissions(toolInput, context);
        }
        return super.checkPermissions(toolInput, context);
    }

    @Override
    public List<PermissionRule> generateSuggestions(Map<String, Object> toolInput) {
        if (delegate instanceof ToolBase tool) {
            return tool.generateSuggestions(toolInput);
        }
        return super.generateSuggestions(toolInput);
    }

    private static ToolBase.Builder baseBuilder(AgentTool delegate) {
        boolean concurrencySafe = delegate instanceof ToolBase tool
                ? tool.isConcurrencySafe()
                : true;
        ToolBase.Builder builder = ToolBase.builder()
                .name(delegate.getName())
                .description(delegate.getDescription())
                .inputSchema(delegate.getParameters())
                .readOnly(delegate.isReadOnly())
                .returnDirect(delegate.isReturnDirect())
                .concurrencySafe(concurrencySafe);
        if (delegate instanceof ToolBase tool) {
            builder.externalTool(tool.isExternalTool())
                    .stateInjected(tool.isStateInjected());
            if (tool.isMcp()) {
                builder.mcp(tool.getMcpName());
            }
        }
        return builder;
    }
}
