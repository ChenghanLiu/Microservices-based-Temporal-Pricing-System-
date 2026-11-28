# 简历与项目实现核对

核对日期：2026-11-28。原始代码基线：`8083926`（`base-price-manager: bootstrap module with FSM, audit, and migrations`）。本次补全是在该基线上修改现有项目。用户已确认目前没有 EC2，暂不部署云端；本次交付范围是本地实现、验证和部署配置。

核对依据是用户提供的 `Chenghan_Liu_PointClickCare_Software_Developer.pdf` 中 Microservices-based Temporal Pricing System 的四条描述。此文档区分“源码中存在”“补全了实现”“运行验证通过”和“有历史经历证据”，不把它们混为一谈。

## 逐项核对

| 简历描述 | 原始代码实际情况 | 本次实现及可检查位置 |
| --- | --- | --- |
| Spring Boot 定价与促销服务，Kafka、Redis、MySQL；Spring MVC 价格查询与历史 REST API | 服务、查询与历史接口确实存在。读取侧使用 MySQL，促销与基础价写入侧使用 PostgreSQL，简历省略了 PostgreSQL。snapshot writer 的 `useCase.handle(event)` 被注释，仍然确认 Kafka 消息，无法证明写入链路闭环。Redis 对价格单值和批量 Map 共用单值序列化器，时间线使用默认 Java 序列化，存在实际缓存命中失败风险。 | `services/base_price_manager/.../PriceOutboxRepository.java` 与 `PriceOutboxPublisher.java`；`services/snapshot_writer/.../SnapshotIntervalConsumer.java`、`SnapshotIntervalUpsertUseCase.java` 与 MySQL migration；`services/price_reader/.../PriceReaderRestController.java`、`RedisCacheConfig.java`、`PriceCacheKeys.java`。基础价审批生成 outbox，Kafka 消费提交 MySQL 后失效 reader 缓存，再确认消息。增加全键 `/api/prices/current`；现有历史接口保留。 |
| Repository 接口隔离数据访问；事务性定价流程与 JWT 访问控制 | Repository 接口与部分事务注解存在。reader 有 JWT 登录和过滤器，但没有价格写接口的角色权限区分，还会记录原始令牌。其他写入接口不能仅凭 reader 的 JWT 实现推断已受保护。基础价原先主要是 FSM、审计与迁移脚手架。 | 基础价新增创建、查询、审批、拒绝、取消 API，版本冲突返回 409；审批与审计、outbox 同事务。reader 修改请求先合并旧值再做完整领域校验，写入后清除缓存。三个 HTTP 服务使用共享 HS256 JWT，reader 写操作要求 ADMIN；身份取自已验证令牌。见各服务 `security/`、基础价 `application/BasePriceRequestService.java`、reader `domain/service/AdminRestfulService.java`。 |
| JUnit 5、Mockito、Testcontainers 单元与集成测试；修复递归 JSON 序列化引起的容器 OOM | 促销与展开器确实已有较多 JUnit/Mockito 测试，并非完全没有测试。reader 只有加载 Spring 上下文的空测试；基础价与快照写入缺少足够的业务回归覆盖。仓库中没有能独立证明某次容器 OOM 事故、故障定位或修复效果的运行记录。 | 增加真实 MySQL、Redis、PostgreSQL Testcontainers 集成场景，以及 MVC JWT/权限、乐观锁、消息重复处理、历史区间与缓存回归。reader 的价格 JSON 使用有类型且有限的序列化器，并检查 JSON 往返与体积；这只能证明当前序列化行为，不能补造过去的事故经历。测试入口见下文。 |
| GitHub Actions + Docker 自动化 CI/CD，并部署到 AWS EC2 | 基线中没有 `.github/workflows`，也没有覆盖整套 Spring Boot 服务的应用容器构建与部署流程。原有 Docker 文件主要服务于数据库/HA 实验。仅凭这些文件不能支持“已自动部署到 EC2”。 | 本次仓库补全工作还包括根目录构建、Compose、CI 与可审阅的 EC2 部署准备。是否运行成功必须以实际构建/工作流日志为准；是否部署到 AWS 必须以真实目标实例的部署与健康检查证据为准。没有 AWS 部署证据时不能把“有部署配置”写成“已部署”。 |

上表中的 `...` 表示对应服务 `src/main/java/com/foodapp/<service>/` 下的包路径。根目录说明文档提供具体运行命令。

## 已实现的基础价链路

1. 管理员登录 reader，获取有期限的 JWT。
2. 调用基础价服务创建申请，再以当前版本号审批。
3. PostgreSQL 事务提交审批状态、审计记录与待发送 outbox。
4. outbox 发布到 Kafka；快照 writer 接收后以 MySQL 事务更新价格区间，处理重复/旧版本消息。
5. writer 失效 `reader::*` 缓存后确认消息；reader 从 MySQL 查询并以 Redis 缓存结果。
6. 后续有效时间的新价格保留旧历史，区间采用 `[startAtUtc, endAtUtc)`。

`scripts/smoke.py` 从 HTTP 验证上述链路，使用每次生成的独立 SKU，不覆盖已有业务数据。它检查未登录拒绝、JWT 登录、首次审批投影、重复缓存读取、第二次审批后的缓存更新、历史保留、区间边界及过期版本请求返回 409。脚本创建的测试申请与审计记录会保留，方便排查。

## 测试与运行证据

本次本地 Java 21 / Docker 验证已确认 reader 的 **13 项测试全部通过、0 跳过**，其中包括真实 MySQL + Redis 的 3 项 Testcontainers 集成测试。证据为 `verify.log` 与 reader 的 `target/surefire-reports/`（运行产物，不提交到版本库）。首次测试发现 Java `null` 与 Jackson `NullNode`、数据库读取的空对象之间不一致，现已修正并保留严格往返断言。

本次全项目实际运行的 **81 项测试全部通过，0 失败、0 错误、0 跳过**，并通过基础价和促销两条真实 Compose 端到端检查。命令、模块计数和证据见 [本次验证记录](verification.md)。Testcontainers 测试需要可用 Docker；其他环境出现 `skipped` 不算集成验证通过。

| 范围 | 测试入口 | 验证内容 |
| --- | --- | --- |
| 价格领域与 JSON | `services/price_reader/src/test/java/com/foodapp/price_reader/PriceIntervalTest.java` | 半开区间、免费价格、非法金额/税率/区间、有限 JSON 往返 |
| 价格更新与缓存键 | `AdminRestfulServiceTest`、`PriceCacheKeysTest` | 部分更新保留遗漏字段，合并后校验；segment/channel/纳秒不混用缓存 |
| JWT 与 HTTP | `JwtUtilTest`、`PriceReaderSecurityTest` | 签名、过期、必要 claims、401/403、输入错误 400 |
| Reader MySQL + Redis | `PriceReaderIntegrationTest` | 数据库区间查询、不同客户分组、缓存真实往返、更新失效、批量失败回滚 |
| 基础价 | `BasePriceStateMachineTest`、`BasePriceSecurityTest`、`BasePriceWorkflowIntegrationTest`、`PriceOutboxPublisherTest` | 状态机、身份、数据库事务和 outbox 行为 |
| 快照 writer | `SnapshotIntervalConsumerTest`、`SnapshotIntervalUpsertUseCaseTest`、`SnapshotProjectionIntegrationTest` | 消费异常不提前确认、幂等投影、历史与数据库写入 |
| 促销与展开器 | `PromotionSecurityTest`、`PromotionWorkflowIntegrationTest`、`PromotionContractTest`、`ExpanderWorkflowIntegrationTest` 及既有测试 | 权限、促销状态/事件、跨服务规则契约、时间片与数据库行为 |
| 整体运行 | `scripts/smoke.py`、`scripts/smoke-promotions.py` | 基础价完整链路、促销发布后生成时间片和回滚删除 |

## 仍需如实说明的范围

- **促销最终价格合成尚未完成。** 促销服务与展开器负责活动生命周期和时间片；基础价审批链路可独立验证。不能把它们描述为已完成任意优惠叠加、冲突解决并自动重算所有最终价的完整引擎。
- **JWT 权限是端点/角色级别。** 当前没有基于租户 claim 的完整租户隔离策略。`/current` 与 `/timeline` 支持全维度价格键；兼容的 SKU 历史与管理员删除接口按 SKU 跨维度操作。
- **Redis 为最终一致性缓存。** 写入提交后主动失效，默认 TTL 为 5 分钟。并发中已开始的旧读取可能在失效之后重新填入旧值；当前没有全局缓存代次或线性一致性保证，不能声称任何并发下读到的都是即时最新值。
- **gRPC 是内部接口。** reader 默认只绑定 loopback；不能把 HTTP 的 JWT 控制推广为 gRPC 同样已认证。若未来向外暴露 gRPC，必须先实现相应认证与网络边界。
- **没有历史 OOM 证据。** 当前测试与序列化改动不能证明简历中那次具体事故真实发生。只有本人有可说明的真实经历或旧日志/提交证据，才应保留该经历性描述。
- **没有 AWS 部署证据。** 没有真实 EC2 部署、目标环境健康检查或 workflow 运行记录前，应写“配置/准备了 EC2 部署流程”，而不是“已部署到 EC2”。本地通过不能替代云端部署验证。
- **本地验证与远端 CI 分开记录。** 当前验证记录来自本机 Docker，GitHub Actions 状态以仓库 Actions 页面为准。

## 可采用的简历措辞

在相应测试确实通过后，下面的表述与代码更容易对应；AWS 和历史事故经历仍需要单独证据：

- Built Spring Boot pricing and promotion services using Kafka, Redis, MySQL, and PostgreSQL, with REST APIs for scoped price lookups and history.
- Implemented transactional base-price approvals with audit records and an outbox, idempotent snapshot updates, repository interfaces, and JWT role-based HTTP access control.
- Added JUnit 5, Mockito, and Testcontainers tests for authentication, pricing history, transactional behavior, and Redis JSON serialization.
- Configured Docker-based builds and CI workflows, with deployment configuration prepared for AWS EC2.
