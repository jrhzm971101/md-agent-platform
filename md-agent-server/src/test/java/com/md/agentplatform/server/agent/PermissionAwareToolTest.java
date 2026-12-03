package com.md.agentplatform.server.agent;

import io.agentscope.core.permission.PermissionBehavior;
import io.agentscope.core.permission.PermissionContextState;
import io.agentscope.core.permission.PermissionEngine;
import io.agentscope.core.permission.PermissionMode;
import io.agentscope.core.permission.PermissionRule;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.Toolkit;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionAwareToolTest {

    @Test
    void annotationToolUsesPlatformRuleContentMatcher() {
        Toolkit staging = new Toolkit();
        staging.registerTool(new DemoTool());
        AgentTool delegate = staging.getTool("delete_pod");
        PermissionAwareTool tool = new PermissionAwareTool(delegate);

        assertTrue(tool.matchRule("environment=prod", Map.of("environment", "prod")));
        assertFalse(tool.matchRule("environment=prod", Map.of("environment", "dev")));

        PermissionContextState context = PermissionContextState.builder()
                .mode(PermissionMode.BYPASS)
                .addDenyRule("delete_pod", new PermissionRule(
                        "delete_pod", "environment=prod", PermissionBehavior.DENY, "test"))
                .build();
        PermissionEngine engine = new PermissionEngine(context);
        assertEquals(PermissionBehavior.DENY,
                engine.checkPermission(tool, Map.of("environment", "prod")).block().getBehavior());
        assertEquals(PermissionBehavior.ALLOW,
                engine.checkPermission(tool, Map.of("environment", "dev")).block().getBehavior());
    }

    static class DemoTool {
        @Tool(name = "delete_pod", description = "delete pod")
        public String deletePod(String environment) {
            return "deleted";
        }
    }
}
