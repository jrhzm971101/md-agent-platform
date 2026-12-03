package com.md.agentplatform.server.agent;

import com.md.agentplatform.server.permission.RuleContextCompiler;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.permission.PermissionBehavior;
import io.agentscope.core.permission.PermissionContextState;
import io.agentscope.core.permission.PermissionMode;
import io.agentscope.core.permission.PermissionRule;
import io.agentscope.core.state.AgentState;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentManagerPermissionSyncTest {

    private final RuleContextCompiler compiler = mock(RuleContextCompiler.class);
    private final AgentManager manager = new AgentManager();
    private final ReActAgent agent = mock(ReActAgent.class);
    private final RuntimeContext context = RuntimeContext.builder()
            .userId("console")
            .sessionId("console-92973518")
            .build();

    AgentManagerPermissionSyncTest() {
        ReflectionTestUtils.setField(manager, "permissionCompiler", compiler);
    }

    @Test
    void replacesStalePermissionContextPersistedInExistingSession() {
        PermissionContextState latest = PermissionContextState.builder()
                .mode(PermissionMode.BYPASS)
                .addAskRule("git-worktree-add",
                        new PermissionRule(
                                "git-worktree-add", null,
                                PermissionBehavior.ASK,
                                "git-clone-rule"))
                .build();
        PermissionContextState stale = PermissionContextState.builder()
                .mode(PermissionMode.BYPASS)
                .build();
        AgentState state = mock(AgentState.class);
        when(compiler.latestContext("code_agent")).thenReturn(latest);
        when(agent.getAgentState(context)).thenReturn(state);
        when(state.getPermissionContext()).thenReturn(stale);

        manager.syncPermissionContext("code_agent", agent, context);

        verify(agent).replacePermissionContext(
                "console", "console-92973518", latest);
    }

    @Test
    void skipsPersistenceWhenSessionAlreadyUsesLatestContext() {
        PermissionContextState latest = PermissionContextState.builder()
                .mode(PermissionMode.DEFAULT)
                .build();
        AgentState state = mock(AgentState.class);
        when(compiler.latestContext("code_agent")).thenReturn(latest);
        when(agent.getAgentState(context)).thenReturn(state);
        when(state.getPermissionContext()).thenReturn(latest);

        manager.syncPermissionContext("code_agent", agent, context);

        verify(agent, never()).replacePermissionContext(
                "console", "console-92973518", latest);
    }
}
