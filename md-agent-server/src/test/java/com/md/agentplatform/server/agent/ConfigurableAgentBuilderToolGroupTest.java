package com.md.agentplatform.server.agent;

import com.md.agentplatform.server.toolgroup.ToolGroupSpec;
import io.agentscope.core.tool.SkillToolGroup;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolGroup;
import io.agentscope.core.tool.Toolkit;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConfigurableAgentBuilderToolGroupTest {

    @Test
    void registersInactiveSkillToolGroupAndKeepsDirectToolsOutsideIt() {
        ToolCatalog catalog = mock(ToolCatalog.class);
        when(catalog.byBeanName()).thenReturn(Map.of(
                "demoTool", new ToolMeta("demo_tool", "demoTool", "demo", List.of()),
                "directTool", new ToolMeta("direct_tool", "directTool", "direct", List.of())));

        ConfigurableAgentBuilder builder = new ConfigurableAgentBuilder();
        ReflectionTestUtils.setField(builder, "toolCatalog", catalog);

        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(new DemoTool());
        AgentDefinition definition = new AgentDefinition();
        definition.setName("group-test");
        definition.setDirectTools(List.of("directTool"));
        definition.setToolGroups(List.of(new ToolGroupSpec(
                "ops_group",
                "Ops",
                "Operations tools",
                "ops-skill",
                List.of("demoTool", "directTool"))));

        builder.registerSkillToolGroups(toolkit, definition);

        ToolGroup group = toolkit.getToolGroup("ops_group");
        assertInstanceOf(SkillToolGroup.class, group);
        SkillToolGroup skillGroup = (SkillToolGroup) group;
        assertEquals("ops-skill", skillGroup.getActivateOnSkill());
        assertFalse(skillGroup.isActive(), "工具组必须等 Skill 加载后再激活");
        assertTrue(skillGroup.containsTool("demo_tool"));
        assertFalse(skillGroup.containsTool("direct_tool"),
                "Agent 直接绑定的工具始终可用，不应被 Skill 激活状态反向控制");
    }

    static class DemoTool {
        @Tool(name = "demo_tool", description = "demo tool")
        public String demo() {
            return "ok";
        }

        @Tool(name = "direct_tool", description = "direct tool")
        public String direct() {
            return "ok";
        }
    }
}
