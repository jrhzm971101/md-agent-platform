package com.md.agentplatform.server.agent;

import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolBase;
import io.agentscope.core.tool.ToolCallParam;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ToolCatalogTest {

    @Test
    void scansOnlyPlatformToolsAndSupportsBothDefinitionKinds() {
        ApplicationContext context = mock(ApplicationContext.class);
        when(context.getBeanNamesForAnnotation(PlatformTool.class))
                .thenReturn(new String[]{"annotated", "custom"});
        when(context.getBean("annotated")).thenReturn(new AnnotatedTool());
        when(context.getBean("custom")).thenReturn(new CustomTool());

        ToolCatalog catalog = new ToolCatalog();
        ReflectionTestUtils.setField(catalog, "applicationContext", context);

        List<ToolMeta> tools = catalog.list();

        assertEquals(2, tools.size());
        ToolMeta annotated = tools.stream()
                .filter(tool -> "annotated_tool".equals(tool.name())).findFirst().orElseThrow();
        ToolMeta custom = tools.stream()
                .filter(tool -> "custom_tool".equals(tool.name())).findFirst().orElseThrow();
        assertEquals(ToolDefinitionKind.ANNOTATION, annotated.kind());
        assertEquals(ToolDefinitionKind.AGENT_TOOL, custom.kind());
        assertEquals("custom description", custom.description());
        assertEquals("environment", custom.parameters().get(0).name());
    }

    @Test
    void rejectsMarkedBeanWithoutAnyToolDefinition() {
        ApplicationContext context = mock(ApplicationContext.class);
        when(context.getBeanNamesForAnnotation(PlatformTool.class))
                .thenReturn(new String[]{"empty"});
        when(context.getBean("empty")).thenReturn(new EmptyBean());

        ToolCatalog catalog = new ToolCatalog();
        ReflectionTestUtils.setField(catalog, "applicationContext", context);

        assertThrows(IllegalStateException.class, catalog::list);
    }

    @PlatformTool
    static class AnnotatedTool {
        @Tool(name = "annotated_tool", description = "annotation tool")
        public String run(String value) {
            return value;
        }
    }

    @PlatformTool
    static class CustomTool extends ToolBase {
        CustomTool() {
            super(ToolBase.builder()
                    .name("custom_tool")
                    .description("custom description")
                    .inputSchema(Map.of(
                            "type", "object",
                            "properties", Map.of(
                                    "environment", Map.of("type", "string", "description", "环境名"))))
                    .concurrencySafe(true));
        }

        @Override
        public Mono<ToolResultBlock> callAsync(ToolCallParam param) {
            return Mono.empty();
        }
    }

    @PlatformTool
    static class EmptyBean {
    }
}
