package com.md.agentplatform.controller.permission;

import com.md.agentplatform.server.permission.PermissionRuleAdminService;
import com.md.agentplatform.server.permission.PermissionRuleReloadService;
import com.md.agentplatform.server.permission.PermissionRuleTargetRef;
import com.md.agentplatform.server.permission.PermissionRuleUpsert;
import com.md.agentplatform.server.permission.PermissionRuleView;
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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * PermissionRule 配置接口。
 *
 * <p>写操作提交后立即定向重建受影响且已装配的 Agent，避免规则已保存但运行实例仍使用
 * 旧 PermissionContext。更新规则时旧目标和新目标都要参与匹配，确保被移除的目标也能失效。
 */
@RestController
@RequestMapping("/api/permission-rules")
public class PermissionRuleController {

    private final PermissionRuleAdminService service;
    private final PermissionRuleReloadService reloadService;

    public PermissionRuleController(
            PermissionRuleAdminService service,
            PermissionRuleReloadService reloadService) {
        this.service = service;
        this.reloadService = reloadService;
    }

    @GetMapping
    public Mono<List<PermissionRuleView>> list() {
        return blocking(service::list);
    }

    @GetMapping("/{ruleKey}")
    public Mono<ResponseEntity<?>> detail(@PathVariable String ruleKey) {
        return blocking(() -> {
            PermissionRuleView view = service.find(ruleKey);
            return view == null
                    ? ResponseEntity.status(404).body(Map.of("error", "权限规则不存在: " + ruleKey))
                    : ResponseEntity.ok(view);
        });
    }

    @PostMapping
    public Mono<ResponseEntity<?>> create(
            @RequestBody PermissionRuleUpsert body,
            @RequestHeader(value = "X-Operator", required = false) String operator) {
        return blocking(() -> {
            if (!service.create(body, operator)) {
                return ResponseEntity.status(409)
                        .body(Map.of("error", "权限规则已存在: " + body.ruleKey()));
            }
            PermissionRuleView saved = service.find(body.ruleKey());
            reloadService.reloadAffected(saved.targets());
            return ResponseEntity.ok(saved);
        });
    }

    @PutMapping("/{ruleKey}")
    public Mono<ResponseEntity<?>> save(
            @PathVariable String ruleKey,
            @RequestBody PermissionRuleUpsert body,
            @RequestHeader(value = "X-Operator", required = false) String operator) {
        return blocking(() -> {
            PermissionRuleView before = service.find(ruleKey);
            if (!service.update(ruleKey, body, operator)) {
                return ResponseEntity.status(404).body(Map.of("error", "权限规则不存在: " + ruleKey));
            }
            PermissionRuleView after = service.find(ruleKey);
            reloadService.reloadAffected(unionTargets(before, after));
            return ResponseEntity.ok(after);
        });
    }

    @DeleteMapping("/{ruleKey}")
    public Mono<ResponseEntity<?>> delete(@PathVariable String ruleKey) {
        return blocking(() -> {
            PermissionRuleView removed = service.find(ruleKey);
            if (removed == null) {
                return ResponseEntity.status(404).body(Map.of("error", "权限规则不存在: " + ruleKey));
            }
            service.delete(ruleKey);
            reloadService.reloadAffected(removed.targets());
            return ResponseEntity.ok(Map.of("deleted", ruleKey));
        });
    }

    private static List<PermissionRuleTargetRef> unionTargets(
            PermissionRuleView before,
            PermissionRuleView after) {
        Map<String, PermissionRuleTargetRef> unique = new LinkedHashMap<>();
        addTargets(unique, before);
        addTargets(unique, after);
        return new ArrayList<>(unique.values());
    }

    private static void addTargets(
            Map<String, PermissionRuleTargetRef> unique,
            PermissionRuleView rule) {
        if (rule == null) {
            return;
        }
        for (PermissionRuleTargetRef target : rule.targets()) {
            unique.putIfAbsent(target.targetType() + '\u0000' + target.targetKey(), target);
        }
    }

    private static <T> Mono<T> blocking(Supplier<T> work) {
        return Mono.fromCallable(work::get).subscribeOn(Schedulers.boundedElastic());
    }
}
