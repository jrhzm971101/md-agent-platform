package com.md.agentplatform.controller.toolgroup;

import com.md.agentplatform.server.toolgroup.ToolGroupAdminService;
import com.md.agentplatform.server.toolgroup.ToolGroupViews;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 工具组治理接口。
 *
 * <p>页面一次提交工具组、组内工具与绑定 Agent，后端整体替换成员关系。
 * 保存不会自动重装配 Agent；需要由 Agent 的发布/重载动作让新成员生效。
 */
@RestController
@RequestMapping("/api/tool-groups")
public class ToolGroupController {

    private final ToolGroupAdminService service;

    public ToolGroupController(ToolGroupAdminService service) {
        this.service = service;
    }

    @GetMapping
    public Mono<List<ToolGroupViews.ToolGroupView>> list() {
        return blocking(service::list);
    }

    @GetMapping("/{groupKey}")
    public Mono<ResponseEntity<?>> detail(@PathVariable String groupKey) {
        return blocking(() -> {
            ToolGroupViews.ToolGroupView view = service.find(groupKey);
            return view == null
                    ? ResponseEntity.status(404).body(Map.of("error", "工具组不存在: " + groupKey))
                    : ResponseEntity.ok(view);
        });
    }

    @PostMapping
    public Mono<ResponseEntity<?>> create(
            @RequestBody ToolGroupViews.ToolGroupUpsert body,
            @RequestHeader(value = "X-Operator", required = false) String operator) {
        return blocking(() -> {
            if (!service.create(body, operator)) {
                return ResponseEntity.status(409)
                        .body(Map.of("error", "工具组已存在: " + body.groupKey()));
            }
            return ResponseEntity.ok(service.find(body.groupKey()));
        });
    }

    @PutMapping("/{groupKey}")
    public Mono<ResponseEntity<?>> save(
            @PathVariable String groupKey,
            @RequestBody ToolGroupViews.ToolGroupUpsert body,
            @RequestHeader(value = "X-Operator", required = false) String operator) {
        return blocking(() -> {
            if (!service.update(groupKey, body, operator)) {
                return ResponseEntity.status(404).body(Map.of("error", "工具组不存在: " + groupKey));
            }
            return ResponseEntity.ok(service.find(groupKey));
        });
    }

    @DeleteMapping("/{groupKey}")
    public Mono<ResponseEntity<?>> delete(@PathVariable String groupKey) {
        return blocking(() -> {
            if (service.find(groupKey) == null) {
                return ResponseEntity.status(404).body(Map.of("error", "工具组不存在: " + groupKey));
            }
            service.delete(groupKey);
            return ResponseEntity.ok(Map.of("deleted", groupKey));
        });
    }

    private static <T> Mono<T> blocking(Supplier<T> work) {
        return Mono.fromCallable(work::get).subscribeOn(Schedulers.boundedElastic());
    }
}
