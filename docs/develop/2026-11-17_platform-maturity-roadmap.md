# 平台成熟度路线图（2026-11 起）

> 版本：v1.2
> 日期：2026-11-17
> 适用范围：Md-Agent-Platform
> 框架基线：`io.agentscope:2.1.0-BETA1`（官方）
> 关联文档：
> - `docs/develop/2026-09-22_architecture-overview.md`
> - `docs/agent-production-readiness.md`
> - <https://java.agentscope.io/v2/zh/docs>
>
> 变更记录：
> - v1.1（2026-11-17）：增加前后端全栈视角、工具组、前端信息架构、全栈排期与小能力清单。
> - v1.2（2026-11-17）：增加工作区与会话状态存储治理：三层模型、四张存储面、路由、生命周期、迁移、配额、备份与前后端工作项。

## 1. 目标与边界

### 1.1 一句话目标

把平台从「能跑 Agent 的控制面」推进到「可治理、可隔离、可编排、可运营」的企业级 Harness Agent 平台。

### 1.2 成熟的七个维度

| 维度 | 成熟标志 |
| --- | --- |
| 安全治理 | 每个用户/请求的能力可见、可裁剪、可审批；默认最小权限 |
| 运行时可靠 | 长会话有界、可中断、跨副本可恢复；失败可定位 |
| 执行隔离 | 不可信代码与命令不接触业务 Pod 的权限、数据和网络 |
| 编排能力 | 审批、并行、定时、子流程可持久化恢复，可版本化 |
| 可观测运营 | 指标、链路、成本、审计、告警形成闭环 |
| 存储治理 | 工作区与会话状态可解释、可清理、可迁移、可恢复；无孤儿、有配额、有备份 |
| 研发效能 | 变更可评测、可灰度、可回滚；契约和文档同步 |

### 1.3 明确不做

- 不追求与 AgentScope 100% 功能对齐；只补齐业务需要的组合。
- 不自研 LLM、向量库、消息队列、调度器。
- 不开放 stdio MCP；保持「只支持远端 MCP」的现有安全边界。
- 不做通用 IDE、低代码画布或任意代码托管平台。
- 不接所有渠道；渠道按真实业务准入，一个渠道一套契约测试。

## 2. 现状基线

### 2.1 已有优势

| 能力 | 现状 |
| --- | --- |
| 控制面 | 六类资源 + 模型，草稿/发布/回滚/快照齐全 |
| 运行链路 | 中间件采集 → 事件落库 → SSE → 前端成树 |
| 渠道 | 飞书 / 企微 / GitLab + `GatewayBootstrap` 多 Agent 路由 |
| 工作区 | `LOCAL` / `REMOTE` 两种后端，skills / subagents / AGENTS.md 已接 |
| 会话与状态 | 会话聚合、状态分库、页面可查可删 |
| 模型 | DB 化、formatter、fallback model |
| 度量 | run/event 级 token 统计已存在 |

### 2.2 关键缺口

| 缺口 | 影响 |
| --- | --- |
| 权限硬编码 `BYPASS` | 任何已装配工具都可执行，没有人工闸门 |
| 无 Capability Grant | 无法按用户/角色裁剪技能与工具 |
| 无沙箱/快照/执行锁 | Agent 的 shell 直接跑在业务 Pod 内 |
| 工作流只有 3 类节点 | 审批、并行、定时、子流程都不可用 |
| 无评测/回归 | prompt、模型、技能变更无法量化比较 |
| 多副本热装配未闭环 | 发布只对当前实例生效 |
| 鉴权/CORS/审计未收口 | 上线前必须补 |
| 工作区/状态存储无统一视图 | 文件与 state 分属四套存储，排查和交接靠人 |
| 存储无生命周期、配额、迁移、备份 | 数据只增不减；改 `fs_backend` 即视图分裂；恢复未验证 |

### 2.3 依赖基线

- 生产继续使用官方 `io.agentscope:2.1.0-BETA1`。
- `io.github.ck-ys.agentscope:2.1.0-ckys5` 只用于特性调研，不进入生产依赖。
- 需要 2.1.0 main 的新能力（Capability Grant、journal、K8s 沙箱）时，走「官方升级」或「公司内部构建」，不走个人命名空间。详见第 7 节。

## 3. 能力组合（Portfolio）

### 3.1 安全治理

| ID | 能力 | 现状 | 目标 | 阶段 |
| --- | --- | --- | --- | --- |
| G-01 | Permission Mode | 硬编码 `BYPASS` | 按 Agent 配置 `DEFAULT` / `EXPLORE` / `DONT_ASK` / `ACCEPT_EDITS` | P1 |
| G-02 | Permission Rules | 无 | SQL 写、git push、shell、删除文件配置 `DENY` / `ASK` | P1 |
| G-03 | HITL 审批 | 无 | ASK 挂起/恢复、SSE 事件、前端审批卡片、超时策略 | P1 |
| G-04 | Capability Grant | 无 | 按 `userId` / 角色裁剪 skills、toolGroups、tools | P1 |
| G-05 | Skill 治理 | 仓库 `writeable=true` | Agent 侧只读；控制面写；Promotion Gate；禁止 autoPromote | P1 |
| G-06 | 鉴权与租户 | 未收口 | API 鉴权、租户隔离、CORS、配置脱敏、TestController 收口 | P0/P1 |
| G-07 | 审计 | 只有 trace | 谁在何时执行了什么工具、是否审批、结果如何 | P1 |

### 3.2 运行时可靠

| ID | 能力 | 现状 | 目标 | 阶段 |
| --- | --- | --- | --- | --- |
| R-01 | 会话历史模式 | 强制 `legacySessionHistory(true)` | 明确 EVENT_LOG / LEGACY 取舍并迁移 | P2 |
| R-02 | 上下文压缩 | 已接线，默认关 | 按 Agent 模板配置阈值；补 overflow 兜底 | P2 |
| R-03 | 工具结果驱逐 | 已接线，默认关 | 默认开启；按工具配置排除项 | P2 |
| R-04 | 长期记忆 | 默认开启，缺保留期 | 配 retention、consolidation 模型与预算 | P2 |
| R-05 | 中断 | 框架有 `interrupt()`，平台未暴露 | per-session 取消 API + 前端停止按钮 | P2 |
| R-06 | 结构化输出 | 框架支持，平台未暴露 | API + 工作流节点可直接拿 JSON | P2 |
| R-07 | WorkspaceIndex | 未启用 | Remote 模式文件列表/搜索走索引 | P2 |
| R-08 | 并发控制 | `checkRunning` 可配 | 同会话串行化；跨会话并发 | P2 |
| R-09 | 多副本热装配 | 仅进程内 | Redis pub/sub 或 MQ 广播发布事件 | P2 |

### 3.3 执行隔离

| ID | 能力 | 现状 | 目标 | 阶段 |
| --- | --- | --- | --- | --- |
| I-01 | 执行后端 SPI | `LOCAL` / `REMOTE` | 增加 `SANDBOX`；不可用时 fail-closed | P3 |
| I-02 | K8s 沙箱 | 无 | `SandboxTemplate` / WarmPool / SandboxClaim + PVC | P3 |
| I-03 | 运行时镜像契约 | 无 | POSIX 工具链 + 8888 HTTP API + 健康检查 | P3 |
| I-04 | 快照 | 无 | OSS / Redis / JDBC 选型；跨副本恢复 | P3 |
| I-05 | 执行锁 | 无 | 同 `userId` 并发互斥，防后写覆盖 | P3 |
| I-06 | 产物交付 | 无 | `artifactDeliveryTarget` + `deliver_artifact` | P3 |

### 3.4 编排能力

| ID | 能力 | 现状 | 目标 | 阶段 |
| --- | --- | --- | --- | --- |
| O-01 | 工作流 DAG | 顺序执行 | 并行分支 + join 语义 | P4 |
| O-02 | 审批节点 | 未支持 | 持久化审批、超时、升级、审计 | P4 |
| O-03 | 定时/信号节点 | 未支持 | 挂起 + 跨进程恢复 | P4 |
| O-04 | 子流程/Team | 未支持 | subrun 版本锁 + Team 实体 | P4 |
| O-05 | 评测/回归 | 无 | 数据集、指标、CI gate、A/B | P4 |
| O-06 | 版本化/灰度 | 有发布/回滚 | run 关联版本；灰度与自动回滚 | P4 |
| O-07 | 子 Agent 暴露 | 无 | 用户可直接与子 Agent 对话 | P4 |

### 3.5 可观测与运营

| ID | 能力 | 现状 | 目标 | 阶段 |
| --- | --- | --- | --- | --- |
| P-01 | OTEL | 自研 trace | OTLP 导出 + 标准 span/metric | P2 |
| P-02 | 指标/SLO | 无 | 成功率、延迟、错误率、上下文溢出率 | P2 |
| P-03 | 限流/配额 | 无 | 每用户/每 Agent QPS、并发、token 预算 | P2 |
| P-04 | 成本 | 有 token 统计 | 成本分摊、预算告警、缓存命中率 | P2 |
| P-05 | 容灾备份 | 未验证 | 状态/工作区/技能备份与恢复演练 | P5 |
| P-06 | 供应链安全 | 无 | SBOM、依赖扫描、镜像签名、密钥轮换 | P5 |

### 3.6 研发效能

| ID | 能力 | 现状 | 目标 | 阶段 |
| --- | --- | --- | --- | --- |
| D-01 | 契约测试 | 已有部分 | 所有对外端点 method/path/载荷锁定 | P0 |
| D-02 | ADR | 无 | 关键决策有记录、可追溯 | P0 |
| D-03 | 依赖一致性 | 无 | CI 检查禁止混用 `io.agentscope` 与 fork group | P0 |
| D-04 | 模板与文档 | 分散 | Agent 模板、接入指南、运维手册 | P5 |

### 3.7 工作区与状态存储

> 存储不是「附件」，而是平台的一等资源。判断标准不是「数据有没有落库」，而是「能不能解释、能不能清理、能不能迁移、能不能恢复」。

| ID | 能力 | 现状 | 目标 | 阶段 |
| --- | --- | --- | --- | --- |
| S-01 | 统一存储模型与盘点 | 页面分散、无统一视图 | `StorageDescriptor` + 总览/详情 API；任何对象可回答「在哪、谁的、谁写的、多大、留多久」 | P0 |
| S-02 | 存储地图 | 路由只在装配期存在 | 逻辑路径 → 路由段 → 命名空间 → 物理库表可查询、可自检 | P0 |
| S-03 | 工作区浏览器 v2 | 只能按目录浏览 | 展示 backend/version/writer/size/checksum；预览、下载、diff、版本历史 | P1 |
| S-04 | 会话状态管理 v2 | 可查可删，但缺映射与体积 | agent → state table → session → 行数/字节/最近写入可查；删除有影响面 | P1 |
| S-05 | 保留策略与 GC | 无 | 按层/Agent/命名空间配 TTL、宽限期、dry-run、分批清理、审计 | P1 |
| S-06 | 孤儿检测与清理 | 无 | Agent 改名/删除后的 KV 命名空间、state 表、本地残留、空表可检测可清理 | P1 |
| S-07 | 配额与容量 | 无 | 按 Agent/用户/租户限制 bytes/rows/files；软硬阈值、告警、明确错误码 | P1 |
| S-08 | 存储迁移 | 无；改 `fs_backend` 即视图分裂 | LOCAL↔REMOTE、DB→DB、Agent 改名迁移；dry-run、diff、校验、切换、回滚 | P2 |
| S-09 | 一致性备份与恢复 | 未验证 | 四个库的一致性快照、恢复顺序、校验、演练、RPO/RTO | P2 |
| S-10 | 存储指标与健康 | 无 | 按命名空间统计行数/字节/增长/写延迟/错误；索引陈旧、孤儿、表膨胀告警 | P0/P2 |
| S-11 | 会话历史模式 | HARNESS 强制 LEGACY | 明确 EVENT_LOG / LEGACY 取舍；state 增长有界；必要时迁移 | P2 |
| S-12 | 多副本与本地路径 | `code/`、`.index/` 本地；`bus` 无 uid | 明确 single-writer/共享存储；索引可重建；bus/transcripts 归属闭环 | P2 |
| S-13 | WorkspaceIndex | 未启用 | REMOTE 下列表/搜索走索引；可重建、可校验、可降级 | P2 |
| S-14 | 存储安全与审计 | 有局部校验，缺回归与审计 | 命名空间/路径/表名白名单；静态加密；PII 脱敏；所有存储操作可审计 | P1 |
| S-15 | 沙箱存储统一 | 沙箱尚未落地 | PVC/快照/产物复用同一 `StorageDescriptor` 与生命周期，不另起真相源 | P3 |

## 4. 分阶段计划

> 估算口径：2 名后端 + 1 名前端，按人周粗略估算；实际按人力调整。

### Phase 0：基线与护栏（第 1-2 周）

**目标**：先把「不该发生的」挡住，建立可度量的起点。

工作项：

- [ ] P0-1 写 `ADR-0001`：依赖策略。明确官方 2.1.0-BETA1、fork 使用边界、内部构建流程。
- [ ] P0-2 修 K8s 安全基线：去掉 `cluster-admin`；`hostPath` 改 PVC；`runAsNonRoot`；`readOnlyRootFilesystem`；`drop: ALL`；资源 limits；NetworkPolicy。
- [ ] P0-3 shell 默认关：`disable_shell_tool` 默认 1；按 Agent 显式开启；`REMOTE` 模式不提供 shell。
- [ ] P0-4 依赖一致性：统一 `agentscope-version`；`agentscope-extensions-jev` 改为属性；CI 加 `dependency:tree` 检查。
- [ ] P0-5 基线度量：run 数、成功率、p95 延迟、token、错误分类，先出日报。
- [ ] P0-6 评测骨架：10 条 golden case，覆盖知识问答、SQL、日志检索、GitLab、审批拒绝。
- [ ] P0-7 安全自查：CORS、鉴权、TestController、配置脱敏列成清单。
- [ ] P0-8 最小身份层：接 IdP；`operator` 改为登录态；角色与 403；审计主体。
- [ ] P0-9 存储只读盘点：S-01 / S-02 / S-10 先做查询与可视化，回答「某个 Agent 的文件和状态到底在哪」；本阶段只读，不做删除、GC、迁移。

**交付物**：安全基线 PR、ADR、依赖检查 CI、基线看板、评测脚本、存储盘点与地图。

**验收**：

- [ ] 生产命名空间内不存在 `cluster-admin` 的 Agent Pod。
- [ ] 未显式开启的 Agent 没有 shell 工具。
- [ ] CI 能在依赖树出现两套 AgentScope group 时失败。
- [ ] 10 条 golden case 可一键跑完并输出通过率。
- [ ] 任一 Agent 的详情页能直接看到 `fs_backend`、工作区物理位置、KV 命名空间、state 库/表和最近写入时间。
- [ ] 存储总览能按 Agent / 用户统计 rows、bytes、最近写入与增长趋势。

### Phase 1：治理闭环（第 3-8 周）

**目标**：让「谁可以用什么、什么时候必须审批」成为平台能力，而不是约定。

工作项：

- [ ] G-01 把 `PermissionMode.BYPASS` 改为按 Agent 配置；默认 `DEFAULT` 或 `EXPLORE`。
- [ ] G-02 建规则：SQL 写、git push、shell、删除文件默认 `ASK` 或 `DENY`；危险路径检查不可绕过。
- [ ] G-03 HITL 最小闭环：ASK 挂起 → SSE 通知 → 前端审批卡片 → 恢复执行；定义超时（拒绝/自动放行）策略。
- [ ] G-04 Capability Grant：先做版本升级 spike；确认 `CapabilityResolver` 可用后按 `userId` 裁剪 skills/tools/toolGroups。
- [ ] G-05 Skill 治理：Agent 侧 `writeable(false)`；控制面写；接 `SkillPromotionGate`；`autoPromote=false`；补 skill 漂移校验接口。
- [ ] G-06 鉴权与租户：API 鉴权、租户隔离、CORS 白名单、配置脱敏、TestController 收口。
- [ ] G-07 审计：记录 operator、userId、sessionId、tool、参数摘要、审批结论、结果状态。
- [ ] S-03 工作区浏览器 v2：展示 backend/version/writer/size；补 diff、下载、版本历史入口。
- [ ] S-04 会话状态管理 v2：建立 agent → state 表 → session 的映射与体积视图；删除前展示影响面。
- [ ] S-05 保留策略：按层/Agent/命名空间配 TTL 与宽限期；GC 先 dry-run，再分批执行。
- [ ] S-06 孤儿检测：覆盖孤儿 KV 命名空间、孤儿 state 表、配置与物理不一致、本地残留、框架空表。
- [ ] S-07 配额：按 Agent/用户/租户限制 bytes/rows/files；软硬阈值、告警、明确错误码。
- [ ] S-14 存储安全：命名空间/路径/表名白名单回归测试；静态加密；PII 脱敏；存储操作审计。

**交付物**：权限配置页、审批 API/SSE/前端卡片、CapabilityResolver、技能只读仓库、审计查询、存储浏览器与治理页。

**验收**：

- [ ] 生产环境 0 个 `BYPASS` Agent。
- [ ] 所有写操作要么被 `DENY`，要么产生审批记录。
- [ ] 同一 Agent 对不同用户返回不同的工具/技能集合。
- [ ] Agent 无法直接写 skill；只能走控制面 + 发布。
- [ ] 审计能回答「谁在什么时候批准了什么」。
- [ ] 任意文件详情能看到 backend、version、writer、size、updatedAt；版本历史可查看。
- [ ] 删除会话/Agent 前必须展示影响面；执行后不产生未登记的孤儿数据。
- [ ] 保留策略 dry-run 能列出将删除的对象、行数、字节与释放空间。
- [ ] 超配额请求返回明确错误码并产生告警，不出现静默失败。

### Phase 2：运行时可靠（第 9-14 周）

**目标**：长会话不爆、可停止、跨副本一致、问题可观测。

工作项：

- [ ] R-01 明确 EVENT_LOG / LEGACY 取舍；补 run ↔ 定义版本关联。
- [ ] R-02 压缩模板：给 HARNESS 配 `triggerTokens` / `keepTokens`；给 REACT 提供代码侧截断方案。
- [ ] R-03 工具结果驱逐默认开启；大结果落盘 + 预览。
- [ ] R-04 记忆保留期与 consolidation 模型；按 Agent 可关。
- [ ] R-05 `interrupt(userId, sessionId)` API + 前端停止按钮 + 取消后状态清理。
- [ ] R-06 结构化输出 API；工作流节点可直接消费 JSON。
- [ ] R-07 `WorkspaceIndex`；Remote 模式文件列表/搜索性能达标。
- [ ] R-08 同会话串行化；跨会话并发；多副本一致性验证。
- [ ] R-09 发布事件广播（Redis pub/sub 或 MQ），解决多副本热装配。
- [ ] S-08 存储迁移：LOCAL↔REMOTE、DB→DB、Agent 改名；先 dry-run + diff，再切换；保留回滚点。
- [ ] S-09 一致性备份：`md-agent-platform` / `md_agent_workspace` / `md_agent_state` / `agentscope` 同快照点；定义恢复顺序。
- [ ] S-11 会话历史：用真实数据评估 EVENT_LOG 与 LEGACY；给出 state 增长上限与迁移方案。
- [ ] S-12 多副本存储：明确 `code/` 的 single-writer 或共享存储；`.index/` 可重建；`bus`/transcripts 补齐归属。
- [ ] S-13 WorkspaceIndex：REMOTE 模式启用索引；提供重建、校验、失效降级。
- [ ] P-01 OTEL 导出；P-02 SLO 指标；P-03 限流与配额；P-04 成本看板。

**交付物**：上下文预算配置、中断 API、结构化输出、WorkspaceIndex、OTEL/指标/限流、成本报表、迁移与备份工具。

**验收**：

- [ ] 单会话 200 轮后上下文仍在上界内，无 context overflow。
- [ ] 用户点击停止后 5 秒内终止，状态可继续下一轮。
- [ ] 两个应用副本对同一 `(userId, sessionId)` 行为一致。
- [ ] 每个租户有 QPS/并发/token 配额，超限有明确错误码。
- [ ] trace 可在标准 OTLP 后端查看。
- [ ] LOCAL↔REMOTE 迁移 dry-run 的 diff 为 0 才允许切换；切换后可按 run 回滚。
- [ ] 四个库的一致性备份可恢复，恢复后文件、state、run 能互相对上。
- [ ] 多副本下同一 `(agent, userId)` 看到相同文件列表；`code/` 的行为有明确文档与测试。
- [ ] `bus` 命名空间包含租户/用户维度，不存在跨用户消息串读。

### Phase 3：执行隔离（第 15-22 周）

**目标**：需要跑代码/脚本/git 的 Agent 不再接触业务 Pod 的权限与数据。

工作项：

- [ ] I-01 定义 `ExecutionBackend` SPI：`LOCAL` / `REMOTE` / `SANDBOX`；沙箱不可用时代码类 Agent fail-closed。
- [ ] I-02 版本升级 spike：确认官方 K8s 沙箱模块；没有则按文档实现自定义后端。
- [ ] I-03 运行时镜像：`sh`、`tar`、`base64`、GNU `stat`、`grep -rHnF`、8888 HTTP API、健康检查。
- [ ] I-04 `SandboxTemplate` / `WarmPool` / `SandboxClaim` / PVC 挂 `/workspace`。
- [ ] I-05 快照：OSS / Redis / JDBC 选型；跨副本恢复；`SandboxExecutionGuard`。
- [ ] I-06 产物交付：`artifactDeliveryTarget` + `deliver_artifact`。
- [ ] I-07 爆炸半径测试：`rm -rf`、读 SA token、访问内网、fork bomb、资源耗尽。
- [ ] S-15 沙箱存储统一：PVC/快照/产物接入 `StorageDescriptor`；明确沙箱销毁后哪些数据保留、保留多久、如何恢复。

**交付物**：沙箱后端、运行时镜像、PVC/快照/执行锁、产物交付、隔离测试报告、沙箱存储生命周期。

**验收**：

- [ ] 代码类 Agent 的 shell 不在业务 Pod 内执行。
- [ ] 沙箱 Pod 重启后工作区文件不丢。
- [ ] 一个用户无法看到另一个用户的进程或文件。
- [ ] 沙箱不可用时，代码类 Agent 直接失败，不回落 LOCAL。
- [ ] 爆炸半径测试全部被限制在预期边界内。
- [ ] 沙箱销毁/重建后，工作区可按策略恢复；产物可下载、可追溯、可清理。

### Phase 4：编排成熟（第 23-32 周）

**目标**：从「串行调用几个 Agent」升级为「可审批、可并行、可恢复」的编排平台。

工作项：

- [ ] O-01 工作流引擎 v2：DAG、并行分支、join 语义。
- [ ] O-02 审批节点：持久化、超时、升级、审计、与 HITL 复用。
- [ ] O-03 定时/信号节点：挂起 + 跨进程恢复。
- [ ] O-04 subrun / Team：版本锁、父 run 关联、取消传播。
- [ ] O-05 评测：数据集、指标、CI gate、变更前后对比、A/B。
- [ ] O-06 版本化：run 关联 agent/prompt 版本；灰度发布与自动回滚。
- [ ] O-07 子 Agent 暴露：注册表、路由、SSE、权限继承。

**交付物**：工作流 v2、审批/定时/信号/子流程、评测平台、灰度发布。

**验收**：

- [ ] 审批节点端到端可跑，审批记录可追溯。
- [ ] 并行分支与 join 在失败/超时下语义明确。
- [ ] 工作流在进程重启后可恢复。
- [ ] 每次 prompt/模型/技能变更都经过评测 gate。
- [ ] 灰度可回滚，回滚后 run 可追溯到旧版本。

### Phase 5：平台运营（第 33 周起，持续）

**目标**：把平台当成产品运营，而不是一堆服务。

工作项：

- [ ] P-05 容灾：状态/工作区/技能备份、恢复演练、RPO/RTO 定义。
- [ ] P-06 供应链：SBOM、依赖扫描、镜像签名、密钥轮换。
- [ ] 存储分层与跨地域容灾：热数据留 KV/state，大文件与大结果转对象存储；跨地域备份与恢复演练。
- [ ] 多租户与 RBAC/SSO；租户级配额与账单。
- [ ] SLO、告警、值班手册、故障演练。
- [ ] 开发者体验：Agent 模板、SDK、接入指南、最佳实践。

**验收**：

- [ ] 完成一次真实恢复演练，RTO 达标。
- [ ] 安全扫描无高危；镜像可验签。
- [ ] 每个 SLO 都有看板、告警、runbook。
- [ ] 新 Agent 接入有模板和清单，不依赖口口相传。
- [ ] 存储成本可按 Agent/租户分摊；冷热分层有明确阈值与迁移记录。

## 5. 里程碑与决策门

| 时间 | 主题 | 关键交付 | 决策门 |
| --- | --- | --- | --- |
| M1 | 基线与治理起步 | 安全基线、ADR、依赖检查、权限模式、存储盘点与地图 | G0：安全基线通过 |
| M2 | 治理闭环 | 审批链路、Capability Grant、技能只读、审计、保留/孤儿/配额 | G1：红队/权限审计通过 |
| M3 | 运行时可靠 | 压缩/记忆/中断/结构化输出/OTEL/限流、迁移/备份/多副本 | G2：压测 + 多副本 + 恢复演练通过 |
| M4 | 执行隔离 | 沙箱、快照、执行锁、产物交付、沙箱存储生命周期 | G3：爆炸半径测试通过 |
| M5 | 编排第一批 | 审批节点、并行分支、工作流恢复 | G4：编排恢复演练通过 |
| M6 | 编排第二批与评测 | 定时/信号、subrun、评测 gate、灰度 | G5：评测与回滚通过 |
| M6+ | 运营 | 容灾、存储分层、供应链、SLO、开发者体验 | 季度评审 |

## 6. 指标

| 维度 | 指标 | 目标 |
| --- | --- | --- |
| 安全 | 生产 `BYPASS` Agent 数 | 0 |
| 安全 | 未审批写操作数 | 0 |
| 安全 | `cluster-admin` Pod 数 | 0 |
| 可靠 | run 成功率 | ≥ 99% |
| 可靠 | p95 首 token 延迟 | 按模型基线设定并持续下降 |
| 可靠 | context overflow 率 | < 1% |
| 可靠 | 中断成功率 | ≥ 99% |
| 质量 | 评测通过率 | 不低于基线，回归 delta ≤ 2% |
| 成本 | 单 run token / 单租户成本 | 有基线、有预算、有告警 |
| 存储 | 可解释对象占比（有 owner/backend/retention） | 100% |
| 存储 | 孤儿命名空间 / 孤儿 state 表 | 0（发现即进清理清单） |
| 存储 | 超配额 Agent / 用户 | 0，且全部有告警 |
| 存储 | 备份恢复演练 RTO / RPO | 达到既定目标 |
| 存储 | 大对象越界写入（KV/state） | 0 |
| 运营 | MTTR | < 30 分钟 |
| 运营 | 变更失败率 | < 5% |

## 7. 依赖与版本策略

### 7.1 原则

1. 生产只依赖官方 `io.agentscope:*` 或公司内部构建。
2. 不直接依赖个人 Maven 命名空间（如 `io.github.ck-ys.agentscope`）。
3. 所有 AgentScope 模块版本必须一致；禁止 harness 与 core 混版本。
4. 升级必须先过契约测试 + 评测集，再进生产。

### 7.2 需要新能力时

- 先查官方是否已发布包含该能力的版本；有则升级。
- 没有则以官方 main 的固定 commit 为基础，在公司组织下 fork，改 `groupId` 为公司坐标，构建全部模块并发布到内部 Nexus。
- 内部构建必须带：commit SHA、SBOM、签名、变更说明、回滚包。

### 7.3 CI 检查

```bash
mvn dependency:tree -Dincludes=io.agentscope,io.github.ck-ys.agentscope
```

出现两套 group 或版本不一致时构建失败。

## 8. 风险登记册

| ID | 风险 | 影响 | 缓解 |
| --- | --- | --- | --- |
| RK-01 | 依赖个人 fork | 供应链与升级不可控 | 官方版本或内部构建；CI 禁混用 |
| RK-02 | 权限/审批拖慢体验 | 用户绕过或抱怨 | 规则分层、超时策略、只读 Agent 用 EXPLORE |
| RK-03 | 沙箱成本/冷启动 | 体验与账单上升 | WarmPool、配额、异步任务、按需回收 |
| RK-04 | 工作流持久化复杂 | 恢复语义出错 | 先做状态/事件日志，再做 timer/signal |
| RK-05 | 范围蔓延 | 每项都做一半 | 季度 portfolio 评审；严格 P0/P1 |
| RK-06 | 多副本发布不一致 | 行为随机 | 发布事件广播 + 版本戳 |
| RK-07 | 数据迁移 | 会话/状态丢失 | 双写/回填/灰度；迁移前备份 |
| RK-08 | 安全回归 | 新能力绕过旧控制 | 安全用例进 CI；每次发布跑红队清单 |
| RK-09 | `fs_backend` 直接切换 | LOCAL 与 REMOTE 视图分裂，用户以为文件丢了 | 切换即迁移：dry-run、diff、双读、回滚；禁止裸改配置 |
| RK-10 | 存储无边界增长 | MySQL 膨胀、备份变慢、成本失控 | 保留策略 + 配额 + 大对象分层 + 增长告警 |
| RK-11 | 多副本本地路径 | 同一用户在不同副本看到不同文件 | `code/` single-writer 或共享存储；索引可重建；显式测试 |
| RK-12 | 删除误伤 | 误删 state/工作区/审计，无法恢复 | 软删除 + 宽限期 + 影响面预览 + 删除前快照 |

## 9. 最近两周的行动清单

1. 写 `ADR-0001-dependency-policy.md`，明确官方/fork/内部构建边界。
2. 提交 K8s 安全基线 PR：SA、PVC、非 root、只读根、limits、NetworkPolicy。
3. 把 shell 默认关闭，并加「显式开启」配置项与启动日志。
4. 把 `BYPASS` 改成可配置，默认 `DEFAULT`；先加 `DENY` 规则，不做审批 UI。
5. 设计审批 API 契约：`POST /api/approvals/{id}`、SSE 事件、超时策略。
6. 建基线看板：run 数、成功率、p95、token、错误分类。
7. 建 10 条 golden case 与一键运行脚本。
8. 把本文件的 ID 拆成 issue，按 Phase 0/1 排期。
9. 做一次存储只读盘点：导出每个 Agent 的 `fs_backend`、工作区目录、KV 命名空间、state 库表、行数/字节，形成第一版存储地图。

## 10. 前后端能力细化（v1.2）

### 10.1 迭代原则

- **每个后端能力必须有前端入口**；没有入口的能力视为未交付。
- **API-first**：接口契约先定，前后端并行；所有对外端点有契约测试。
- **权限以后端为准**：前端只展示后端返回的 effective capability，不自己拼权限。
- **每个写操作三件套**：权限校验 + 审计记录 + feature flag。
- **每个页面五态**：loading / empty / error / permission-denied / degraded。

### 10.2 工具组与工具治理（本次新增重点）

**现状**：平台只有 `enableMetaTool` 开关，没有工具目录、没有工具组、没有前端组合能力；Agent 的工具来源仍是「装配时写死的 toolkit + MCP + skill」。

**目标模型**：

```text
Tool（单个工具，来源：BUILTIN / CUSTOM / MCP / SKILL）
  └── ToolGroup（工具的命名集合，可动态组合）
        ├── AgentToolBinding（Agent 绑定哪些组/工具）
        ├── UserGrant（用户/角色/租户被授权哪些组/工具）
        └── SessionActivation（本次会话激活了哪些组）
```

有效工具 = **Agent 配置意图 ∩ 用户授权 ∩ 会话激活 ∩ 权限审批**。

**后端工作项**：

- [ ] `md_tool_catalog`：工具 key、来源、展示名、schema、风险级别、读写属性、启用状态。
- [ ] `md_tool_group` + `md_tool_group_item`：工具组 CRUD、排序、嵌套组、版本快照。
- [ ] `md_agent_tool_group`：Agent 与工具组绑定；与现有 `toolkit` 装配合并。
- [ ] `md_tool_grant`：subject（USER/ROLE/TENANT）× resource（TOOL/GROUP）× effect（ALLOW/DENY）。
- [ ] 有效工具解析器：配置 → grant → activation → permission，四层取交集。
- [ ] 工具 schema 生成：只暴露有效工具；未授权工具不可枚举、不可激活、不可执行。
- [ ] Meta Tool 增强：`list_tools` / `search_tools` / `activate_group` / `reset_equipped_tools`。
- [ ] 校验：重名、缺失工具、循环嵌套、MCP 已停用、skill 未授权。
- [ ] 发布/回滚复用 `md_resource_version`；组变更记录 before/after diff。

**前端工作项**：

- [ ] 工具目录页：按来源/风险/读写筛选，展示 schema、所属组、引用它的 Agent。
- [ ] 工具组编辑器：多选/拖拽组合、嵌套组、描述、图标、风险汇总、有效工具预览。
- [ ] Agent 工具绑定面板：选择组/工具，实时显示 effective set 和冲突原因。
- [ ] 授权矩阵页：用户/角色/租户 × 工具/组，支持继承与显式覆盖，展示差异。
- [ ] 会话工具抽屉：本次激活的组、可激活的组、meta tool 搜索入口。
- [ ] 发布流程：草稿 → 校验 → diff → 发布 → 回滚；发布前展示「哪些 Agent/用户会受影响」。
- [ ] 审计视图：谁改了组、谁绑定了 Agent、谁授权了用户、何时生效。

**验收**：

- [ ] 创建一个工具组，绑定到 Agent，发布后生效。
- [ ] 不同用户在同一 Agent 下看到不同的工具集合。
- [ ] 未授权工具不出现在 schema、不可被 meta tool 搜索到、不可被激活。
- [ ] 组变更可 diff、可回滚，审计可查。
- [ ] 契约测试覆盖 CRUD、授权、发布、回滚、负向权限。

**估算**：后端 2-3 人周，前端 2-3 人周；建议放在 Phase 1 后半段到 Phase 2 前半段。

### 10.3 权限与审批

**后端**：Permission Mode / Rules、ASK 状态机、审批 API、超时与升级、审计。

**前端**：

- Agent 权限 Tab：模式选择、规则编辑器、规则命中预览（输入一个工具调用，展示 ALLOW/DENY/ASK）。
- 审批中心：待审批列表、按 Agent/用户/工具筛选、批量审批、超时倒计时。
- 对话内审批卡片：展示原始参数、风险提示、允许一次/始终允许/拒绝。
- 审计时间线：审批人、时间、结论、后续执行结果。

**验收**：写工具触发审批；允许/拒绝都能恢复执行；超时有明确策略；审计可追溯。

### 10.4 技能治理

**后端**：Agent 侧只读、控制面写、Promotion Gate、Visibility Filter、漂移校验 API。

**前端**：

- 技能目录：版本、可见性、引用它的 Agent、最近发布时间。
- 草稿编辑器：SKILL.md 编辑、资源文件、预览。
- 审核队列：diff、审批、驳回原因、发布/回滚。
- 授权视图：按用户/角色/租户配置可见技能。
- 漂移报告：内容表与治理表的差集。

**验收**：Agent 不能直接写技能；所有技能变更走审核；漂移可查。

### 10.5 运行时体验

**后端**：压缩/记忆/驱逐配置、中断 API、结构化输出、WorkspaceIndex、OTEL/指标/配额。

**前端**：

- 上下文预算面板：trigger/keep、当前 token、压缩次数、溢出告警。
- 记忆面板：保留期、最近 consolidation、手动清理。
- 对话停止按钮：取消当前 run，展示取消原因。
- 结构化输出查看器：JSON 树 / 表格 / 复制。
- 链路详情：token、成本、工具耗时、错误分类、重试。
- 工作区搜索：基于 WorkspaceIndex 的文件列表与内容搜索。

**验收**：长会话有界；停止 5 秒内生效；结构化输出可读；链路可定位。

### 10.6 沙箱

**后端**：`LOCAL/REMOTE/SANDBOX` SPI、模板/WarmPool/PVC、快照、执行锁、产物交付。

**前端**：

- Agent 执行环境选择：本地 / 远端 / 沙箱；沙箱不可用时禁用并说明原因。
- 沙箱状态徽标：运行中 / 冷启动 / 快照恢复 / 失败。
- 模板与资源：镜像、CPU/内存、PVC 大小、WarmPool 数量。
- 快照列表：时间、大小、恢复、删除。
- 产物下载：`deliver_artifact` 的结果与下载链接。
- 隔离测试报告：爆炸半径用例结果。

**验收**：代码类 Agent 默认沙箱；状态可见；快照可恢复；失败不回落本地。

### 10.7 编排

**后端**：DAG/并行、审批/定时/信号/subrun/Team、持久化恢复、版本化。

**前端**：

- 画布编辑器：节点面板、连线、条件、并行分支、join。
- 审批节点配置：审批人、超时、升级、拒绝分支。
- 运行检查器：时间线、节点输入输出、重试/恢复/取消。
- 版本 diff：节点/边/配置差异。
- 发布/灰度：按租户/用户灰度，失败自动回滚。

**验收**：审批端到端；并行语义明确；重启可恢复；版本可 diff。

### 10.8 评测

**后端**：数据集、runner、指标、CI gate、A/B。

**前端**：

- 数据集管理：用例、期望输出、标签。
- 运行对比：通过率、延迟、token、成本、逐条 diff。
- 回归门禁：发布前展示「本次变更 vs 基线」。
- 从链路一键存为评测用例。

**验收**：每次 prompt/模型/技能变更都有评测结果；回归超阈值阻断发布。

### 10.9 运营与多租户

**后端**：租户/RBAC/SSO、配额、成本、SLO、审计、容灾。

**前端**：

- 租户管理：成员、角色、配额、账单。
- 配额编辑器：QPS、并发、token 预算、告警阈值。
- 成本看板：按租户/Agent/模型/工具分摊。
- SLO 看板：成功率、延迟、错误率、告警。
- 审计检索：操作人、资源、时间、结果。
- 容灾状态：备份、恢复演练记录、RTO/RPO。

### 10.10 用户体系：最小身份层

**结论**：需要「最小身份层」，不需要现在做完整用户中心。共享 `consul` 是 Phase 1 治理的硬阻塞。

**现状问题**：

- `X-Operator` 是可选请求头，缺省写成 `console`；没有认证，任何人可伪造。
- 所有控制台操作都以同一个主体写审计，无法回答「谁发布 / 谁审批 / 谁改工具组」。
- Capability Grant、审批、配额、成本分摊都依赖稳定的 per-person principal。
- 控制台 operator 与终端用户 `userId` 是两条身份线，不要混用。

**最小闭环**：

- 认证：接公司现有 IdP（OIDC / LDAP / AD / 飞书 / 钉钉）；没有则用 oauth2-proxy 或 Spring Security。
- 用户表：`id` / `username` / `display_name` / `email` / `status` / `source`。
- 角色：`ADMIN` / `AGENT_EDITOR` / `APPROVER` / `VIEWER`，先粗粒度。
- 审计：`operator_id` 来自登录态；`X-Operator` 仅允许内部服务调用并校验 token。
- 机器身份：`consul` 若为服务账号，保留给自动化，使用 client credentials + scope，禁止人工写/审批。

**明确不做**：自助注册、找回密码、MFA、组织架构树、SCIM、细粒度 ABAC、完整多租户账单。

**阶段**：Phase 0 末尾接认证与角色；Phase 1 接授权与审批；Phase 5 再做多租户/SSO 深化。

**验收**：

- [ ] 控制台写操作必须登录，operator 不可伪造。
- [ ] 至少四种角色，越权返回 403。
- [ ] 审计能回答「谁在何时改了什么」。
- [ ] 共享 `consul` 不能用于人工写/审批。

### 10.11 工作区与会话状态存储治理

**结论**：工作区存储和沙箱是两件事。沙箱回答「代码在哪执行」，工作区/状态回答「数据在哪、属于谁、留多久、怎么迁、怎么恢复」。Pod 是计算生命周期，不能当成数据生命周期。当前平台已经「能读、能写、能删」，但还没有做到「可解释、可治理、可迁移、可恢复」。

#### 10.11.1 先统一概念：三层主存储 + 两个旁路

不要把「工作区」「会话」「状态」当成同一个东西。它们各自有独立的真相源和生命周期。

| 层 | 回答的问题 | 真相源 | 生命周期 | 删除意味着什么 |
| --- | --- | --- | --- | --- |
| 定义层 | 这个 Agent 应该是什么样 | `md-agent-platform`：`md_agent*`、prompt、runtime、`md_agent_workspace` | 与 Agent 版本同寿 | 删定义；**不等于**删文件或会话 |
| 文件层 | Agent 能看到、能修改哪些文件 | `md_agent_workspace.agentscope_store`（REMOTE）+ 本地工作区（LOCAL） | 与 `(agent, userId)` 同寿 | 删文件；**不等于**删 state 或审计 |
| 记忆层 | LLM 下一轮还记得什么 | `md_agent_state.<table>`，按 Agent 分表 | 与 `(agent, userId, sessionId)` 同寿 | 删上下文；**不等于**删工作区或运行记录 |

两个容易被忽略的旁路：

| 旁路 | 内容 | 真相源 | 说明 |
| --- | --- | --- | --- |
| 技能内容 | skill 正文与资源 | `agentscope.agentscope_skills` / `agentscope_skill_resources` | 唯一写入口是控制面，工作区 `skills/` 已停用 |
| 运行证据 | run、event、trace、transcript | `md-agent-platform` 运行表 + `transcripts/` | 用于审计与重放，保留策略应与 state 分开 |

**一句话记忆**：定义层决定「应该有什么」，文件层决定「Agent 看到什么」，记忆层决定「模型记得什么」，运行证据决定「当时发生了什么」。四者不能用一个删除按钮处理。

#### 10.11.2 同名概念消歧

排查存储问题时，先确认说的是哪一个「workspace / session / state / delete」。

| 说法 | 可能指 | 判断方法 |
| --- | --- | --- |
| workspace | 数据库 `md_agent_workspace` | 里面是工作区文件 KV，表 `agentscope_store` |
| workspace | 表 `md-agent-platform.md_agent_workspace` | 只有 Agent 的工作区配置，通常 1 行 |
| workspace | 磁盘上的 `workspace-root` | LOCAL 文件、`code/`、`.index/` 在这里 |
| workspace | KV 命名空间 `agents/<id>/users/<uid>/...` | REMOTE 文件的逻辑归属 |
| session | 工作区里的 `agents/<id>/sessions/<sid>/` | 文件层的会话目录 |
| session | `md_agent_state` 里的一行/多行 | 记忆层的上下文 |
| session | `md-agent-run` / trace 里的会话聚合 | 运行证据 |
| state | LLM 消息序列 | `md_agent_state`，可整体丢弃 |
| state | Agent 运行状态/审批状态 | 运行表或工作流表，不能按会话随意删 |
| delete | 删 state | 只删上下文，不碰工作区与 run |
| delete | 删工作区文件 | 只删受管文件，不碰 state |
| delete | 删 Agent | 应生成清理计划，而不是只删一行定义 |

**状态的五种含义**（不要都用「状态存储」一个词）：

| 状态类型 | 内容 | 当前落点 | 丢失后果 | 是否可重建 |
| --- | --- | --- | --- | --- |
| 会话上下文 state | LLM 消息序列、压缩摘要 | `md_agent_state.<table>` | 模型「失忆」，但历史 run 还在 | 部分可从 transcript 重放，但不保证等价 |
| 运行状态 run | 状态机、当前步骤、token、错误 | `md-agent-platform` 运行/事件表 | 无法审计、无法恢复、无法续跑 | 不可重建 |
| 编排状态 workflow | 节点位置、变量、定时器、信号 | 工作流表 / 引擎 | 工作流无法恢复，可能重复执行 | 不可重建，只能补偿 |
| 审批状态 approval | 待办、结论、审批人、超时 | 审批表（待建） | 合规缺口，无法回答谁批准了什么 | 不可重建 |
| 执行环境状态 sandbox | Pod、PVC、快照、进程 | K8s / 对象存储（待建） | 运行中的代码丢失；工作区可按快照恢复 | 部分可重建 |

因此，「删会话」至少可能涉及：state、工作区 `sessions/`、`tasks/`、`transcripts/`、run 记录。产品上必须让用户明确选择删哪一层，而不是一个按钮全删或只删一半。

#### 10.11.3 四张物理存储面

| 存储面 | 配置项 | 物理位置 | 内容 | 写入者 |
| --- | --- | --- | --- | --- |
| 控制面元数据 | 主数据源 | `md-agent-platform` | Agent 定义、runtime、prompt、skill 元数据、run/trace | 页面 + 框架 |
| 工作区文件 KV | `agent-platform.workspace-kv-database` | `md_agent_workspace.agentscope_store` | 工作区文件内容 | `RemoteFilesystem` |
| 会话上下文 state | `agent-platform.state-store-database` | `md_agent_state`（按 Agent 分表） | LLM 消息序列 | `MysqlAgentStateStore` |
| 技能内容 | `agent-platform.control-plane-skill-database` | `agentscope` | 技能正文与资源 | `MysqlSkillRepository` |

关键事实：

- `fs_backend=REMOTE` **只影响工作区文件**，与 state 无关；REMOTE Agent 的 state 仍然在 `md_agent_state`。
- 数据库 `md_agent_workspace` 与表 `md-agent-platform.md_agent_workspace` 同名不同物，前者是 KV 库，后者是工作区配置表。
- `agentscope_sessions` / `agentscope_snapshots` 是框架建的表，本项目当前未使用，不能当作会话真相源。
- `code/` 由 JGit 直接操作，**始终在本地**；`.index/workspace.db` 也是本地派生数据，多副本各自一份。

#### 10.11.4 路径如何落到物理位置

REMOTE 模式下，逻辑路径不是直接拼到磁盘，而是由装配期的路由表映射到 KV 命名空间：

| 逻辑路径 | 路由段 | KV 命名空间 | 说明 |
| --- | --- | --- | --- |
| `AGENTS.md` / `MEMORY.md` / `tools.json` | `root` | `agents/<id>/users/<uid>/root` | 根级受管文件 |
| `memory/` | `memory` | `agents/<id>/users/<uid>/memory` | 长期记忆，框架写 |
| `subagents/` | `subagents` | `agents/<id>/users/<uid>/subagents` | 子 Agent 配置 |
| `knowledge/` | `knowledge` | `agents/<id>/users/<uid>/knowledge` | 知识与资料 |
| `plans/` | `plans` | `agents/<id>/users/<uid>/plans` | 计划文件 |
| `agents/<id>/sessions/` | `sessions` | `agents/<id>/users/<uid>/sessions` | 会话文件 |
| `agents/<id>/sessions/<sid>/tasks/` | `tasks` | `agents/<id>/users/<uid>/tasks` | 任务文件 |
| `<tenant>/<agent>/<sid>/events/` | `transcripts` | `<uid>/transcripts` | 事件重放；tenant 可能回落成 `default` |
| `.agentscope/bus/` | `bus` | `bus` | 消息总线；**当前只有 1 段，没有 uid** |
| `code/` | 无 | 本地磁盘 | JGit 绕过 filesystem 抽象，始终本地 |
| `.index/workspace.db` | 无 | 本地磁盘 | 索引缓存，可重建 |
| `skills/` | `skills` | 已关闭 | 技能唯一入口是控制面 |

理解要点：

- `OverlayFilesystem(upper=KV, lower=只读磁盘模板)`：读会回落到 lower，写只写 upper。因此「文件存在但 KV 里没有」是正常现象，它可能来自模板。
- `RemoteFilesystemSpec` 产出的是 `CompositeFilesystem`，框架会判定「没有沙箱」，从而**不注册 shell 工具**。所以「把工作区搬到 KV」不是免费的，它和代码执行能力是耦合的。
- 根目录列不出来不一定是文件不存在：页面用的是白名单探测，而不是 `ls("/")`，因为 REMOTE 的根在本地 defaultBackend 上。
- `bus` 没有用户维度，是当前最明确的多租户风险点；`transcripts` 在子 Agent 上下文缺 `userId` 时会落到 `default/` 或 `console/`，导致归属不清。

#### 10.11.5 现状问题：不是「没存」，而是「说不清、管不住、迁不动」

| 严重度 | 问题 | 现象 | 影响 |
| --- | --- | --- | --- |
| 高 | 没有统一盘点与地图 | 文件在哪、state 在哪、谁在写，只能翻代码和文档 | 排查靠人，交接成本高 |
| 高 | 删除语义分裂 | 删 state 不删工作区；删文件不删上下文；删 Agent 不级联 | 用户以为删干净了，实际留孤儿 |
| 高 | `fs_backend` 切换无迁移 | LOCAL→REMOTE 像「文件全没了」；REMOTE→LOCAL 看到旧文件 | 配置开关造成视图分裂 |
| 高 | 无保留策略与 GC | `memory/`、`sessions/`、`tasks/`、`transcripts/`、`bus/`、state 无限增长 | 库膨胀、备份变慢、成本失控 |
| 高 | 无配额与容量视图 | 不知道哪个 Agent/用户占了多少 | 无法做预算、限流、告警 |
| 高 | 多副本本地路径 | `code/`、`.index/` 每副本一份；`bus` 无 uid | 同一用户在不同副本行为不一致 |
| 高 | `bus` / `transcripts` 归属不闭环 | 子 Agent events 落到 `console/` 或 `default/` | 跨用户串读、审计缺失 |
| 高 | 备份跨库不一致 | KV、state、控制面、技能分库，无统一快照点 | 恢复后文件与 state 对不上 |
| 中 | state 表与 Agent 生命周期脱节 | Agent 改名/删除后表名冻结，旧表残留 | 孤儿表、改名后「记忆消失」 |
| 中 | 大对象边界不清 | state 单行可达 1.65 MB；KV 大文件受 packet 限制 | 写入失败、慢查询、备份膨胀 |
| 中 | EVENT_LOG / LEGACY 未决策 | HARNESS 强制 LEGACY，state 持续增长 | 无法利用事件日志卸载上下文 |
| 中 | 页面覆盖不全 | 只暴露 6 个目录 + 3 个根文件；`transcripts/`、`bus/`、state 映射不可见 | 用户只能看到「一半的工作区」 |
| 中 | 安全校验缺回归 | 命名空间分隔符、路径穿越、表名注入有局部防护 | 改动后容易回归 |
| 中 | 存储操作无审计 | 谁删了文件、谁清了 state、谁改了保留策略，查不到 | 事故无法追责 |

#### 10.11.6 目标态：一个模型、六条不变量

统一用 `StorageDescriptor` 表达所有存储对象：

```text
storageId, layer, agentId, userId, sessionId, backend,
logicalPath, routeSegment, namespace, physicalLocator,
sizeBytes, rowCount, version, checksum,
writer, createdAt, updatedAt, lastAccessAt,
retentionPolicy, quota, orphan, health
```

六条不变量：

1. **可解释**：每个文件/状态行都能回答「在哪、谁的、谁写的、多大、什么时候写、留多久」。
2. **逻辑路径稳定**：页面与 API 只依赖逻辑路径；物理位置可变，但不能泄漏给调用方。
3. **删除显式**：所有删除都有影响面预览、软删除/宽限期、审计；禁止静默级联。
4. **迁移可逆**：LOCAL↔REMOTE、DB→DB、Agent 改名都必须 dry-run + diff + 校验 + 回滚点；禁止「改个开关就切」。
5. **隔离到底**：KV 命名空间、state 表、bus、transcripts 都必须能归属到租户/用户；全局段视为缺陷。
6. **冷热分层**：KV/state 只放热数据；大文件、大工具结果、历史 transcript 转对象存储或归档库。

#### 10.11.7 后端工作项

| ID | 工作项 | 关键设计 | 阶段 |
| --- | --- | --- | --- |
| S-01 | 统一存储模型与盘点 API | `StorageDescriptor`；`GET /api/storage/overview`、`/agents/{id}`、`/namespaces`、`/sessions/{id}`；先只读 | P0 |
| S-02 | 存储地图 | 静态路由注册表 + 运行时自检；输出「逻辑路径 → 路由段 → 命名空间 → 物理库表」；发现不一致告警 | P0 |
| S-03 | 工作区浏览器 v2 | 在现有 `/api/workspace` 上补 backend/version/writer/size/checksum；预览、下载、diff、版本历史；保留 `WorkspacePathGuard` | P1 |
| S-04 | 会话状态管理 v2 | agent → state table 映射；行数/字节/消息数/最近写入；导出脱敏；删除影响面；关联 workspace session 与 run | P1 |
| S-05 | 保留策略与 GC | 按层/Agent/命名空间配 TTL、宽限期、批量大小；dry-run 返回对象清单与释放空间；执行有审计与回滚点 | P1 |
| S-06 | 孤儿检测与清理 | 覆盖孤儿 KV 命名空间、孤儿 state 表、配置/物理不一致、本地残留、框架空表、失效索引；先报告后清理 | P1 |
| S-07 | 配额与容量 | 按 Agent/用户/租户限制 bytes/rows/files；软硬阈值；预留与超限错误码（如 429/507）；告警 | P1 |
| S-08 | 存储迁移 | LOCAL↔REMOTE、DB→DB、Agent 改名；preflight、dry-run diff、checksum、双读、切换窗口、回滚 | P2 |
| S-09 | 一致性备份与恢复 | 四个库同一快照点；定义恢复顺序与校验；定期演练；记录 RPO/RTO | P2 |
| S-10 | 存储指标与健康 | 命名空间行数/字节/增长/写延迟/错误；MySQL 表大小；索引陈旧、孤儿数；Prometheus 指标 | P0/P2 |
| S-11 | 会话历史模式 | 用真实会话评估 EVENT_LOG 与 LEGACY；给出 state 增长上限、压缩/迁移方案；形成 ADR | P2 |
| S-12 | 多副本与本地路径 | `code/` 明确 single-writer 或共享存储；`.index/` 可重建；`bus` 加租户/用户段；transcripts 补 `userId` | P2 |
| S-13 | WorkspaceIndex | REMOTE 启用索引；提供重建、校验、失效降级；索引不作为真相源 | P2 |
| S-14 | 存储安全与审计 | 命名空间/路径/表名白名单回归；静态加密；PII 脱敏；读取/写入/删除/迁移/清理全部审计 | P1 |
| S-15 | 沙箱存储统一 | PVC/快照/产物复用 `StorageDescriptor`；明确沙箱销毁后的保留、恢复、清理策略 | P3 |

后端实现顺序建议：先做只读盘点（S-01/S-02/S-10），再做删除与生命周期（S-04/S-05/S-06），最后做迁移与恢复（S-08/S-09）。不要在盘点之前做自动 GC，否则无法判断删掉的是什么。

#### 10.11.8 前端工作项

| 页面 | 内容 | 关键交互 | 阶段 |
| --- | --- | --- | --- |
| 存储总览 | Agent 数、命名空间数、总行数/字节、增长趋势、孤儿数、配额告警 | 按 Agent/用户/后端筛选；点卡片下钻 | P0 |
| 存储地图 | Agent → 用户 → 命名空间 → 逻辑路径树；展示 backend、物理库表（脱敏）、writer、retention | 搜索路径；复制逻辑路径；查看路由自检结果 | P0 |
| 工作区浏览器 v2 | 文件列表增加 size/version/writer/updatedAt/backend；详情页展示 checksum 与来源（KV/模板/本地） | 预览、下载、diff、版本历史、删除影响面 | P1 |
| 会话状态详情 | state 表、消息数、tokens、字节、最近写入、保留策略；关联 workspace session 与 run | 导出脱敏 JSON、删除 state、跳转工作区/链路 | P1 |
| 保留策略 | 按层/Agent/命名空间的策略列表、TTL、宽限期、dry-run 结果 | 新建/编辑/停用；预览将删除对象；查看执行历史 | P1 |
| 孤儿清理 | 按类型分组：KV 命名空间、state 表、本地残留、空表、索引 | 扫描、导出报告、选择清理、二次确认、查看审计 | P1 |
| 配额管理 | Agent/用户/租户配额、当前用量、软硬阈值、告警历史 | 编辑配额；查看超限趋势；申请临时提升 | P1 |
| 迁移向导 | 源/目标后端、preflight、dry-run diff、checksum、预计时长 | 选择窗口、执行、进度、失败重试、回滚 | P2 |
| 备份恢复 | 快照列表、覆盖范围、一致性校验、恢复演练记录、RPO/RTO | 创建快照、发起恢复、比对恢复结果 | P2 |
| 文件版本历史 | 单文件版本列表、diff、作者/时间、来源 | 查看、对比、恢复旧版本 | P1/P2 |
| 存储健康 | 增长、写延迟、错误率、孤儿、索引陈旧、表膨胀 | 告警下钻；关联到 Agent/命名空间 | P2 |

前端约束：

- 任何文件/状态详情都必须显示「物理在哪」和「谁在写」，否则用户无法判断该在哪一页操作。
- 删除类操作必须展示精确影响面：多少行 state、多少文件、多少 bytes、是否影响其他用户/会话。
- 迁移/清理必须先展示 dry-run 结果，未看到 diff 不允许执行。
- 物理定位符只读且脱敏，不展示数据库账号、连接串或宿主机绝对路径。

#### 10.11.9 验收标准

**P0：先看得见**

- [ ] 任一 Agent 能在 3 次点击内看到 `fs_backend`、工作区物理位置、KV 命名空间、state 库/表、最近写入时间。
- [ ] 任一文件详情能看到 backend、version、writer、size、updatedAt、来源（KV/模板/本地）。
- [ ] 存储总览能按 Agent/用户统计 rows、bytes、最近写入与增长趋势。
- [ ] 存储地图能展示逻辑路径 → 路由段 → 命名空间 → 物理库表的完整链路。
- [ ] 所有存储读写/删除/迁移操作产生审计事件，至少包含 operator、对象、动作、结果。

**P1：先管得住**

- [ ] 删除会话前展示 state 行数、工作区 session/tasks/transcripts 影响面，并允许选择删除范围。
- [ ] 删除 Agent 生成清理计划；执行后孤儿扫描为 0，或全部进入待清理清单。
- [ ] 保留策略 dry-run 能列出将删除的对象、行数、字节与释放空间。
- [ ] 孤儿扫描覆盖至少 6 类：KV 命名空间、state 表、配置/物理不一致、本地残留、框架空表、失效索引。
- [ ] 配额超限有明确错误码与告警，不出现静默失败。
- [ ] 任意存储操作都能回答「谁在什么时候对什么做了什么」。

**P2：先迁得动、恢复得了**

- [ ] LOCAL↔REMOTE 迁移 dry-run 的 diff 为 0 才允许切换；切换后可按 run 回滚。
- [ ] 四个库的一致性备份可恢复，恢复后文件、state、run 能互相对上。
- [ ] 多副本下同一 `(agent, userId)` 看到相同文件列表；`code/` 行为有文档与测试。
- [ ] `bus` 命名空间包含租户/用户维度，无跨用户消息串读。
- [ ] `transcripts` 能归属到 tenant/agent/user/session，不再落到无主 `default/` 或 `console/`。
- [ ] EVENT_LOG / LEGACY 有 ADR 与数据支撑；state 增长有上限。
- [ ] 超过阈值的大文件/大结果自动转对象存储或归档，KV/state 不发生 packet overflow。

**P3：与沙箱统一**

- [ ] 沙箱工作区、PVC、快照、产物使用同一 `StorageDescriptor`，不产生第二套真相源。
- [ ] 沙箱销毁/重建后，工作区可按策略恢复；产物可下载、可追溯、可清理。

#### 10.11.10 需要先定的 ADR

- `ADR-0002`：存储真相源与逻辑路径模型。定义层、文件层、记忆层、证据层各自负责什么。
- `ADR-0003`：`fs_backend` 切换即迁移。禁止裸改配置；必须走迁移服务。
- `ADR-0004`：`code/` 的多副本策略。single-writer、共享 PVC，还是对象存储。
- `ADR-0005`：会话历史 EVENT_LOG vs LEGACY。明确取舍、迁移与保留策略。
- `ADR-0006`：大对象分层与保留。阈值、对象存储选型、归档与恢复。
- `ADR-0007`：删除语义。软删除、宽限期、级联范围、审计与恢复。
- `ADR-0008`：`bus` / `transcripts` 的归属模型。必须包含租户/用户/会话维度。

## 11. 全栈迭代排期

| 阶段 | 后端重点 | 前端重点 | 联调验收 |
| --- | --- | --- | --- |
| P0 | K8s 安全基线、shell 默认关、依赖检查、基线指标、存储只读盘点 | 基线看板、feature flag、统一错误态、存储总览/地图 | 安全基线通过；页面能看基线与存储位置 |
| P1 | 权限/审批、Capability Grant、技能只读、审计、工具组、存储浏览器/保留/孤儿/配额 | 权限 Tab、审批中心、工具目录/组编辑器、授权矩阵、存储治理页 | 写操作可审批；工具组可发布；存储可解释可清理 |
| P2 | 压缩/记忆/中断/结构化输出/WorkspaceIndex/OTEL/配额、存储迁移/备份/多副本 | 上下文面板、停止按钮、输出查看器、链路与成本看板、迁移/备份向导 | 长会话有界；可停止；可迁移；可恢复 |
| P3 | 沙箱/快照/执行锁/产物交付、沙箱存储统一 | 执行环境选择、沙箱状态、模板/资源、快照/产物 | 代码类 Agent 隔离；沙箱数据可恢复 |
| P4 | 工作流 v2、审批/定时/信号/subrun、评测、灰度 | 画布、审批节点、运行检查器、评测对比、版本 diff | 审批端到端；重启可恢复 |
| P5 | 多租户/RBAC、配额、SLO、容灾、供应链 | 租户/配额/成本/SLO/审计/容灾页面 | 运营闭环；演练通过 |

## 12. 小能力清单（容易被忽略但值得做）

| 能力 | 后端 | 前端 | 阶段 | 说明 |
| --- | --- | --- | --- | --- |
| 工具组 | M | M | P1 | 本次新增重点；前后端都要有 |
| 工具目录/搜索 | M | M | P1 | 让用户知道有哪些工具、风险如何 |
| Meta Tool 激活 | S | S | P1 | 会话内动态开关工具组 |
| 技能漂移报告 | S | M | P1 | 内容表与治理表差集 |
| 审批中心 | M | M | P1 | 待办、批量、超时 |
| 中断按钮 | S | S | P2 | 长任务必须有 |
| 结构化输出查看器 | S | M | P2 | JSON 树/表格 |
| 会话时间线/回放 | M | M | P2 | 复盘与客服 |
| 工作区文件 diff | M | M | P2 | 变更可读 |
| 存储总览 | S | M | P0 | 行数/字节/增长/孤儿/配额一站式查看 |
| 存储地图 | S | M | P0 | 逻辑路径 → 命名空间 → 物理库表 |
| 文件版本历史 | M | M | P1/P2 | 版本、作者、diff、恢复 |
| 状态表映射 | S | S | P1 | Agent → state table → session |
| 孤儿清理 | M | M | P1 | 扫描、报告、选择性清理 |
| 保留策略编辑器 | S | M | P1 | TTL、宽限期、dry-run |
| 配额编辑器 | S | M | P1 | bytes/rows/files 软硬阈值 |
| 迁移向导 | M | M | P2 | dry-run、diff、切换、回滚 |
| 备份恢复面板 | M | M | P2 | 快照、校验、演练记录 |
| 存储健康徽标 | S | S | P2 | 增长/延迟/孤儿/索引陈旧 |
| 单 run 成本徽标 | S | S | P2 | token/金额 |
| 沙箱状态徽标 | S | S | P3 | 运行/冷启动/失败 |
| 产物下载 | S | M | P3 | `deliver_artifact` |
| 版本 diff | M | M | P4 | prompt/agent/工作流 |
| 从链路存评测用例 | S | M | P4 | 把坏 case 变成回归 |
| Feature Flag 控制台 | S | S | P0 | 灰度与回滚 |
| 用户与角色 | M | M | P0/P1 | 最小身份层，不做完整用户中心 |

## 13. 前端信息架构

```text
总览
Agent 管理
  ├── 基础信息 / 模型
  ├── 工作区
  │   ├── 文件浏览器（backend / version / writer / size）
  │   └── 版本历史 / diff
  ├── 技能
  ├── 工具与工具组
  ├── 子 Agent
  ├── 权限
  └── 版本 / 发布
会话与运行
  ├── 会话列表
  ├── 链路详情
  └── 会话状态与存储
审批中心
工作流
  ├── 画布
  ├── 运行记录
  └── 版本
评测
  ├── 数据集
  ├── 运行对比
  └── 门禁
观测
  ├── 指标 / SLO
  ├── 存储健康
  ├── 成本
  └── 审计
运营
  ├── 租户 / 成员
  ├── 配额
  └── 容灾
存储治理
  ├── 存储总览
  ├── 存储地图
  ├── 保留策略
  ├── 孤儿清理
  ├── 配额
  ├── 迁移向导
  └── 备份恢复
系统设置
  ├── 用户与角色
  └── 审计
```

页面设计约束：

- 列表页统一筛选/分页/空态；详情页统一「概览 + 配置 + 运行 + 审计」四段。
- 所有危险操作二次确认，并展示影响范围（哪些 Agent/用户/会话）。
- 所有发布类操作提供 diff 和回滚入口。
- 所有权限不足的页面展示「缺哪个权限」，而不是空白。
- 所有存储对象展示「逻辑路径 + backend + 物理位置（脱敏）+ 写入者 + 保留策略」。
- 迁移、清理、批量删除先展示 dry-run 结果；未确认 diff 不得执行。
- 物理定位符只读，不展示连接串、账号、宿主机绝对路径等敏感信息。

## 14. 前后端契约规范

- **路径**：`/api/{resources}` 复数；子资源 `/api/agents/{id}/tool-bindings`。
- **错误包**：`{ code, message, details, traceId }`；权限错误固定 `FORBIDDEN`，冲突固定 `CONFLICT`。
- **分页**：`page` / `size` / `total`；大列表默认 20。
- **并发**：更新带 `version`，冲突返回 409。
- **幂等**：审批、发布、回滚支持 `Idempotency-Key`。
- **SSE**：`{ type, runId, seq, payload }`；审批、token、工具调用、错误统一事件类型。
- **Feature Flag**：`platform.feature.{capability}`；前端据此隐藏入口，后端据此拒绝调用。
- **契约测试**：method/path/载荷/响应/权限矩阵；负向用例必须覆盖「未授权不可见/不可执行」。
- **存储接口**：统一前缀 `/api/storage`；`/overview`、`/map`、`/agents/{id}`、`/sessions/{id}`、`/orphans`、`/migrations`、`/backups`。
- **存储计划类接口**：迁移、清理、GC 先返回 `planId` + dry-run 结果；执行接口必须携带 `planId` 与 `Idempotency-Key`。
- **存储权限**：查看、导出、删除、迁移、配额、恢复分权；删除/迁移/恢复默认仅 `ADMIN`，导出需脱敏。
- **物理定位符**：仅返回脱敏后的逻辑位置（如 `mysql://workspace-kv/agentscope_store`），不返回账号、连接串、宿主机路径。

## 15. 前后端 Definition of Done

**后端**：

- [ ] API + 参数校验 + 权限校验 + 审计 + 幂等/并发处理。
- [ ] 单测 + 契约测试 + 迁移脚本 + 回滚脚本。
- [ ] 指标与日志；错误码可定位。

**前端**：

- [ ] 页面/组件 + loading/empty/error/permission-denied/degraded 五态。
- [ ] 契约测试 + 关键路径 e2e。
- [ ] 危险操作确认、影响范围提示、回滚入口。

**文档与发布**：

- [ ] API 文档、用户指南、运维 runbook。
- [ ] Feature flag + 灰度 + 回滚方案。
- [ ] 评测用例覆盖新增能力。

## 16. 维护方式

- 每季度评审一次 portfolio：新增能力必须说明业务价值、风险、验收指标。
- 每个能力必须有：ID、负责人、验收标准、灰度/回滚方案、文档。
- Definition of Done：代码 + 单测/契约测试 + 文档 + 指标 + runbook + feature flag。
- 与 `docs/agent-production-readiness.md` 的关系：后者保留为具体 Agent 的上线检查表；本文件是平台级路线图，二者互相引用，不重复维护。
