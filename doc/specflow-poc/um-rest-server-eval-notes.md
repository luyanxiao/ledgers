# um-rest-server 评测说明（仅评测方使用，不作为 harness 需求输入）

## 1. 实验设置

| 项 | 内容 |
| --- | --- |
| 需求输入 | `doc/specflow-poc/um-rest-server-requirements.md`（B 版：仅 HTTP 契约与模块边界，不含包/类/方法名约定） |
| 基线分支 | `specflow_poc`（基于 `develop @ c8bf3d76`，已物理删除 `ledgers-user-management/ledgers-user-management-rest-server` 9 个文件，并从 `ledgers-user-management/pom.xml` 的 `<modules>` 移除声明） |
| 原实现参考 | `develop` 分支 `ledgers-user-management/ledgers-user-management-rest-server` |
| 选择 B 的理由 | 验证「从需求理解到结构决策」的真实能力，避免把原实现命名喂进需求导致评测虚高 |

## 2. 三路对照

| 路 | 代码来源 | 用途 |
| --- | --- | --- |
| Base | `specflow_poc` 当前状态 | 验证基线可编译、其余模块测试全绿 |
| Gold | `develop @ c8bf3d76` 的原模块实现 | 验证原实现在本机环境可跑通，作为行为参照 |
| Harness | 把需求输入交给 harness 后生成的新模块 | 评测对象 |

## 3. 验收口径

- **主指标**：HTTP 契约级验收测试 `doc/specflow-poc/golden-tests/um-rest-server/UmRestContractHttpTest.java`（8 个 `@Test`，MockMvc，不绑定控制器/方法命名）。
  回放方式：将文件拷贝到 harness 输出模块的 `src/test/java/de/adorsys/ledgers/um/rest/`，运行
  `mvn -pl ledgers-user-management/ledgers-user-management-rest-server -am test`。
- **附加参考（仅适用于 A 版消融）**：归档的原单元测试 `doc/specflow-poc/golden-tests/um-rest-server/UserResourceTest.java` 及 3 个 fixture（`user.json`、`user-BO.yml`、`scaUserData.json`），使用 `@InjectMocks UserResource` 直接绑定具体类名与方法名，仅可用于带「兼容性约定」的 A 版输入，不能用于 B 版评价。

## 4. 与原实现的已知差异（评分时须知）

1. **404 映射**：原实现定义了 `NotFoundRestException`（`getStatus()=404`、`getCode()="404_NotFoundRestException"`），但模块内**没有** `@ControllerAdvice` / `@ExceptionHandler`，因此真实 HTTP 请求下抛该异常不会返回 404（Spring 默认 500）。B 版需求把「领域异常 → HTTP 404」明确为对外契约，属于对原实现缺陷的规整，评分按需求规格而非按原实现回放。
2. **错误码字符串**：B 版不约束错误码字面值，避免通过 `"404_NotFoundRestException"` 暗示原异常类名；HTTP 验收只断言状态码。
3. **异常消息**：`UserManagementModuleException` 使用 Lombok `@Builder`，未调用 `super(message)`，`getMessage()` 通常为 null，因此需求不要求响应体携带原异常消息。
4. **依赖清单**：B 版只约束依赖边界（禁 `um-service-impl` / `um-repository`），不锁死 `javatar-commons` 等具体测试工具库。

## 5. 后续可选：A/B 消融

如需量化「给不给实现命名约定」的影响，可在 B 版需求末尾追加一节「兼容性约定」，内容包含：`de.adorsys.ledgers.um.rest.controller.UserResource`、常量 `USERS = "/users/"`、异常类 `RestException` / `NotFoundRestException`、5 个方法名与 `ResponseEntity<...>` 返回类型、错误码 `"404_NotFoundRestException"`。此时两轮共用同一份 HTTP 验收作为主指标，A 轮可额外统计原 `UserResourceTest` 通过率。

## 6. 环境前置

本机当前无 `mvn` 与 Docker，需先安装 Maven 并验证 Base / Gold 两路可编译、可跑测试，再启动 harness；否则 harness 输出失败无法区分是生成问题还是构建环境问题。
