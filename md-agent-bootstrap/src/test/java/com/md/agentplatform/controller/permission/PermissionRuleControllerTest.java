package com.md.agentplatform.controller.permission;

import com.md.agentplatform.server.permission.PermissionRuleAdminService;
import com.md.agentplatform.server.permission.PermissionRuleReloadService;
import com.md.agentplatform.server.permission.PermissionRuleTargetRef;
import com.md.agentplatform.server.permission.PermissionRuleUpsert;
import com.md.agentplatform.server.permission.PermissionRuleView;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PermissionRuleControllerTest {

    private final PermissionRuleAdminService service = mock(PermissionRuleAdminService.class);
    private final PermissionRuleReloadService reloadService = mock(PermissionRuleReloadService.class);
    private final PermissionRuleController controller =
            new PermissionRuleController(service, reloadService);

    @Test
    void createReloadsAffectedAgentsAfterPersistence() {
        PermissionRuleUpsert input = input("git-ask");
        PermissionRuleView saved = rule("git-ask",
                new PermissionRuleTargetRef("TOOL", "git-clone"));
        when(service.create(input, "admin")).thenReturn(true);
        when(service.find("git-ask")).thenReturn(saved);

        assertNotNull(controller.create(input, "admin").block());

        verify(reloadService).reloadAffected(saved.targets());
    }

    @Test
    void updateReloadsUnionOfOldAndNewTargets() {
        PermissionRuleUpsert input = input("git-ask");
        PermissionRuleView before = rule("git-ask",
                new PermissionRuleTargetRef("TOOL", "git-clone"));
        PermissionRuleView after = rule("git-ask",
                new PermissionRuleTargetRef("TOOL", "git-worktree-add"));
        when(service.find("git-ask")).thenReturn(before, after);
        when(service.update("git-ask", input, "admin")).thenReturn(true);

        assertNotNull(controller.save("git-ask", input, "admin").block());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<PermissionRuleTargetRef>> targets =
                ArgumentCaptor.forClass(Collection.class);
        verify(reloadService).reloadAffected(targets.capture());
        assertEquals(2, targets.getValue().size());
        assertTrue(targets.getValue().contains(
                new PermissionRuleTargetRef("TOOL", "git-clone")));
        assertTrue(targets.getValue().contains(
                new PermissionRuleTargetRef("TOOL", "git-worktree-add")));
    }

    @Test
    void deleteReloadsPreviouslyAffectedAgents() {
        PermissionRuleView removed = rule("git-ask",
                new PermissionRuleTargetRef("TOOL_GROUP", "git-tools"));
        when(service.find("git-ask")).thenReturn(removed);

        assertNotNull(controller.delete("git-ask").block());

        verify(service).delete("git-ask");
        verify(reloadService).reloadAffected(removed.targets());
    }

    @Test
    void failedCreateDoesNotReloadAgents() {
        PermissionRuleUpsert input = input("git-ask");
        when(service.create(input, "admin")).thenReturn(false);

        assertNotNull(controller.create(input, "admin").block());

        verify(reloadService, never()).reloadAffected(any());
    }

    private static PermissionRuleUpsert input(String key) {
        return new PermissionRuleUpsert(
                key,
                key,
                null,
                "ASK",
                null,
                true,
                List.of(new PermissionRuleTargetRef("TOOL", "git-clone")));
    }

    private static PermissionRuleView rule(
            String key,
            PermissionRuleTargetRef... targets) {
        return new PermissionRuleView(
                key,
                key,
                null,
                "ASK",
                null,
                true,
                1,
                List.of(targets),
                1L,
                2L,
                "admin",
                "admin");
    }
}
