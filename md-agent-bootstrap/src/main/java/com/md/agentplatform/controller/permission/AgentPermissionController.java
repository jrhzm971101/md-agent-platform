package com.md.agentplatform.controller.permission;

import com.md.agentplatform.server.agent.AgentDefinition;
import com.md.agentplatform.server.agent.AgentDefinitionResolver;
import com.md.agentplatform.server.permission.AgentPermissionView;
import com.md.agentplatform.server.permission.CompiledAgentPermission;
import com.md.agentplatform.server.permission.RuleContextCompiler;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.Map;

/**
 * Agent 有效权限预览。
 *
 * <p>返回的是与运行期装配相同的编译结果，只读、不执行任何工具。
 */
@RestController
@RequestMapping("/api/agents")
public class AgentPermissionController {

    private final AgentDefinitionResolver definitionResolver;
    private final RuleContextCompiler permissionCompiler;

    public AgentPermissionController(
            AgentDefinitionResolver definitionResolver,
            RuleContextCompiler permissionCompiler) {
        this.definitionResolver = definitionResolver;
        this.permissionCompiler = permissionCompiler;
    }

    @GetMapping("/{agentName}/permissions")
    public Mono<ResponseEntity<?>> preview(@PathVariable String agentName) {
        return Mono.fromCallable(() -> {
                    AgentDefinition definition = definitionResolver.resolve(agentName);
                    if (definition == null) {
                        return ResponseEntity.status(404)
                                .body(Map.of("error", "Agent 不存在或已停用: " + agentName));
                    }
                    CompiledAgentPermission compiled = permissionCompiler.compile(definition);
                    AgentPermissionView preview = compiled.preview();
                    return ResponseEntity.ok(preview);
                })
                .subscribeOn(Schedulers.boundedElastic());
    }
}
