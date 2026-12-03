package com.md.agentplatform.controller.permission;

import com.md.agentplatform.server.permission.PermissionRuleAdminService;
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

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** PermissionRule 配置接口。规则运行期编译不在本接口内完成。 */
@RestController
@RequestMapping("/api/permission-rules")
public class PermissionRuleController {

    private final PermissionRuleAdminService service;

    public PermissionRuleController(PermissionRuleAdminService service) {
        this.service = service;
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
            return ResponseEntity.ok(service.find(body.ruleKey()));
        });
    }

    @PutMapping("/{ruleKey}")
    public Mono<ResponseEntity<?>> save(
            @PathVariable String ruleKey,
            @RequestBody PermissionRuleUpsert body,
            @RequestHeader(value = "X-Operator", required = false) String operator) {
        return blocking(() -> {
            if (!service.update(ruleKey, body, operator)) {
                return ResponseEntity.status(404).body(Map.of("error", "权限规则不存在: " + ruleKey));
            }
            return ResponseEntity.ok(service.find(ruleKey));
        });
    }

    @DeleteMapping("/{ruleKey}")
    public Mono<ResponseEntity<?>> delete(@PathVariable String ruleKey) {
        return blocking(() -> {
            if (service.find(ruleKey) == null) {
                return ResponseEntity.status(404).body(Map.of("error", "权限规则不存在: " + ruleKey));
            }
            service.delete(ruleKey);
            return ResponseEntity.ok(Map.of("deleted", ruleKey));
        });
    }

    private static <T> Mono<T> blocking(Supplier<T> work) {
        return Mono.fromCallable(work::get).subscribeOn(Schedulers.boundedElastic());
    }
}
