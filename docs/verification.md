# 本次验证记录

日期：2026-11-28。源代码基线：`8083926`。环境：Windows / Docker Desktop 29.9.3、Maven 3.9.9 + Temurin JDK 21 容器。测试使用真实 Docker 环境。

## 测试结果

| 模块 | 测试数 | 失败 | 错误 | 跳过 |
| --- | ---: | ---: | ---: | ---: |
| catalog_service | 1 | 0 | 0 | 0 |
| price_reader | 13 | 0 | 0 | 0 |
| tag_service | 1 | 0 | 0 | 0 |
| home_bff_service | 1 | 0 | 0 | 0 |
| promotion_expander | 24 | 0 | 0 | 0 |
| snapshot_writer | 10 | 0 | 0 | 0 |
| promotion_service | 21 | 0 | 0 | 0 |
| base_price_manager | 10 | 0 | 0 | 0 |
| **合计** | **81** | **0** | **0** | **0** |

数据来自各模块 `target/surefire-reports/TEST-*.xml`，由 `python scripts/check-test-results.py` 汇总并强制检查零跳过。共享 contracts 模块成功生成 protobuf/gRPC 代码并构建，无独立测试。

首次全项目 `mvn -B -ntp -fae verify` 找到了促销模块私有 setter 的编译错误，修复后该模块单独 `verify` 成功。Reader 的测试资源关闭顺序也修复并单独复测，最终没有测试 JVM 强制退出错误。其余模块在全项目验证中通过。最后 `mvn -B -ntp -DskipTests package` 对全部 10 个 reactor 项目统一打包，全部 SUCCESS；该打包步骤复用上述测试证据，不把跳过测试的打包当作测试运行。

本地完整日志保存在仓库根目录（忽略提交）：`verify.log`、`verify-reader.log`、`verify-promotion.log`、`final-build.log`。

## 整体运行

- 五个应用服务均通过 `Dockerfile.runtime` 打包，Compose 的 9 个容器全部通过健康检查。
- 基础设施为真实 MySQL、PostgreSQL、Redis 和 Kafka 容器，应用使用实际 HTTP/JWT、事务和消息访问。
- Kafka 持久化路径修正为镜像中 appuser 拥有的 `/var/lib/kafka/data`；额外验证全新命名卷可由 UID 1000 写入。
- `docker compose --env-file .env.example config --quiet`、最终工作流的 `actionlint:1.7.7` 校验，以及 `git diff --check` 均通过。

### 基础价格

`python scripts/smoke.py --env-file .env.example` 通过：未登录返回 401；管理员 JWT 登录；创建和审批申请；outbox 经 Kafka 投影到 MySQL；Redis 多次读取一致；第二次审批使缓存更新，旧价格历史和半开区间保留；过期版本审批返回 409。

本次 SKU：`6318352417154639`，申请 ID：`1`、`2`，历史区间数：2，价格：1000、1250 分。

### 促销

`python scripts/smoke-promotions.py --env-file .env.example` 通过：不同创建者和管理员身份、伪造 createdBy 无效、创建者无审核/发布权限；创建→提交→审批→发布→outbox→Kafka→expander，形成 2 个 PostgreSQL 时间片，tracker 与切片版本均为 4、状态 ACTIVE；回滚后版本为 5、状态 DELETED、切片数为 0。临时 ROLE_USER 账号在 finally 中删除，促销和审计记录保留。

本次促销 ID：`2898b25c-d9f7-4b5d-a490-283d3a408349`。

## 交付状态

测试后停止本项目容器，保留命名卷和本地镜像。可在根目录执行 `docker compose --env-file .env.example up -d --no-build --wait` 重启，或按 README 从源码构建。

上述证据来自本地验证，远端工作流结果请查看仓库 Actions 页面。用户确认没有 EC2，暂不部署云端，因此没有 AWS 部署结果；工作流中的 EC2 部署必须手动勾选启用，普通推送不会触发。促销最终折扣合成、完整租户隔离和历史 OOM 事故证据按 [简历核对说明](resume-audit.md) 中的实际范围记录。
