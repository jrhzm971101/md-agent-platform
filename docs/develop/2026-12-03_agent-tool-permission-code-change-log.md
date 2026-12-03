# Agent 工具组与 Agent 授权代码修改日志

> 项目：`Md-Agent-Platform` + `agent-contro-plane`
> 起始日期：2026-12-03
> 规则：后续每次代码修改或微调都追加一节，不覆盖历史记录。

## 2026-12-03 / TG-AUTH-001 / 工具组页面与 SkillToolGroup 基线

### 背景

实现 Agent 域授权的第一阶段：工具组、组内工具、Agent 绑定、SkillToolGroup 装配和工具组管理页面。

### 代码变更

- 新增 `md_tool_group`、`md_tool_group_member`、`md_agent_tool_group`。
- 新增工具组 CRUD API 和前端 `/tool-groups` 页面。
- 工具组必须绑定 Skill，装配时创建 inactive 的 `SkillToolGroup`。
- 组绑定 Skill 自动并入 Agent 可加载 Skill 清单。
- Agent 直接工具与工具组成员按并集去重；同一工具直接绑定时保持始终可用。
- 抽取顶层 `ToolGroupSpec` 和 `ToolGroupRuntimeConfig`，避免在实体/定义类中嵌套业务模型。

### 涉及范围

- `Md-Agent-Platform/md-agent-server`
- `Md-Agent-Platform/md-agent-bootstrap`
- `agent-contro-plane/src`

### 验证

- 后端编译通过。
- SkillToolGroup 单元测试通过。
- 前端 TypeScript 检查、生产构建和相关路由/API 契约测试通过。

## 2026-12-03 / TG-AUTH-002 / Agent 绑定回归 Agent 域

### 修改原因

工具组是能力资源，Agent 才是授权主体。原先在工具组页面维护 Agent 绑定，导致操作入口与领域归属不一致。

### 目标行为

- `md_agent_tool_group` 的写入入口改到 `AgentDefinitionBundle`。
- Agent 新建、详情、保存、版本快照和回滚统一包含 `toolGroupKeys`。
- 工具组页面只维护工具组、组内工具与激活 Skill，不再维护 Agent 绑定。
- 工具组删除仍反向检查是否被 Agent 引用，并拒绝删除被引用的工具组。

### 实施状态

- [x] `AgentDefinitionBundle` 增加 `toolGroupKeys`。
- [x] 工具组 API 模型移除 `agentNames`。
- [x] 工具组服务停止写入 Agent 绑定。
- [x] MyBatis Store 读写 Agent 工具组绑定。
- [x] Agent 详情与新建页面增加工具组编排。
- [x] 删除工具组页面的 Agent 绑定控件。
- [x] 回归测试与构建验证。

### 后端实现

- `AgentDefinitionBundle.toolGroupKeys` 成为 Agent 绑定工具组的权威读写字段。
- `MyBatisControlPlaneStore` 在 Agent 读取、批量读取、保存、删除、发布快照和回滚中处理工具组绑定。
- Agent 保存时校验工具组存在、去除重复和空键，并在同一事务内整体替换 `md_agent_tool_group`。
- `ToolGroupAdminService` 不再接收或写入 `agentNames`，只保留删除工具组时的反向引用保护。
- `ToolGroupRuntimeConfig` 改为根据 Bundle 中的 `toolGroupKeys` 解析，不再由工具组服务反向查询 Agent 绑定。
- 同步修正 Agent 行束“6 张表”等过期注释为“主表 + 6 张关联/绑定表”。

### 前端实现

- REACT Agent 新建向导增加工具组选择。
- HARNESS Agent 新建向导增加工具组选择。
- Agent 详情“引用”页增加工具组选择卡片。
- Agent 卡片展示工具组绑定数量，并支持按工具组键搜索。
- 工具组页面删除“绑定 Agent”表格列和编辑控件。

### 验证

- 后端编译通过。
- 后端测试编译通过。
- 前端 `vue-tsc` 通过。
- 工具组页面、Agent 详情、Agent 新建和 HARNESS 路由冒烟测试通过。
- 工具组 API 契约测试通过。

### 文档同步

- `Agent工具权限与RBAC简化落地方案.md` 更新 `md_agent_tool_group` 的实际列定义。
- 明确 Agent 是工具组绑定的唯一维护主体，绑定随 `AgentDefinitionBundle.toolGroupKeys` 保存、发布和回滚。

---

## 2026-12-03 / PLAN-001 / 建立 Agent 域授权实施计划

### 修改原因

将前一日讨论的 ToolGroup、PermissionRule、运行期权限、确认审批、管理员审批、
RBAC 和平台迁移内容拆分为可逐项 review、逐项验收的小步骤。

### 文档变更

- 新增 `Agent域授权与RBAC实施计划.md`。
- 标记工具组与 Agent 绑定改造已完成。
- 将下一步明确为数据库迁移、真实联调和权限规则后端。

### 行为影响

- 本次仅新增实施计划和日志，不修改运行代码。

---

## 2026-12-03 / RULE-001 / PermissionRule 后端基础能力

### 修改原因

开始实施计划的 B01–B03：先让权限规则可维护并完成目标校验，再进入运行期编译。

### 代码变更

- 新增 `md_permission_rule`、`md_permission_rule_target` 和增量 SQL。
- 新增规则实体、目标 Mapper、CRUD 服务及 `/api/permission-rules` 接口。
- 支持一个规则绑定多个 Tool / ToolGroup。
- `TOOL` 目标使用模型侧 `@Tool` 名，`TOOL_GROUP` 目标使用 `group_key`。
- 校验 Tool 和 ToolGroup 存在，并自动去除重复目标。
- 包含 ToolGroup 的规则禁止配置参数级 `ruleContent`。
- 保存规则时递增版本并整体替换目标关系。

### 涉及文件

- `md-agent-bootstrap/src/main/resources/db/init.sql`
- `md-agent-bootstrap/src/main/resources/db/permission-rule-schema-upgrade-2026-12-03.sql`
- `md-agent-server/src/main/java/com/md/agentplatform/server/permission/`
- `md-agent-server/src/main/java/com/md/agentplatform/server/controlplane/store/entity/PermissionRule*.java`
- `md-agent-server/src/main/java/com/md/agentplatform/server/controlplane/store/mapper/PermissionRule*.java`
- `md-agent-bootstrap/src/main/java/com/md/agentplatform/controller/permission/PermissionRuleController.java`

### 行为影响

- 当前只提供规则配置能力，尚未影响 Agent 工具调用。
- 运行期规则编译、PermissionMode 和前端规则页面属于后续阶段。

### 验证

- 后端全量编译通过。
- `PermissionRuleAdminServiceTest` 通过。
- 集成测试建表与清理范围同步包含 PermissionRule 两张表。

---

## 2026-12-03 / RULE-002 / PermissionRule 前端管理页面

### 修改原因

完成 PermissionRule 阶段的页面闭环，使规则无需直接操作数据库即可维护。

### 代码变更

- 新增 `/permission-rules` 页面和侧边栏入口。
- 支持规则列表、关键字/行为筛选、新建、编辑、启停和删除。
- 支持一条规则绑定多个工具和多个工具组。
- Tool 目标选择模型侧 `@Tool` 名，ToolGroup 目标展示 group-key 与激活 Skill。
- 包含 ToolGroup 时禁用参数匹配内容，并在页面内解释原因。
- 新增前端 API 类型、请求封装、查询键、路由、契约测试和冒烟测试。

### 行为影响

- 页面目前只管理规则配置，尚不影响 Agent 运行期工具调用。
- 规则模拟器（B05）和 PermissionContext 编译保留为后续步骤。

### 验证

- 前端 `vue-tsc` 通过。
- `/permission-rules` 路由冒烟测试通过。
- PermissionRule API 契约测试通过。
- 前端生产构建通过。

---

## 2026-12-03 / RULE-003 / 工具与工具组影响规则反向查询

### 修改原因

规则配置以权限规则页面为唯一写入口，但工具维护人员需要从资源侧快速看到哪些规则会影响当前工具或工具组。

### 代码变更

- 工具页新增“影响规则”数量列和详情区块。
- 工具页汇总直接 Tool 规则与所在 ToolGroup 的组级规则，并标注规则来源。
- 工具组页新增“影响规则”数量列和只读弹窗。
- 工具组弹窗区分工具组级规则与成员工具规则。
- 工具、工具组页面只提供查看和跳转到规则页，不提供规则绑定写入控件。
- 增加交互冒烟测试，验证直接规则、继承规则、组级规则和成员规则均能展示。

### 行为影响

- 不新增后端接口，复用 `/api/permission-rules`、工具目录和工具组目录在前端计算反向关系。
- 规则写入仍统一在 `/permission-rules` 完成。

### 验证

- 前端 `vue-tsc` 通过。
- 工具与工具组“影响规则”交互测试通过。

---

## 2026-12-03 / RUNTIME-001 / 运行期权限编译与预览

### 修改原因

让 PermissionRule 从“可配置数据”进入 Agent 实际工具调用链路，并统一 ReAct 与 Harness 两条装配链。

### 代码变更

- `md_agent_runtime` 新增 `permission_mode`，存量 Agent 默认 `BYPASS`。
- Agent 新建和详情页支持选择 `DEFAULT / ACCEPT_EDITS / EXPLORE / BYPASS / DONT_ASK`。
- 新增 `RuleContextCompiler`，把直接 Tool 规则和 ToolGroup 规则展开为 AgentScope PermissionContextState。
- ReActAgent 与 HarnessAgent 均安装编译后的 PermissionContext。
- DENY/ASK 优先于 ALLOW；BYPASS 不覆盖显式 DENY/ASK。
- 新增确定性 `ruleContent` 匹配语法和 `PermissionAwareTool` 包装，支持注解式工具参数规则。
- 新增 `GET /api/agents/{agentName}/permissions` 有效权限预览。
- Agent 详情新增“运行期权限”页，展示模式、有效工具、直接/组绑定来源和命中规则。

### 涉及文件

- `md-agent-bootstrap/src/main/resources/db/runtime-permission-mode-upgrade-2026-12-03.sql`
- `md-agent-server/src/main/java/com/md/agentplatform/server/permission/`
- `md-agent-server/src/main/java/com/md/agentplatform/server/agent/PermissionAwareTool.java`
- `md-agent-server/src/main/java/com/md/agentplatform/server/agent/ConfigurableAgentBuilder.java`
- `md-agent-bootstrap/src/main/java/com/md/agentplatform/controller/permission/AgentPermissionController.java`
- `agent-contro-plane/src/pages/AgentDetailPage.vue`

### 验证

- 后端编译和测试编译通过。
- RuleContextCompiler、PermissionAwareTool、PermissionRule 服务测试通过。
- 前端 TypeScript、运行期权限预览路由测试和 API 契约测试通过。
- 前端生产构建通过。

---

## 2026-12-03 / TOOLCAT-001 / 统一注解工具与 ToolBase 工具发现

### 修改原因

运行期权限需要同时支持普通 `@Tool` 和自定义 `AgentTool/ToolBase`。原先工具目录只扫描
`@Tool` 方法，导致 ToolBase Bean 无法进入工具目录、ToolGroup、规则目标和有效权限预览。

### 代码变更

- 新增 `@PlatformTool` 平台工具发现标记，只扫描显式标记的 Bean。
- `ToolCatalog` 支持普通 Bean 的 `@Tool` 方法和直接实现 `AgentTool/ToolBase` 的 Bean。
- `ToolMeta` 增加 `kind=ANNOTATION|AGENT_TOOL`。
- `ConfigurableAgentBuilder` 对 ToolBase 直接注册，对注解工具按参数规则决定是否使用 `PermissionAwareTool`。
- 现有 59 个含 `@Tool` 方法的工具类全部标记 `@PlatformTool`。
- 前端工具目录展示定义方式 `@Tool` 或 `ToolBase`。

### 行为影响

- 未标记 `@PlatformTool` 的 Spring Bean 不再进入工具目录。
- ToolBase Bean 自身的 `matchRule / checkPermissions / generateSuggestions` 不会被装饰器替换。
- 注解工具仍使用 `PermissionAwareTool` 补充通用参数匹配。

### 验证

- 后端全量编译通过。
- `ToolCatalogTest`、`UnifiedToolRegistrationTest`、`RuleContextCompilerTest`、`PermissionAwareToolTest` 通过。
- 前端 TypeScript 检查和工具目录路由测试通过。
- 源码扫描确认 59 个注解工具文件全部带有 `@PlatformTool`。

---

## 2026-12-03 / CONFIRM-001 / 当前用户工具确认闭环

### 修改原因

PermissionEngine 已经能够产生 ASK 决策，但缺少聊天页的用户确认与恢复调用链路。

### 后端变更

- 新增 `confirm` SSE 帧和 `WAITING` 收口状态。
- 映射 `RequireUserConfirmEvent`，展示 toolCallId、工具名、参数和有效期。
- 新增进程内待确认缓存，默认 10 分钟有效、一次性消费。
- 新增 `POST /api/agents/{agentName}/confirm`。
- 恢复时只接收 `toolCallId + approved`，工具参数始终使用服务端缓存。
- 使用 `ConfirmResult`、原用户和原会话恢复 AgentScope 执行。

### 前端变更

- ChatFrame 和 ChatTurn 增加确认状态。
- 新增逐工具“仅本次允许 / 始终允许 / 拒绝”确认弹窗，以及全部允许本次 / 全部拒绝快捷操作。
- “始终允许”通过 ConfirmResult 携带工具级 ALLOW 规则写入当前用户权限状态。
- 确认期间禁止发送新消息和新对话。
- 恢复流继续更新同一条 assistant 消息，并保留首次 runId。
- 增加确认状态机和恢复调用单测。

### 当前限制

- 待确认项保存在进程内，服务重启后失效。
- 当前只支持当前用户确认；管理员异步审批仍未实现。

### 验证

- `ChatStreamServiceTest` 通过，覆盖 confirm 帧、WAITING 状态和 ConfirmResult 恢复。
- `AgentChatControllerTest` 通过，覆盖确认参数校验和 confirm SSE 序列化。
- 前端确认状态机测试通过。
- 前端 TypeScript 和生产构建通过。

---

## 2026-12-03 / DOC-001 / 修改日志迁入开发文档目录

### 修改原因

让 Agent 域权限开发日志与 `Md-Agent-Platform` 的开发文档统一存放、检索和版本管理。

### 文档变更

- 将原日志迁入 `Md-Agent-Platform/docs/develop/`。
- 按目录规范命名为 `2026-12-03_agent-tool-permission-code-change-log.md`。
- 在 `docs/develop/README.md` 增加日志索引。

### 行为影响

- 仅调整文档存放位置和索引，不修改运行代码。

---

## 2026-12-03 / RULE-004 / 权限规则变更后自动定向重载 Agent

### 修改原因

PermissionContext 在 Agent 装配时编译并随运行时实例缓存。此前规则 CRUD 只写数据库，
规则修改后已启动的 Agent 仍使用旧权限上下文；例如 `git-worktree-add` 新增 ASK 后，
下一次调用仍可能直接执行，直到人工点击“重建实例”或重启服务。

### 代码变更

- 新增 `PermissionRuleReloadService`，规则写入后定位受影响的已加载 Agent。
- Tool 规则匹配 Agent 的有效工具名。
- ToolGroup 规则只匹配已绑定该组且存在非直接绑定成员的 Agent，与运行期编译规则保持一致。
- 更新规则时使用旧目标和新目标并集，确保被移除的旧目标也会失效。
- 创建、修改、删除规则后自动重建受影响 Agent，不再要求页面手动刷新。
- 前端规则保存/删除成功后失效 Agent 查询族，同步刷新列表、详情和运行期权限预览缓存。
- 单个 Agent 重建失败不阻止其他 Agent 重载，也不回滚已经提交的规则数据。

### 涉及文件

- `md-agent-server/src/main/java/com/md/agentplatform/server/permission/PermissionRuleReloadService.java`
- `md-agent-bootstrap/src/main/java/com/md/agentplatform/controller/permission/PermissionRuleController.java`
- `agent-contro-plane/src/pages/PermissionRulesPage.vue`
- `md-agent-server/src/test/java/com/md/agentplatform/server/permission/PermissionRuleReloadServiceTest.java`
- `md-agent-bootstrap/src/test/java/com/md/agentplatform/controller/permission/PermissionRuleControllerTest.java`

### 行为影响

- 规则保存成功后，正在运行的受影响 Agent 会立即换用新的 PermissionContext。
- 未加载或停用的 Agent 不因规则保存而被意外实例化。
- 运行时重建失败会记录错误日志，规则保存结果仍以数据库事务结果为准。

### 验证

- 定向匹配 Tool 目标测试通过。
- ToolGroup 直接成员覆盖测试通过。
- 单 Agent 失败不影响其他 Agent 重建测试通过。
- 创建、更新、删除规则后触发重载的控制器测试通过。

---

## 2026-12-03 / POLICY-SYNC-001 / 已有会话同步最新权限上下文

### 修改原因

ReAct 会把 `PermissionContext` 随 `AgentState` 持久化到会话状态库。已有会话再次调用时，
框架优先加载状态库中的旧上下文，因此只重建 Agent 实例不足以保证规则变更生效。
实际链路中，`console:console-92973518` 仍保存空的 ASK/DENY/ALLOW 规则，导致
`git-worktree-add` 的 ASK 规则没有进入执行前检查。

### 代码变更

- Agent 装配成功后，`RuleContextCompiler` 才发布并缓存该 Agent 的最新 `PermissionContextState`。
- 权限预览仍执行纯编译，不会覆盖正在运行的策略缓存。
- Agent 删除时同步释放对应策略缓存。
- `AgentManager.stream` 在 ReAct/Harness 工具执行前比较当前会话与最新上下文。
- 上下文不一致时调用 `replacePermissionContext` 更新会话缓存与持久化状态。
- 上下文一致时跳过写入，避免每轮对话产生无效状态更新。

### 行为影响

- 历史会话无需清空，也无需新建 session，下一轮调用自动迁移到最新权限策略。
- 规则变更后，新会话和已有会话都使用同一份最新静态权限规则。
- 当前会话权限模式由 Agent 最新配置决定，避免历史 BYPASS 状态长期覆盖新规则。

### 涉及文件

- `md-agent-server/src/main/java/com/md/agentplatform/server/permission/RuleContextCompiler.java`
- `md-agent-server/src/main/java/com/md/agentplatform/server/agent/AgentManager.java`
- `md-agent-server/src/test/java/com/md/agentplatform/server/agent/AgentManagerPermissionSyncTest.java`
- `md-agent-server/src/test/java/com/md/agentplatform/server/permission/RuleContextCompilerTest.java`

### 验证

- 旧会话空权限上下文替换测试通过。
- 上下文已一致时跳过重复持久化测试通过。
- 权限规则定向重载、上下文编译测试通过。

---

## 日志模板

```text
## YYYY-MM-DD / <编号> / <变更标题>

### 修改原因
### 代码变更
### 涉及文件
### 行为影响
### 验证结果
```
