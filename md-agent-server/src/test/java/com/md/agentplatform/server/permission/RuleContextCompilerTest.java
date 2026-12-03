package com.md.agentplatform.server.permission;

import com.md.agentplatform.server.agent.AgentDefinition;
import com.md.agentplatform.server.agent.ToolCatalog;
import com.md.agentplatform.server.agent.ToolMeta;
import com.md.agentplatform.server.toolgroup.ToolGroupSpec;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RuleContextCompilerTest {

    @Test
    void expandsGroupRulesAndKeepsDirectToolPrecedence() {
        PermissionRuleAdminService rules = mock(PermissionRuleAdminService.class);
        ToolCatalog catalog = mock(ToolCatalog.class);
        when(catalog.groupedByBeanName()).thenReturn(Map.of(
                "directBean", List.of(new ToolMeta("direct_tool", "directBean", "direct", List.of())),
                "groupBean", List.of(new ToolMeta("group_tool", "groupBean", "group", List.of()))));
        when(rules.list()).thenReturn(List.of(
                rule("allow-prod", "ALLOW", "environment=prod",
                        new PermissionRuleTargetRef("TOOL", "direct_tool")),
                rule("ask-group", "ASK", null,
                        new PermissionRuleTargetRef("TOOL_GROUP", "write_group"))));

        AgentDefinition definition = new AgentDefinition();
        definition.setName("compiler-test");
        definition.setPermissionMode("DEFAULT");
        definition.setDirectTools(List.of("directBean"));
        definition.setToolGroups(List.of(new ToolGroupSpec(
                "write_group", "写操作", null, "write-skill",
                List.of("directBean", "groupBean"))));

        RuleContextCompiler compiler = new RuleContextCompiler(rules, catalog);
        CompiledAgentPermission compiled = compiler.compile(definition);

        assertEquals("DEFAULT", compiled.preview().permissionMode());
        assertEquals(2, compiled.preview().tools().size());
        ToolPermissionView direct = findTool(compiled, "direct_tool");
        ToolPermissionView grouped = findTool(compiled, "group_tool");
        assertTrue(direct.directlyBound());
        assertEquals(List.of("allow-prod"), direct.matchingRules().stream()
                .map(PermissionRuleMatchView::ruleKey).toList());
        assertEquals(List.of("ask-group"), grouped.matchingRules().stream()
                .map(PermissionRuleMatchView::ruleKey).toList());
        assertTrue(compiled.context().getAllowRules().containsKey("direct_tool"));
        assertFalse(compiled.context().getAskRules().containsKey("direct_tool"),
                "直接工具不进入 SkillToolGroup，也不应用该组规则");
        assertTrue(compiled.context().getAskRules().containsKey("group_tool"));
        assertEquals(List.of("environment=prod"),
                compiled.parameterRuleContents().get("direct_tool"));
        assertNull(compiler.latestContext("compiler-test"));
        compiler.publishRuntimeContext("compiler-test", compiled.context());
        assertSame(compiled.context(), compiler.latestContext("compiler-test"));
    }

    @Test
    void ruleContentMatcherSupportsDeterministicAndConditions() {
        Map<String, Object> input = Map.of(
                "environment", "prod",
                "request", Map.of("table", "orders"));
        assertTrue(RuleContentMatcher.matches("environment=prod", input));
        assertTrue(RuleContentMatcher.matches(
                "environment == 'prod' && request.table=orders", input));
        assertFalse(RuleContentMatcher.matches("environment=dev", input));
        assertFalse(RuleContentMatcher.matches("natural language only", input));
    }

    private static ToolPermissionView findTool(CompiledAgentPermission compiled, String toolName) {
        return compiled.preview().tools().stream()
                .filter(tool -> toolName.equals(tool.toolName()))
                .findFirst()
                .orElseThrow();
    }

    private static PermissionRuleView rule(
            String key,
            String behavior,
            String content,
            PermissionRuleTargetRef target) {
        return new PermissionRuleView(
                key,
                key,
                null,
                behavior,
                content,
                true,
                1,
                List.of(target),
                1L,
                1L,
                "test",
                "test");
    }
}
