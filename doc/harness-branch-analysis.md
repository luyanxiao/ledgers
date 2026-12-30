# Ledgers 仓库分支分析与 Harness 验证方案

> 分析对象：`adorsys/ledgers` 本地克隆（Java 多模块 Maven 账务/开放银行系统）
> 分析日期：2026-12-30 · 当前 HEAD：`develop @ c8bf3d76`（2025-03-27）

---

## 1. 结论速览

| 项目 | 结论 |
| --- | --- |
| 本地/远端是否还有 feature 分支 | **没有**。远端仅保留 `develop`、`master`、大量 `release-*`、`support-3.x` 和一个 dependabot 分支；所有历史 `feature/*` 分支在合入后已删除 |
| "回退"与"抽出"如何落地 | 从 develop 上的 merge commit `M` 取 `M^1` = feature 合入前基线；取 `M^2` 或 `git diff M^1 M` = 原 feature 实现。见第 7 节 |
| 最适合做 harness 基准的 feature | **`e1c2272b` — `feature/DM_login_attempts`（MR !350，登录失败次数限制）** |
| 首推理由 | 需求三件套齐全（MR 描述 + 提交说明 + release note v3.1）、改动仅 17 文件 / +293 −60、新增大量带断言的单元测试、Java 8 基线易本地构建 |
| 备选 | `65cf5107`（DispoCredit，`!505`）、`4b874d8f`（支付校验链，`!524`）、`6e3d1fa1`（AccountDetails/Transactions 模型，`!579`） |
| 当前最大阻塞 | 本机**未安装 Maven、无 Docker**，且 `~/.m2/repository` 仅 107M；需先补齐构建工具链才能跑对比测试 |

---

## 2. 分支全景

| 维度 | 现状 |
| --- | --- |
| 当前检出分支 | `develop`（干净工作区，与 `origin/develop` 一致） |
| `develop` HEAD | `c8bf3d76` `Merge branch 'refactor/issue-2008-change-copyright-from-2024-to-2025' into 'develop'` |
| `master` | `7f1a9084`（2021-12-06，停在 release-4.17），此后不再更新，实际主线是 `develop` |
| 远端分支分类 | `develop`（主线）、`master`（冻结）、`release-0.1` ~ `release-5.1` + 各 RC/补丁版（约 80 个）、`support-3.x`、`dependabot/maven/org.json-json-20231013` |
| 标签 | 3.5 ~ 4.9.2 等（部分旧版本） |
| 历史规模 | 1927 个提交，其中 develop 第一父链 868 个、**566 次 merge**，时间跨度 2018-08-01 ~ 2025-03-27 |
| 分支命名规律 | 早期 `feature/<开发者缩写>_<业务名>`（DM、HHE、SSE、CGA、AMU、KOA、OZ、BFO、EBR），2024 起改用 `feature/6.x/<ISSUE>-<描述>`；另有 `bugfix/`、`refactor/`、`ci/`、`setup/` |
| 合并提交信息质量 | 绝大多数带一行需求描述 + `See merge request adorsys/xs2a/ledgers!<MR号>`，**天然适合作为 harness 需求输入的锚点** |

分支规范见 `doc/branch_&_commit_standards.md`（内容仅指向外部 Confluence 链接）。

---

## 3. Feature 演进分布

| 时期 | 版本线 | 特征 | 适合做 harness 用例？ |
| --- | --- | --- | --- |
| 2018–2020 | 3.x | 业务功能密集期：账户、支付、SCA、用户权限、DB revert | ★★★ 最佳 |
| 2020–2021 | 4.x | 业务功能 + 重构并存：信用额度、支付校验、全局响应、UI 模型 | ★★★ 最佳 |
| 2022 | 4.18–5.x | 模型升级、Keycloak 迁移 | ★★ 可用 |
| 2023–2025 | 5.x–6.2 | 以依赖升级、版权、CI、Keycloak 26 升级为主，业务功能极少 | ★ 基本不适合 |

**结论**：要拿"有真实业务语义的 feature"做 harness 输入，必须从 2018–2022 的历史 merge 中抽取，而不是从当前 develop 往回退几个提交。

---

## 4. 筛选方法与量化结果

以 `git diff <merge>^1 <merge>` 度量每个 merge 的净变更，筛选条件：

- 含生产 Java 代码改动（`prod >= 1`）
- 含测试改动（`tests >= 1`）
- 净变更行数 ≤ 1200（单人/harness 可一次性生成的规模）

结果：**180 / 566** 个 merge 命中。再按「需求可还原度（MR 描述 + release notes）」「黄金测试强度（新增 `@Test` 与断言，而非构造器适配）」「基线可构建性」三项人工复核，得到下表。

---

## 5. 候选 Feature 对比表

| 推荐 | Merge Commit | 分支 / MR | 基线版本 (Java / Boot) | 规模 (prod/test/行数) | 新增断言强度 | 需求描述来源 | 备注 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| **首选** | `e1c2272b` (2020-04-15) | `feature/DM_login_attempts` / !350 | 3.1-SNAPSHOT (Java 8 / 2.1.1) | 11 / 5 / 353 | **强**：新增 10+ `@Test`、`expected=MiddlewareModuleException`、新增配置 `sca.authCode.failed.max` / `sca.login.failed.max` | MR "Login attempts" + commit "added attempts limit for login for consent/payment operations added token lifetime property" + `v3.1.md` | 端到端闭环：配置 → 错误码 → HTTP 状态 → SCA 服务 → 测试 |
| **备选 1** | `65cf5107` (2020-12-23) | `feature/DM_add_credit_limit` / !505 | 4.4-SNAPSHOT (Java 11 / 2.3.1) | 14 / 8 / 209 | 中：2 个新 `@Test`、`assertEquals(0, depositAccount.getCreditLimit()...)`、余额/支付拒绝断言 | MR + commit "added DispoCredit functionality" + `v4.4.md` "Added DispoCredit support" | 涉及 Liquibase migration `0037-add-credit-to-account.xml`，跨 deposit-account / middleware / app 三层 |
| **备选 2** | `4b874d8f` (2021-02-24) | `feature/DM_payment_validator` / !524 | 4.7-SNAPSHOT (Java 11 / 2.3.1) | 26 / 11 / 1403 | **强**：大量 `@Test` + `assertDoesNotThrow` / `assertThrows(DepositModuleException.class)` | MR + commit "added payment validator" + `v4.7.md`（含两个配置属性名） | 规模偏大，适合作为进阶/完整度挑战用例 |
| **备选 3** | `6e3d1fa1` (2022-02-02) | `feature/SSE_Add_current_models_for_AccountDetails_and_AccountTransactions_in_Ledgers` / !579 | 4.18-SNAPSHOT (Java 11 / 2.3.1) | 21 / 13 / 791 | 中：多为映射测试 | MR + commit `#1009 Added current models...` | 67 文件变更、DTO 字段多，需求从标题可还原但 spec 很长 |
| 谨慎 | `ea330049` (2020-05-06) | `feature/DM_add_account_block` / !376 | 3.4-SNAPSHOT (Java 8 / 2.2.4) | 12 / 15 / 315 | **弱**：15 个测试文件全是构造器/字段适配，**0 个新增 `@Test` 或断言** | MR "added block to DepositAccount, removed obsolete low-level AccountStatus" + `v3.5.md` | 需求清晰，但缺少独立验收测试，不适合做行为等价对比 |
| 谨慎 | `bb85e63c` (2020-06-03) | `feature/HHE_db_state_revert` / !405 | 3.6-SNAPSHOT (Java 8 / 2.2.4) | 11 / 9 / 208 | 弱：主要是实体字段适配 | MR + `v3.6.md` "Added revert mechanism for database" | 强依赖 DB / migration，单元测试覆盖不足 |
| 排除 | 2023–2025 近期 merge | keycloak 升级、版权、CI、依赖 | 6.x (Java 17 / Boot 3.3.5) | — | — | 仅一行 CI/重构描述 | 无业务功能语义，无法转成有意义的 harness 需求 |

> 关键提醒：**test diff 文件数不等于验收测试数**。很多 feature 给 BO/TO 加了字段后，需要同步修改所有测试里的构造器调用，这类改动只是"编译适配"。上述"新增断言强度"列已把它剔除。

---

## 6. 首推用例深度拆解：`e1c2272b`

### 6.1 需求来源三件套（不含实现，可直接供 harness 使用）

1. **MR 标题**：`Login attempts`（MR !350）
2. **分支内提交说明**：`added attempts limit for login for consent/payment operations added token lifetime property`
3. **Release notes v3.1**：`Added maximum login count per authorisation for login for consent`

### 6.2 改动分布

| 模块 | 生产文件 | 测试文件 | 关键内容 |
| --- | --- | --- | --- |
| `ledgers-app` | 1 | — | `application.yml` 新增 `sca.authCode.failed.max: 2`、`sca.login.failed.max: 2` |
| `ledgers-middleware-service-api` | 1 | — | `MiddlewareErrorCode` 新增 `PSU_AUTH_ATTEMPT_INVALID` |
| `ledgers-middleware-rest-api` | 2 | — | `ExceptionAdvisor`、`MiddlewareHttpStatusResolver`（错误码→HTTP 状态映射） |
| `ledgers-middleware-service-impl` | 4 | 4 | `SCAUtils`（抽取工具类）、各 Service 注入失败次数校验；新增 `SCAUtilsTest.java` |
| `ledgers-sca` | 3 | 1 | `ScaValidationBO`、`SCAOperationService(Impl)` 记录/校验失败次数；`SCAOperationServiceImplTest` |

### 6.3 基于上述信息反推的 Harness 需求输入（Spec 骨架示例）

> 只使用需求侧信息 + base 代码库上下文编写，**不向 harness 暴露原实现的 diff 与新增测试**。

```markdown
# 需求：为 SCA 登录/授权流程增加失败次数上限

## 背景
当前 SCA 授权流程对登录与授权码（auth code）的错误尝试次数没有限制，
可无限重试。需要在 middleware 与 sca 模块增加可配置的失败次数上限。

## 功能要求
1. 在应用配置中提供两个可配置阈值：
   - `sca.login.failed.max`（登录失败最大次数）
   - `sca.authCode.failed.max`（授权码校验失败最大次数）
2. 对 consent / payment 操作的登录授权流程，统计失败尝试次数；
   超过阈值时拒绝继续校验，并返回明确的业务错误码（如 PSU_AUTH_ATTEMPT_INVALID），
   映射为恰当的 HTTP 状态码。
3. 保留现有 token 生命周期相关配置/行为，不破坏既有 SCA 流程。

## 验收标准
- 阈值内的失败尝试按原有错误码返回；达到上限后返回次数失效错误
- 配置属性可通过 application.yml 调整
- 既有单元测试全部通过，且新增用例覆盖超限场景
```

> 注意：实际需求描述的粒度由你的 harness 协议决定。若为了公平对比，建议固定"需求输入 = MR 描述 + release notes + 一段统一模板扩写"，不要用实现 diff 去补细节，否则等于给 harness 递答案。

### 6.4 黄金测试来源

`git diff e1c2272b^1 e1c2272b -- '*src/test*'` 中的新增用例，重点是：

- `MiddlewareAccountManagementServiceImplTest` / `MiddlewareOnlineBankingServiceImplTest` / `MiddlewarePaymentServiceImplTest`：`@Test(expected = MiddlewareModuleException.class)`
- `SCAOperationServiceImplTest`：失败次数累计与校验
- `SCAUtilsTest.java`（新增文件）：工具类方法行为断言

---

## 7. 抽取 Feature 的两种方式（Git 命令）

设目标 merge commit 为 `M`（如 `e1c2272b`）。

### 方案 A（推荐）：回退出 base 分支 + 保留 gold 分支

```bash
# 1. 基线：feature 合入前的 develop 快照（harness 的输入代码库）
git checkout -b harness-base/login-attempts e1c2272b^1

# 2. 原实现（ground truth）：feature 合入后的完整快照，仅用于评估对比
git checkout -b harness-gold/login-attempts e1c2272b

# 3. 导出 ground-truth patch 与 golden test patch
git diff e1c2272b^1 e1c2272b > /tmp/login-attempts.gold.patch
git diff e1c2272b^1 e1c2272b -- '*src/test*' > /tmp/login-attempts.golden-tests.patch
```

优点：base 与 gold 都是完整的、可编译的仓库快照，无 rebase 冲突，最贴近"从 develop 回退"的语义。

### 方案 B：重建原 feature 分支

```bash
# 从 merge 的 second parent 重建分支名
git checkout -b feature-reconstructed/login-attempts e1c2272b^2

# 将其变基到 feature 合入前的 develop 基线上（消除分叉期无关提交）
git rebase --onto e1c2272b^1 $(git merge-base e1c2272b^1 e1c2272b^2) feature-reconstructed/login-attempts
```

风险：`M^2` 的分叉点通常远早于 `M^1`，中间隔着大量主线提交；`rebase --onto` 可能遇到冲突。多数情况下**直接用方案 A 即可**，不需要恢复分支名。

> 注意：不要对共享的 `develop` 做 `git reset --hard` 来回退。用新分支检出 `M^1`，既能得到回退后的代码，又不破坏主线。

---

## 8. Harness 输出与原有功能输出的对比设计

| 对比层 | 做法 | 判定指标 |
| --- | --- | --- |
| **行为等价（主指标）** | 在 `harness-base` 上应用 harness 生成代码，再打上 `golden-tests.patch`，运行对应模块单测（如 `mvn -pl ledgers-middleware/ledgers-middleware-service-impl,ledgers-sca/ledgers-sca-service-impl test`） | golden test 通过率；原 gold 分支同命令的通过率作为上限对照 |
| **既有功能不回归** | 运行 base + harness 的全量单元测试 | 与 `harness-gold` / `harness-base` 的 pass/fail 集合做差集 |
| **结构/契约对比** | 对比 `git diff M^1 HARNESS` 与 `git diff M^1 M`：文件集合、公共类/方法/DTO 字段、错误码枚举、Liquibase changelog、`application.yml` 属性 | 文件召回率、API 契约一致性、配置属性一致性 |
| **实现相似度（辅助）** | 文本/语义相似度 | 仅作参考，不作为正确性判定（harness 允许不同实现） |

建议**先做行为等价，再看契约差异**，避免因命名/结构不同而误判功能失败。

---

## 9. 环境阻塞与风险清单

| 风险 | 现状 | 建议 |
| --- | --- | --- |
| 构建工具缺失 | `mvn` 未安装、无 `docker` / `docker-compose`；`~/.m2/repository` 仅 107M | 安装 Maven 3.8+；优先选 `h2` profile 跑单元测试（见 `doc/GETTING_STARTED.md`），避免依赖 Docker/Postgres/Keycloak |
| JDK 与旧基线 | 本机 Java 17；候选基线多为 Java 8 / 11 + Spring Boot 2.x | Java 17 编译 `source=1.8/11` 通常可行，但 Lombok / Mockito 旧版本可能有兼容问题；备选是切到 6.x 基线（Java 17 / Boot 3.3.5）的 feature，但业务语义弱 |
| 需求输入过简 | MR 描述多为一句话，release notes 也常只有一行 | 需固定一套扩写模板，把验收标准、配置名、错误码行为补进 spec；**严禁把实现 diff 泄露进需求输入** |
| 黄金测试含金量 | 大量 test diff 只是构造器适配 | 按第 5 节"新增断言强度"筛，优先 `e1c2272b`、`4b874d8f` |
| 跨模块耦合 | 多数 feature 横跨 app / middleware / deposit-account / sca / db | harness 需要全仓库上下文而非单文件补全；评估时按模块分别统计通过率 |
| Feature 分支已删除 | 远端无 `feature/*` | 只能通过 merge commit 的 `^1`/`^2` 还原（第 7 节） |

---

## 10. 建议执行顺序

1. **补齐构建链**：安装 Maven，在 `develop` 上试跑 `mvn test`（或 h2 profile），确认本机具备跑单测的能力。
2. **确定基准 feature**：先用 `e1c2272b`（Login attempts）做 pilot；跑通后再用 `65cf5107`（DispoCredit）和 `4b874d8f`（Payment validator）扩展样本。
3. **建立三份输入**：
   - `harness-base`：检出 `e1c2272b^1`
   - `spec.md`：MR + commit message + `v3.1.md` + 统一模板扩写（不含实现）
   - `golden-tests.patch`：仅含测试 diff 中的新增/断言部分
4. **跑 harness**：在 `harness-base` 上以 `spec.md` 为需求输入生成实现。
5. **对比**：应用 `golden-tests.patch` 跑行为等价测试；与 `harness-gold`（`e1c2272b`）结果对照，再做契约/文件差异分析。
6. **固化评测集**：按同样流程再抽 3–5 个 feature，形成 harness 的回归基准。

---

## 11. 补充：按 Release 边界回退的可行性

Release 分支（`origin/release-*`）都是完整快照，直接 `git checkout -b harness-base <release>` 即可，不需要 rebase，操作上比从 merge commit 还原 feature 更简单。但**最近几个 release 没有业务功能**，全是技术栈升级：

| Release | 基线 | 实际内容（来自 `doc/release-notes/` 与提交记录） | 业务功能？ |
| --- | --- | --- | --- |
| `develop` (6.2-SNAPSHOT, HEAD) | Java 17 / Boot 3.3.5 | 版权 2024→2025、同步 GitHub CI、分支与提交规范 | 无 |
| 6.1 | Java 17 | commons-collections4 4.4 迁移、Spring Security 6.3.4、OpenFeign 4.1.3、Boot 3.3.4、commons-io 2.17、dbunit 2.8、testcontainers 1.20.3、Keycloak 26.0.2、Docker 24.0.5 | 无，纯依赖 |
| 6.0 | Java 17 | Boot 3.2.7、Security 6.1.9、Keycloak 24.0.5 | 无，纯依赖 |
| `release-5.1` (`3e52b5d6`) | Java 17 / Boot 3.2 | Boot 3.2.0、org.json、OpenFeign 4.1.0、Security 6.1.3、springdoc 2.3.0、jackson；增加单测覆盖率、修 code smells；合入 `integration_tests` / `EBRR_IT_tests` | 基本无，仅集成测试增量 |
| `release-5.0` (`d0005f37`) | Java 17 / Boot 3.0.7 | 迁移到 Java 17、Keycloak 22.0.3、Security 6.0.5、guava 32 | 无，平台迁移 |
| 4.18–4.22 | Java 11 / Boot 2.7 | 4.18 新增 `additionalInformation` / `remittanceInformation...Array` 等字段；其余为 Keycloak 17、Boot 2.7、SMTP 配置 | 4.18 有少量 DTO 扩展 |

**最近仍含明确业务功能的 Release（Java 11 基线，比 Java 8 更贴近本机 Java 17）**：

| Release | 业务功能 | 对应 develop 上的 feature merge |
| --- | --- | --- |
| `release-4.17` (`a466e538`) | `EMAIL` SCA 方法按 BerlinGroup 规范改名为 `SMTP_OTP`；禁用 `endToEndIdentification` 校验 | `44ef2816`（#1021，MR !575，8 prod / 7 test / 133 行）、`375b48ca`（MR !576） |
| `release-4.14` (`e44449d3`) | 账户列表结果增加余额返回开关；`creditorAddress` 改为可选 | `44d98cd3`（`feature/CGA_Add_account_balance_ttp_ui`）、`b1817e9e`（`feature/CGA_Optional_creditorAddress`） |
| `release-4.13` (`19854e16`) | 允许编辑 Keycloak 用户名、TPP-UI 按后端显示账户详情、修复多层级用户访问 | `7a17a355`、`8715ba0c`、`134ab545` |
| `release-4.11` (`15f490e0`) | 新增 `/staff-access/users/logins/{branchId}` 端点、调整邮箱确认流程 | `731cc75e`、`b406b1f6` |
| `release-4.7` (`ff6065e6`) | 支付校验服务链、独立发起控制器、邮箱确认重定向 | `4b874d8f`（MR !524）、`65373bd7` |
| `release-4.4` (`74458164`) | 新增 DispoCredit 信用额度支持 | `65cf5107`（MR !505） |

**按目标选择**：

- 测「从需求实现一个业务功能」：用 `release-4.13` 作 base、`release-4.14` 作 gold，或直接取 `44ef2816`（#1021，需求极明确、规模 133 行），Java 11 基线易构建。
- 测「版本升级 / 框架迁移」：5.0 / 5.1 / 6.0 / 6.1 是现成的 release-to-release 基准，Java 17 与本机一致，但需求偏机械、业务语义弱。

---

## 12. 补充：develop 近期是否有「新增功能接口」可回退

对 develop 的 diff 逐一扫描新增 `@*Mapping` 注解和 API 方法声明，结论：**2022 年至今没有新增过功能接口**。

| 近期合并 | 日期 | 实际改动 | 新增接口？ |
| --- | --- | --- | --- |
| `c8bf3d76` | 2025-03-27 | 版权 2024→2025 | 否 |
| `56ec8c12` | 2025-03-27 | CI 同步到 GitHub | 否 |
| `4b96f9a0` | 2025-02-22 | 分支/提交规范、CI 校验 | 否 |
| `ec928253` | 2025-02-10 | Keycloak 升级到 26.0.2 | 否 |
| `55f88600` / `abc771fa` | 2024-11 / 2024-10 | 漏洞依赖更新、6.0 后维护 | 否 |

**最近一次真正新增功能接口**：`44d98cd3`（2021-06-16，`feature/CGA_Add_account_balance_ttp_ui`，MR !570，Java 11 基线）

- 新增端点：`GET .../paged` 分页查询全部支付（`getAllPaymentsPaged`），以及账户列表 `withBalance` 查询参数开关
- 规模：17 文件，+64 / −16；需求来源：MR "add flag to add balance to account list result" + `doc/release-notes/v4.14.md`
- 缺点：测试仅 2 个文件、纯签名适配，**无新增断言**，不适合作为行为等价的 golden test
- 回退基线：`git checkout -b harness-base/account-balance-ttp-ui 44d98cd3^1`

`44d98cd3` 之后唯一涉及 API 方法声明变化的是 `e3c1737a`（2023-06-14，`bugfix/HHE_changed_account_creation_response`，MR !599），属于修改 `createDepositAccountForUser` 返回类型的 bugfix，非新增功能接口。

---

## 13. 边缘模块盘点（用于基准化校验）

> 已从 develop 创建 `specflow_poc` 分支；以下分析基于该分支当前代码（6.2-SNAPSHOT，Java 17 / Spring Boot 3.3.5）。

### 13.1 顶层模块全景

| 顶层模块 | Java 文件 (main/test) | 主代码行 / 测试行 | 依赖它的模块数 | 边缘性 |
| --- | --- | --- | --- | --- |
| `ledgers-middleware` | 229 / 63 | 11167 / 7407 | 多（核心） | 核心，不删 |
| `ledgers-deposit-account` | 79 / 21 | 4711 / 3085 | 多（核心） | 核心，不删 |
| `ledgers-postings` | 80 / 26 | 3953 / 2714 | 中 | 核心账务，不删 |
| `ledgers-user-management` | 63 / 12 | 2614 / 1627 | 多 | 核心，仅 REST 层可拆 |
| `ledgers-sca` | 53 / 15 | 2106 / 1651 | 多 | 核心，不删 |
| `ledgers-app` | 29 / 11 | 1550 / 1239 | 0 | 唯一生产启动入口，不删 |
| `keycloak` | 22 / 12 | 1434 / 942 | 子模块 `keycloak-client` 被 2 个模块依赖 | 部分边缘 |
| `ledgers-utils` | 25 / 2 | 598 / 93 | 13 | 公共底座，不删 |
| `ledgers-cleanup-service` | 4 / 1 | 175 / 176 | 1（`ledgers-deposit-account-service-impl`） | **高（小且内聚）** |
| `ledgers-security` | 4 / 0 | 75 / 0 | 3 | 小但被依赖 |
| `ledgers-db` | 0 / 0 | Liquibase / CSV | 1（`ledgers-app`） | 无 Java，迁移脚本 |
| `ledgers-jaxb-api` | 0 / 0 | xsd / xjb | 1（`ledgers-middleware-service-impl`） | 无 Java，代码生成 |

### 13.2 零反向依赖的叶子子模块（可整模块删除而不破坏编译）

| 子模块 | 规模 | 自带测试 | 说明 |
| --- | --- | --- | --- |
| `ledgers-user-management/ledgers-user-management-rest-server` | 5 Java / 268 行 | `UserResourceTest`，5+ `@Test` + 真实 `assertEquals` / `verify` | **最佳整模块删除候选**：纯 REST 层，仅依赖 `service-api` + `utils` |
| `ledgers-postings/ledgers-postings-rest-server` | 7 Java / 368 行 | 无 | 纯 REST 层，含 ChartOfAccount / Ledger / Posting / Health 控制器 |
| `keycloak/keycloak-token-exchange` | 4 Java + SPI 配置 / 352 行 | 无 | 独立 Keycloak SPI 插件，与主应用零耦合 |

### 13.3 校准任务推荐

| 目标 | 首选对象 | 理由 | 注意 |
| --- | --- | --- | --- |
| **校验「删掉后剩余项目仍能编译/跑测试」** | `um-rest-server` | 零反向依赖 + 自带测试，删掉后其余模块完全不受影响 | 需同时从 `ledgers-user-management/pom.xml` 移除 `<module>` |
| **校验「删掉 → harness 重建 → 行为对比」** | `ledgers-cleanup-service` | 仅 175 行主代码 + 176 行测试，10 个 `@Test`（含异常分支与参数捕获），golden test 最扎实；需求（按 SQL 脚本删除/回滚账户、用户、分支、分录）边界极清晰 | 外部有 2 处引用需一并处理：`DepositAccountCleanupServiceImpl.java` 与 `DepositAccountServiceConfiguration.java` 的 `@ComponentScan(basePackages = "de.adorsys.ledgers.cleanup")`。属于「中等难度」校准任务 |
| **最轻量的冒烟校验** | `postings-rest-server` 或 `keycloak-token-exchange` | 零反向依赖、零外部引用，删除成本最低 | 无自带测试，只能验编译 / 契约 |

### 13.4 两种临时移除方式

不物理删除、只跳过构建（适合先验证环境）：

```bash
mvn test -pl '!ledgers-user-management/ledgers-user-management-rest-server'
```

物理移除并让 harness 重建（需同步删父 pom 的 `<module>` 声明）：

```bash
# 例：移除 um-rest-server
git rm -r ledgers-user-management/ledgers-user-management-rest-server
# 并从 ledgers-user-management/pom.xml 的 <modules> 中删除对应一行
```

### 13.5 各候选模块的功能与业务主流程影响（基于源码核实）

| 候选 | 实际功能 | 是否进入 `ledgers-app` 主应用 | 对业务主流程的影响 |
| --- | --- | --- | --- |
| `um-rest-server` | 遗留独立用户 REST 层：`POST /users/`、`GET /users/{id}`、`GET /users/?login=`、`PUT /users/{id}/sca-data`、`GET /users/all` | **否**。`LedgersApplication` 只 `@EnableUserManagementService`（扫描 `de.adorsys.ledgers.um.impl`），不导入 `um.rest`；线上用户管理走 `middleware-rest-server` | **零影响**；删掉不影响运行时任何端点 |
| `postings-rest-server` | 遗留独立复式记账 REST 层： `/coas`、`/ledgers`、`/accounts`、`/postings`、`/greeting` 的创建与查询 | **否**。`@EnablePostingService` 扫描 `de.adorsys.ledgers.postings.impl`，不扫描 `de.adorsys.ledgers.rest.posting` | **零影响**；主应用记账走内部 service |
| `keycloak-token-exchange` | Keycloak SPI 插件（RealmResourceProvider），允许带 `long_lived_token` 角色的用户通过 token exchange 申请自定义 `tokenLifespanInSeconds` / `scope` 的长效 token | **否**，独立部署到 Keycloak 服务器（含 `jboss-deployment-structure.xml` 与 SPI 注册文件） | **零影响于普通登录/交易**；仅长效 token 交换场景失效 |
| `ledgers-cleanup-service` | 数据清理/回滚底座：5 个原生 SQL 级联删除 `deleteBranch` / `deleteUser` / `deleteAccount` / `deletePostings` / `rollBackBranch`，跨 payment、consent、sca_operation、posting、ledger_account、users、recovery_point 等表 | **是**（通过 `DepositAccountServiceConfiguration` 的 `@ComponentScan("de.adorsys.ledgers.cleanup")`） | **不影响开户/支付/SCA/过账主链路**，但影响 Staff 管理端的删除交易/删除账户/删除用户/删除分支与恢复点回滚（`DataMgmtStaffResource` → `MiddlewareCleanupServiceImpl` / `MiddlewareRecoveryPointServiceImpl` → `DepositAccountCleanupServiceImpl`）。删前需处理 2 处外部引用 |

**结论**：若目标是「零业务影响地临时删模块做校验」，选前三个（推荐 `um-rest-server`，还自带 golden test）；`cleanup-service` 只适合在明确要模拟「管理端删除/回滚能力缺失」时使用。




