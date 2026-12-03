package com.md.agentplatform.server.permission;

import com.md.agentplatform.server.agent.AgentDefinition;
import com.md.agentplatform.server.agent.AgentDefinitionResolver;
import com.md.agentplatform.server.agent.AgentManager;
import com.md.agentplatform.server.agent.ToolCatalog;
import com.md.agentplatform.server.agent.ToolMeta;
import com.md.agentplatform.server.toolgroup.ToolGroupSpec;
import io.agentscope.core.agent.Agent;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PermissionRuleReloadServiceTest {

    private final AgentDefinitionResolver definitionResolver = mock(AgentDefinitionResolver.class);
    private final AgentManager agentManager = mock(AgentManager.class);
    private final ToolCatalog toolCatalog = mock(ToolCatalog.class);
    private final PermissionRuleReloadService service = new PermissionRuleReloadService(
            definitionResolver, agentManager, toolCatalog);

    @Test
    void reloadsOnlyLoadedAgentsWhoseEffectiveToolsMatchDirectTarget() {
        AgentDefinition gitAgent = definition(
                "git_agent", List.of("gitClone"), List.of("gitClone"), List.of());
        AgentDefinition otherAgent = definition(
                "other_agent", List.of("echoTool"), List.of("echoTool"), List.of());
        when(toolCatalog.groupedByBeanName()).thenReturn(Map.of(
                "gitClone", List.of(tool("git-clone", "gitClone")),
                "echoTool", List.of(tool("echo", "echoTool"))));
        when(definitionResolver.resolveAll()).thenReturn(List.of(gitAgent, otherAgent));
        when(agentManager.exists("git_agent")).thenReturn(true);
        when(agentManager.exists("other_agent")).thenReturn(true);
        when(agentManager.reloadIfPresent("git_agent")).thenReturn(mock(Agent.class));

        PermissionRuleReloadService.ReloadResult result = service.reloadAffected(
                List.of(new PermissionRuleTargetRef("TOOL", "git-clone")));

        assertEquals(List.of("git_agent"), result.reloadedAgents());
        assertEquals(List.of(), result.failures());
        verify(agentManager).reloadIfPresent("git_agent");
        verify(agentManager, never()).reloadIfPresent("other_agent");
    }

    @Test
    void groupTargetIgnoresMembersThatAreDirectlyOverridden() {
        AgentDefinition overridden = definition(
                "overridden",
                List.of("gitClone"),
                List.of("gitClone"),
                List.of(group("git_tools", "gitClone")));
        AgentDefinition grouped = definition(
                "grouped",
                List.of("filesystemTool", "gitClone"),
                List.of("filesystemTool"),
                List.of(group("git_tools", "gitClone")));
        when(toolCatalog.groupedByBeanName()).thenReturn(Map.of(
                "gitClone", List.of(tool("git-clone", "gitClone")),
                "filesystemTool", List.of(tool("filesystem", "filesystemTool"))));
        when(definitionResolver.resolveAll()).thenReturn(List.of(overridden, grouped));
        when(agentManager.exists("overridden")).thenReturn(true);
        when(agentManager.exists("grouped")).thenReturn(true);
        when(agentManager.reloadIfPresent("grouped")).thenReturn(mock(Agent.class));

        PermissionRuleReloadService.ReloadResult result = service.reloadAffected(
                List.of(new PermissionRuleTargetRef("TOOL_GROUP", "git_tools")));

        assertEquals(List.of("grouped"), result.reloadedAgents());
        verify(agentManager, never()).reloadIfPresent("overridden");
        verify(agentManager).reloadIfPresent("grouped");
    }

    @Test
    void oneAgentFailureDoesNotStopOtherReloads() {
        AgentDefinition first = definition(
                "first", List.of("gitClone"), List.of("gitClone"), List.of());
        AgentDefinition second = definition(
                "second", List.of("gitClone"), List.of("gitClone"), List.of());
        when(toolCatalog.groupedByBeanName()).thenReturn(Map.of(
                "gitClone", List.of(tool("git-clone", "gitClone"))));
        when(definitionResolver.resolveAll()).thenReturn(List.of(first, second));
        when(agentManager.exists("first")).thenReturn(true);
        when(agentManager.exists("second")).thenReturn(true);
        when(agentManager.reloadIfPresent("first"))
                .thenThrow(new IllegalStateException("broken"));
        when(agentManager.reloadIfPresent("second")).thenReturn(mock(Agent.class));

        PermissionRuleReloadService.ReloadResult result = service.reloadAffected(
                List.of(new PermissionRuleTargetRef("TOOL", "git-clone")));

        assertEquals(List.of("second"), result.reloadedAgents());
        assertEquals(1, result.failures().size());
        assertTrue(result.failures().get(0).startsWith("first:"));
    }

    private static AgentDefinition definition(
            String name,
            List<String> tools,
            List<String> directTools,
            List<ToolGroupSpec> groups) {
        AgentDefinition definition = new AgentDefinition();
        definition.setName(name);
        definition.setTools(tools);
        definition.setDirectTools(directTools);
        definition.setToolGroups(groups);
        return definition;
    }

    private static ToolGroupSpec group(String key, String... members) {
        return new ToolGroupSpec(key, key, key, key + "-skill", List.of(members));
    }

    private static ToolMeta tool(String name, String beanName) {
        return new ToolMeta(name, beanName, name, List.of());
    }
}
