package com.md.agentplatform.server.agent;

import com.md.agentplatform.server.permission.AgentPermissionView;
import com.md.agentplatform.server.permission.CompiledAgentPermission;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.permission.PermissionContextState;
import io.agentscope.core.permission.PermissionMode;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolBase;
import io.agentscope.core.tool.ToolCallParam;
import io.agentscope.core.tool.Toolkit;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UnifiedToolRegistrationTest {

    @Test
    void registersAgentToolDirectlyAndWrapsAnnotationToolWithParameterRules() {
        ApplicationContext context = mock(ApplicationContext.class);
        AnnotatedTool annotated = new AnnotatedTool();
        CustomTool custom = new CustomTool();
        when(context.getBean("annotated", Object.class)).thenReturn(annotated);
        when(context.getBean("custom", Object.class)).thenReturn(custom);

        ToolCatalog catalog = mock(ToolCatalog.class);
        when(catalog.groupedByBeanName()).thenReturn(Map.of(
                "annotated", List.of(new ToolMeta(
                        "annotated_tool", "annotated", "annotation", List.of(),
                        ToolDefinitionKind.ANNOTATION)),
                "custom", List.of(new ToolMeta(
                        "custom_tool", "custom", "custom", List.of(),
                        ToolDefinitionKind.AGENT_TOOL))));

        ConfigurableAgentBuilder builder = new ConfigurableAgentBuilder();
        ReflectionTestUtils.setField(builder, "applicationContext", context);
        ReflectionTestUtils.setField(builder, "toolCatalog", catalog);

        AgentDefinition definition = new AgentDefinition();
        definition.setName("registration-test");
        definition.setTools(List.of("annotated", "custom"));
        CompiledAgentPermission permission = new CompiledAgentPermission(
                PermissionContextState.builder().mode(PermissionMode.BYPASS).build(),
                new AgentPermissionView("registration-test", "BYPASS", List.of()),
                Map.of("annotated_tool", List.of("environment=prod")));

        Toolkit toolkit = builder.buildToolkit(definition, permission);

        assertInstanceOf(PermissionAwareTool.class, toolkit.getTool("annotated_tool"));
        assertSame(custom, toolkit.getTool("custom_tool"));
    }

    static class AnnotatedTool {
        @Tool(name = "annotated_tool", description = "annotation")
        public String run(String environment) {
            return environment;
        }
    }

    static class CustomTool extends ToolBase {
        CustomTool() {
            super(ToolBase.builder()
                    .name("custom_tool")
                    .description("custom")
                    .inputSchema(Map.of("type", "object", "properties", Map.of()))
                    .concurrencySafe(true));
        }

        @Override
        public Mono<ToolResultBlock> callAsync(ToolCallParam param) {
            return Mono.empty();
        }
    }
}
