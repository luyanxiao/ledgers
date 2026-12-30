# 需求规格：新增用户管理 REST 适配模块（um-rest-server）

## 1. 背景与目标

Ledgers 的用户管理领域已提供领域服务 `UserService`（`ledgers-user-management-service-api`）以及 `UserBO`、`ScaUserDataBO` 等领域模型，但缺少将其暴露为 HTTP API 的独立 REST 适配模块。

本次需求：在 `ledgers-user-management` 聚合模块下新增一个 Maven 子模块 `ledgers-user-management-rest-server`，提供用户创建、按 ID / 登录名查询、SCA 认证数据更新和用户列表查询的 REST 接口。本模块只做 HTTP 与领域对象之间的适配，不承载业务逻辑。

## 2. 模块边界与集成约束

| 项 | 要求 |
| --- | --- |
| Maven 坐标 | `de.adorsys.ledgers:ledgers-user-management-rest-server:6.2-SNAPSHOT`，父模块为 `ledgers-user-management`，须在父 POM 的 `<modules>` 中注册 |
| 允许依赖 | `ledgers-user-management-service-api`、`ledgers-utils`、Spring Web MVC（及构建所需的 Spring Boot starter）；测试依赖 `spring-boot-starter-test` |
| 禁止依赖 | `ledgers-user-management-service-impl`、`ledgers-user-management-repository`，不得直接访问数据库或 EntityManager |
| 不应包含 | 业务逻辑实现、Repository、自定义鉴权/安全规则、全局业务配置 |
| 与主应用关系 | 保持解耦：`ledgers-app` 通过 `@EnableUserManagementService` 仅加载 service 层，不加载本模块；本模块可作为独立 REST 服务部署 |

## 3. 技术栈与组件可见性

- 遵循仓库根 POM 的技术栈（Java 17、Spring Boot 3.3.5、Spring Web MVC）。
- 为实现独立部署与 HTTP 验收发现，控制器类须位于 `de.adorsys.ledgers.um` 包及其子包下；具体包名、类名、方法划分、异常类组织方式由实现方自行决定。

## 4. 对外 HTTP 契约

所有端点的基础路径为 `/users/`。

| 编号 | 方法与路径 | 请求 | 处理逻辑 | 响应 |
| --- | --- | --- | --- | --- |
| FR-1 | `POST /users/` | JSON body：`UserBO` | 调用 `UserService.create(user)`，以返回对象的 `login` 构造 Location | `201 Created`，Header `Location: /users/{login}`，无响应体 |
| FR-2 | `GET /users/{id}` | 路径参数 `id` | 调用 `UserService.findById(id)` | `200 OK` + `UserBO` JSON；领域异常按第 5 节处理 |
| FR-3 | `GET /users/?login={login}` | 查询参数 `login` | 调用 `UserService.findByLogin(login)` | `200 OK` + `UserBO` JSON；领域异常按第 5 节处理 |
| FR-4 | `PUT /users/{id}/sca-data` | 路径参数 `id` + JSON body：`List<ScaUserDataBO>` | 先调用 `findById(id)` 取得用户 `login`，再以该 `login` 调用 `updateScaData(data, login)`；以 `updateScaData` 返回对象的 `id` 构造 Location | `201 Created`，Header `Location: /users/{id}`；领域异常按第 5 节处理 |
| FR-5 | `GET /users/all` | 无 | 调用 `UserService.listUsers(0, 10)` | `200 OK` + `List<UserBO>` JSON |

补充约定：

1. **路由优先级**：`GET /users/all` 须优先于 `GET /users/{id}` 匹配，不得把 `all` 当作用户 ID 处理。
2. **Location 构造**：FR-1 使用 `create` 返回对象的 `login`；FR-4 使用 `updateScaData` 返回对象的 `id`（可能与路径参数 `id` 不同，以返回对象为准）。格式为相对路径 `/users/{值}`。
3. **固定分页**：FR-5 不提供分页请求参数，固定查询第 0 页、每页 10 条，此为兼容既有行为的约束。
4. 除本规格明确定义的行为外，参数校验与未知异常按 Spring MVC 默认行为处理。

## 5. 错误处理

1. FR-2、FR-3、FR-4 中，当 `UserService` 抛出 `de.adorsys.ledgers.util.exception.UserManagementModuleException` 时，须转为 **HTTP 404 Not Found** 响应；转换后不得再访问数据库或其它外部资源。
2. 该转换仅针对上述三个端点的此类领域异常；其它异常不在此规格的约束范围内。

## 6. 验收标准

### 6.1 行为验收

以 `UserService` 被 Mock 为前提，按 HTTP 契约发送请求：

| 用例 | 前置条件 | 期望结果 |
| --- | --- | --- |
| 创建用户 | 给定合法 `UserBO`（含 `login`），`create` 返回该对象 | `201 Created`；`Location` 为 `/users/{返回对象.login}`；`create` 调用 1 次 |
| 按 login 查询 | `findByLogin` 返回指定 `UserBO` | `200 OK`；响应体等于该 `UserBO`；`findByLogin` 调用 1 次，入参为请求的 `login` |
| 按 ID 查询 | `findById` 返回指定 `UserBO` | `200 OK`；响应体等于该 `UserBO`；`findById` 调用 1 次，入参为路径 `id` |
| 更新 SCA 数据 | `findById` 与 `updateScaData` 均返回指定 `UserBO`，输入为 `ScaUserDataBO` 列表 | `201 Created`；`Location` 为 `/users/{updateScaData 返回对象.id}`；`findById` 以路径 `id` 调用 1 次，`updateScaData` 以 `findById` 结果的 `login` 调用 1 次 |
| 用户列表 | `listUsers` 返回用户列表 | `200 OK`；响应体等于该列表；`listUsers` 调用 1 次，入参为 `(0, 10)` |
| `/users/all` 路由 | `findById` 与 `listUsers` 均被 Mock | 命中 `listUsers(0, 10)`，不调用 `findById("all")` |
| 领域异常映射 | FR-2 / FR-3 / FR-4 中 `UserService` 抛出 `UserManagementModuleException` | 返回 `404`，无其它外部资源调用 |

### 6.2 构建验收

- 在父 POM 注册该子模块后，`mvn -pl ledgers-user-management/ledgers-user-management-rest-server -am test` 全部通过。
- 不修改 `ledgers-app` 或其它业务模块的代码，其余模块测试不受影响。
