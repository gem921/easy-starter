# asign 异常响应与敏感信息治理设计方案

**编制日期：** 2026-08-21

**适用范围：** Easy Starter、Asign 后端、Asign 前端

**研究方式：** 基于当前三个 Git 工作区源码、配置、测试文件和已运行后端的实际 HTTP 响应整理。本文只记录已经从代码或运行结果确认的行为，不把推测当作结论。

## 1. 目标与非目标

### 1.1 目标

1. 让 HTTP 状态码真实表达请求结果：参数错误是 `400`，未认证是 `401`，无权限是 `403`，资源不存在是 `404`，业务冲突是 `409`，系统异常是 `500`。
2. 保留现有前端依赖的 `code/message/data` 结构，避免一次改造导致所有 API 调用方失效。
3. 禁止 SQL、数据库连接、文件绝对路径、OSS URL、类名和堆栈信息进入客户端响应、批量明细或异步任务状态。
4. 保留服务端日志中的完整异常堆栈，并让日志具备请求路径、业务标识和可关联的 traceId。
5. 让 MVC 异常、Spring Security 异常、Filter 异常、文件流异常、回调异常和异步任务失败分别有清晰的责任边界。
6. 给出可以分批发布、可回滚、可验证的迁移顺序。

### 1.2 非目标

- 本方案不要求本次立即改写 500 个 Java 源文件。
- 不把现有所有业务码重命名或删除；旧业务码先兼容，再逐步规范。
- 不把所有业务失败都改成抛异常；正常的批量部分成功仍可以通过明确的数据结构返回。
- 不把 `@NoWapperX` 当成异常安全开关。它只控制正常返回值包装，不能替代异常治理。

## 2. 现状证据

### 2.1 三个仓库和运行关系

| 仓库 | 分支 | 作用 | 研究开始时工作区状态 |
|---|---|---|---|
| `wbs-root` | `master` | `smart-core`、`wapperx`、`tokenx` 等 Starter | 无未提交修改 |
| `asign-backend` | `develop` | Spring Boot 2.3 后端 | 无未提交修改 |
| `asign-frontend` | `develop` | Vue 3 + Axios 前端 | 无未提交修改 |

`asign-backend/pom.xml:239-262` 同时引入了 `wapperx-spring-boot-starter`、`smart-core` 和 `tokenx-spring-boot-starter`。`application.yml:24-29` 开启了 `wapperX` 和 `tokenx`，因此 Starter 行为确实进入后端运行链路。

2026-08-21 研究时，`localhost:8080` 由 `com.qj.App` 进程监听，Java 命令行显示它加载了后端项目的编译产物和本地 Maven 仓库中的 Starter JAR。以下 HTTP 样本均在本次研究中重新请求，属于当时运行进程的实测结果；请求只使用 GET、无副作用的 POST 参数校验，不修改业务数据。

### 2.2 Starter 当前实现

#### `wapperx` 全局异常处理

文件：`wapperx-spring-boot-starter/src/main/java/cn/smart/wapperx/advice/ApiResponseAdvice.java`

- `@ExceptionHandler(MethodArgumentNotValidException.class)`、`BindException` 和 `MethodArgumentTypeMismatchException` 返回 `ApiResponse`，但没有设置 HTTP 状态。
- `@ExceptionHandler(Exception.class)` 位于第 76 行附近，对 `BizException` 返回业务码和原消息。
- 普通异常走 `ApiResponse.error(999, e.getMessage())`，第 84-85 行附近直接把底层异常消息返回客户端。
- 方法返回类型是 `ApiResponse<Object>`，不是带 HTTP 状态的 `ResponseEntity`。
- `beforeBodyWrite` 只处理正常返回值的 JSON 包装，不参与 Filter 层已写出的响应。

已确认的实时结果：

```text
GET /api/user/login
HTTP 200
{"data":null,"message":"Request method 'GET' not supported","code":999}
```

```text
GET /api/geo/lookup
HTTP 200
{"data":null,"message":"Required String parameter 'location' is not present","code":999}
```

```text
GET /api/geo/lookup?location=[
HTTP 200
{"data":null,"message":"400 BAD_REQUEST \"invalid location format\"","code":999}
```

`GeoController.lookup` 使用了 `@NoWapperX`，但异常仍被全局 Advice 接管，证明 `@NoWapperX` 不能阻止异常泄漏。

#### Security Advice

文件：`wapperx-spring-boot-starter/src/main/java/cn/smart/wapperx/advice/SecurityExceptionAdvice.java`

`AccessDeniedException` 返回 `ApiResponse.error(403, "权限不足")`，同样没有设置 HTTP 403。因此它只能改变响应体业务码，不能改变网络层状态。

#### `tokenx` 拦截器

文件：`tokenx-spring-boot-starter/src/main/java/cn/smart/tokenx/interceptors/TokenInterceptor.java`

- 缺少 Token：抛 `BizException(403, "token不能为空")`。
- Token 过期：抛 `BizException(406, "token时间过期")`。
- Token 无效：抛 `BizException(403, "token不正确或失效")`。
- 这些异常发生在 MVC HandlerInterceptor 中，最终通常进入 `ApiResponseAdvice`，因此当前是 HTTP 200 + 业务码。

实时验证：

```text
POST /api/asign/confirmPending
Content-Type: application/json
{}

HTTP 200
{"data":null,"message":"token不能为空","code":403}
```

#### `smart-core` 异常模型

文件：`smart-core/src/main/java/cn/smart/core/exception/BizException.java`

当前 `BizException` 只有 `code` 和 `message`，没有：

- HTTP 状态或错误类别；
- 是否允许把 message 暴露给用户的标记；
- 原始 cause；
- traceId 或错误事件标识。

因此业务码 `416`、`417`、`418` 和 HTTP 状态语义无法安全区分。比如“手机号已注册”的业务码是 416，但 HTTP 416 的标准含义并不是手机号冲突。

### 2.3 后端自己的安全与响应链路

#### 第二套 JWT Filter

文件：`asign-backend/src/main/java/com/qj/security/JwtAuthenticationFilter.java`

- 第 46-50 行对 `/api/asign/` 和 `/asign/` 直接放行，导致这部分请求不建立 Spring Security `SecurityContext`。
- 第 52 行只读取 `Token` 请求头。
- Token 无效、用户不存在、Token 过期时直接调用 `sendErrorResponse`。
- 第 126-127 行显式执行 `response.setStatus(HttpServletResponse.SC_OK)`。

实时验证：

```text
GET /api/companies
Token: invalid-token

HTTP 200
{"code":401,"message":"Token 无效"}
```

不带 Token 请求同一个受保护接口时，Spring Security 默认链路返回的是 HTTP 403 和另一套 JSON：

```json
{
  "timestamp": "...",
  "status": 403,
  "error": "Forbidden",
  "message": "",
  "path": "/api/companies"
}
```

结论：系统当前至少存在 `wapperx` 业务 JSON、JWT Filter 业务 JSON、Spring Security 默认 JSON 三种错误协议。

#### SecurityConfig

文件：`asign-backend/src/main/java/com/qj/config/SecurityConfig.java:23-49`

- 使用 Spring Security 5 / `WebSecurityConfigurerAdapter`。
- `.anyRequest().authenticated()` 负责大部分认证拒绝。
- `@PreAuthorize` 负责细粒度权限校验，当前项目有 422 处 `SecurityContextHolder`/权限相关调用痕迹和 37 个使用 `@PreAuthorize` 的文件量级。
- 没有配置统一的 `AuthenticationEntryPoint` 和 `AccessDeniedHandler`。
- JWT Filter 与 `tokenx` 同时存在，形成两套认证来源和两套放行规则。

#### 其他直接写响应的入口

- `RequestRejectedExceptionFilter` 已设置 HTTP 400，但使用手写 JSON；它应纳入统一响应工具。
- `OnlyOfficeService.writeDownload/writeCallback` 直接写 `HttpServletResponse`，必须保留原始协议要求，不能由普通 JSON Advice 包装。
- 多个导出接口使用 `response.sendError(..., e.getMessage())`，容器可能把错误消息写入错误响应。
- `@NoWapperX` 文件下载接口使用 `ResponseEntity<Resource>`，正常文件流不应被 JSON 包装，但异常响应仍必须统一脱敏。

`@NoWapperX` 在后端主代码中共有 34 处文本命中，其中 1 处位于注释，另有 5 处标在 `TransferRuleService` 方法上。`ApiResponseAdvice.supports` 只检查 Controller 返回方法对应的 `MethodParameter` 及其声明类，因此 Service 上的 5 处注解不会影响响应包装。后续应删除这些无效注解，并把该注解限制为 Controller 类或 Controller 方法使用；它始终不能作为异常处理或脱敏开关。

### 2.4 后端规模化问题统计

对 `asign-backend/src/main/java` 的静态检索结果：

| 项目 | 数量/分布 | 说明 |
|---|---:|---|
| `new BizException` / `throwBizException` | 478 处 | 业务异常和系统异常混用 |
| `BizException` 业务码 400 | 371 处 | 大量参数/业务校验依赖旧码 |
| 其它常见业务码 | 403、404、407、408、409、414-418、501-504、999、40001、40010、100055 | 不能按数字直接映射 HTTP |
| 直接抛 `RuntimeException` 等 | 317 处 | 会进入全局异常处理，当前可能暴露原消息 |
| `genFailResult` / `Result.error` / `setStatus(false)` | 96 处 | 这是“HTTP 200 + 失败业务对象”的第二条链路 |
| 包含 `getMessage()` 的主代码行 | 167 行 | 其中约 111 行进入返回值、持久化字段或异常消息 |
| 涉及出站/持久化 `getMessage()` 的文件 | 31 个文件 | 应按风险分批清理 |

高风险类别示例：

1. **直接进入全局异常响应**：`ApiResponseAdvice` 的普通 `Exception` 分支。
2. **先拼进 BizException 再进入全局响应**：
   - `ASignService.java:346,480,860,941,1540,1556,1807`
   - `OnlyOfficeService.java:99,213,329,470`
   - `ASignTaskService.java:206`
   - `DeliveryAsignService.java:245`
3. **Controller 直接放进结果对象**：
   - `ASignCallbackController.java:435,450,465`
   - `ContractController.java:518,894`
   - `CompanyBankController.java:143-198`
   - `CompanyDailyStatusController.java:102-119`
   - `CompanyMonthlyTargetController.java:93-122`
   - `OvernightLogController.java:97-269`
   - `OvernightSummaryController.java:87-307`
   - `ProductMonthController.java:100-134`
   - `TransferRuleController.java:189-591`
   - `UploadController.java:37`
4. **批量导入对象可直接序列化异常**：多个 `ExcelReadResult.ExcelErrorInfo` 的 `errorMessage` 使用 `e.getMessage()`；更严重的是 `ExcelReadResult.java:30,43` 还声明了 `private Exception exception` 和公开的 `getException()`。当该 DTO 进入 JSON 响应时，Jackson 可能继续序列化异常的 message、cause、stackTrace 等属性，这条泄漏链路不经过全局异常 Advice。
5. **异步任务持久化后再由前端展示**：
   - `ASignTaskExecutorService.java:263,297,571-572`
   - `ContractMakeTaskService.java:406,446`
   - 前端 `List.vue`、`MakeProgressDialog.vue`、`RouteCheck.vue` 会展示 `reason` / `errorMessage`。
6. **OnlyOffice 回调**：`OnlyOfficeService.java:266-270` 将 `e.getMessage()` 写入回调 JSON。该接口的 `error:1` 是 Document Server 重试协议，不能简单套普通前端协议，但同样不能返回内部细节。

### 2.5 后端自有 `Result` 协议

文件：

- `asign-backend/src/main/java/com/qj/common/result/Result.java`
- `asign-backend/src/main/java/com/qj/common/result/ResultGenerator.java`

`ResultGenerator.genFailResult` 仅返回 `ResultCode.FAIL(400)`，不设置 HTTP 状态。大量 Controller 捕获异常后返回这个对象，因此即使修复 `ApiResponseAdvice`，这些异常也不会经过异常处理器，仍然可能是 HTTP 200。

这条链路必须单独治理：

- 可预期的业务失败改为抛带类别的 `BizException`，或使用统一的 `ResponseEntity` 工具；
- 批量部分成功保留 `successList/failList`，但 `failList.reason` 必须是安全分类消息；
- 不在本阶段强制把所有旧 `Result` 替换成 `ApiResponse`，避免响应字段大面积破坏。

### 2.6 前端真实消费约束

文件：`asign-frontend/src/http/index.ts`

当前响应拦截器：

- 第 203-221 行：HTTP 200 且 `code === 0` 返回 `data`。
- 第 224-227 行：`code === 403` 弹出 message 并 reject。
- 第 236-260 行：只有 HTTP 200 响应体里的 `code === 406` 会触发刷新 Token 和请求重放。
- 第 263-264 行：其它业务码统一弹出 message。
- 第 270-283 行：HTTP 非 2xx 从 `error.response.data.message` 取消息；当前没有按 401/403/409/500 分类处理。
- 第 177-200 行：文件流接口如果 Content-Type 是 JSON，会读取 Blob 中的 message 并直接 `ElMessage.error`。
- `skipErrorMessage` 仅跳过拦截器 toast，不是安全过滤器。

前端还有绕开统一 `http` 实例的调用：

- `src/api/contractApi.ts:127` 直接使用外部 `axios.get`。
- `src/api/contractApi.ts:191-200` 和 `242-252` 直接使用 `axios.get` 下载文件。

因此前端迁移不能只修改 `src/http/index.ts`，还要检查直接 Axios 调用和文件下载失败分支。

前端直接展示后端错误字段的重点位置：

- `src/views/contract/List.vue`：`failList.reason`、任务 `errorMessage`。
- `src/views/contract/RouteCheck.vue`：任务详情和失败原因。
- `src/views/contract/component/MakeProgressDialog.vue`：`task.errorMessage`、明细 `reason`。
- 多个页面使用 `ElMessage.error(err?.message || ...)`。

这意味着服务端脱敏后，前端仍要避免把未知的底层字段当作可展示文本；应统一通过错误对象的安全 message。

### 2.7 前端测试基线

`asign-frontend/package.json` 当前只有 `dev`、`build`、`preview` 三个脚本，没有 `test` 脚本；项目代码中也未检索到 `*.test.*` 或 `*.spec.*` 文件。因此 Axios 错误协议、Token 刷新队列和 Blob 错误解析目前没有自动化回归保护。真实 HTTP 状态迁移会改变 Axios 的成功/失败分支，这部分测试必须先于或伴随前端兼容改造落地。

### 2.8 独立的凭据安全边界

`asign-backend/src/main/resources/application-dev.yml` 和 `application-prod.yml` 当前包含以明文常量配置的数据库、Redis、OSS/第三方访问凭据及私钥。本文不记录任何实际值。凭据入库不是 HTTP 异常处理本身，但 SQL/URL/配置泄漏会放大其影响，因此必须建立一条独立于异常改造的安全工作流：

- 将敏感值迁移到环境变量、云效变量组或配置中心，仓库只保留占位符；
- 对已经提交到仓库历史的访问密钥、密码和私钥执行轮换，不能只删除当前文件中的值；
- 根据第三方平台能力撤销旧凭据，并核对最近访问记录；
- 在提交钩子和 CI 中启用 secret scanning，禁止新增明文密钥；
- 日志上下文、traceId 和错误响应均不得包含配置对象的完整 `toString()`。

这项工作应单独授权、单独发布和审计，避免在异常治理提交中直接替换生产凭据。

## 3. 责任边界设计

```text
请求进入
  |
  +-- Security Firewall / Filter
  |     |-- RequestRejectedExceptionFilter -> 400 统一 JSON
  |     |-- JwtAuthenticationFilter         -> 401 统一 JSON
  |     `-- Spring Security EntryPoint      -> 401 统一 JSON
  |
  +-- tokenx HandlerInterceptor
  |     `-- 缺失/无效/过期 -> 401 统一 JSON（保留 code 兼容）
  |
  +-- Controller / Service
  |     |-- BizException -> 业务安全 message + 映射 HTTP 状态
  |     |-- ResponseStatusException -> 读取 status，消息经过安全策略
  |     |-- 参数异常 -> 400
  |     `-- 其它 Exception -> 日志完整堆栈 + 500 固定消息
  |
  +-- 文件流 / OnlyOffice 回调
  |     `-- 保持协议，直接写状态和安全 JSON/二进制
  |
  `-- 异步任务
        `-- 数据库只保存安全的用户可见摘要，详细异常只进日志
```

### 3.1 业务异常与系统异常判定

允许对外展示的业务异常示例：

- 手机号已注册；
- 验证码错误或过期；
- 合同不存在；
- 参数缺失或格式错误；
- 业务状态冲突；
- 用户无权执行当前业务。

禁止对外展示原消息的系统异常示例：

- `SQLException`、MyBatis、MySQL 驱动异常；
- `IOException`、`FileNotFoundException`、路径规范化失败；
- OSS/HTTP/第三方 SDK 原始错误；
- `NullPointerException`、反射、类加载和序列化异常；
- 包含连接地址、SQL、文件绝对路径、请求 URL 或堆栈的包装异常。

判断不应依赖“异常 message 看起来像不像安全文本”，而应由异常类型/显式字段决定：业务异常显式标记可暴露，系统异常默认不可暴露。

## 4. 统一错误协议

### 4.1 JSON 结构

第一阶段保留兼容字段：

```json
{
  "data": null,
  "message": "手机号已注册",
  "code": 416
}
```

可选增加不破坏旧客户端的字段：

```json
{
  "data": null,
  "message": "系统内部错误，请稍后重试",
  "code": 999,
  "traceId": "8f0c..."
}
```

`traceId` 只用于日志关联，不能包含 SQL、路径或异常类名。

### 4.2 HTTP 状态与业务码映射

| 场景 | HTTP 状态 | 业务码策略 | 是否展示业务 message |
|---|---:|---|---|
| Bean/请求参数校验 | 400 | 400 或兼容旧校验码 | 是，使用字段级安全提示 |
| 业务冲突，如手机号已注册 | 409 | 保留 416 | 是 |
| 未认证、Token 无效 | 401 | 401；Token 过期暂保留 406 | 是固定认证提示 |
| 无权限 | 403 | 403 | 是固定权限提示 |
| 资源不存在 | 404 | 404 | 是安全资源提示 |
| 业务状态冲突 | 409 | 保留 409 或旧业务码 | 是 |
| 系统/数据库/文件/第三方异常 | 500 | 999 或新的内部错误码 | 否，固定“系统内部错误，请稍后重试” |
| 方法不支持 | 405 | 405 | 固定提示 |
| 文件下载/回调失败 | 按接口协议 | 保持协议所需字段 | 只返回安全提示 |

关键原则：**业务码和 HTTP 状态分开保存。** `BizException(416, "手机号已注册")` 可以继续作为业务表达，但应明确映射到 HTTP 409，而不是 HTTP 416。

## 5. Starter 改造设计

### 5.1 `smart-core` 异常模型

新增框架无关的错误类别，例如 `ErrorType` 或 `ErrorCategory`，不要让核心模块依赖 Spring MVC：

```java
public enum ErrorType {
    BAD_REQUEST(400, true),
    UNAUTHORIZED(401, true),
    FORBIDDEN(403, true),
    NOT_FOUND(404, true),
    CONFLICT(409, true),
    SYSTEM_ERROR(500, false);
}
```

扩展 `BizException`：

- 保留现有 `(int code, String message)` 构造器；
- 增加 `(int code, String message, ErrorType type)`；
- 增加带 cause 的构造器；
- 增加 `exposeMessage` 或由 `ErrorType` 推导；
- 提供 `getHttpStatusCode()`，但不要在 `smart-core` 引入 `HttpStatus`。

旧构造器兼容规则：

- `400`、`401`、`403`、`404`、`409` 使用同名 HTTP 状态；
- `500`、`999` 使用 HTTP 500 且隐藏 message；
- `414-418` 默认按旧业务码归为 HTTP 400，逐步为登录/注册场景补充显式类别；
- 其它自定义业务码默认 HTTP 400，不能按数值范围直接当 HTTP 状态。

推荐写法：

```java
throw new BizException(416, "手机号已注册", ErrorType.CONFLICT);
```

系统异常写法：

```java
catch (IOException e) {
    log.error("读取合同文件失败, contractNo={}", contractNo, e);
    throw new BizException(
            999,
            "读取合同文件失败，请稍后重试",
            ErrorType.SYSTEM_ERROR,
            e
    );
}
```

### 5.2 `ApiResponseAdvice`

将异常处理方法改为返回 `ResponseEntity<ApiResponse<Object>>` 或通过 `ServerHttpResponse#setStatusCode` 设置状态。建议拆分处理器，避免一个 `Exception` 分支吞掉所有语义：

1. 参数类异常：`MethodArgumentNotValidException`、`BindException`、`MethodArgumentTypeMismatchException`、`MissingServletRequestParameterException`、`HttpMessageNotReadableException`、`ConstraintViolationException` -> 400。
2. `HttpRequestMethodNotSupportedException` -> 405。
3. `ResponseStatusException` -> 使用其 HTTP 状态；对 5xx 消息执行脱敏，不返回 cause。
4. `BizException` -> 根据显式 `ErrorType` 设置 HTTP 状态；系统类别隐藏消息。
5. `AccessDeniedException` -> 403。
6. `Exception` -> 记录完整堆栈，固定返回 500/999。

系统异常处理禁止出现：

```java
ApiResponse.error(999, e.getMessage())
```

必须保证：

- 日志只记录一次或由统一组件明确分层记录；
- response 已提交时不再尝试覆盖文件流；
- 不把 `ResponseStatusException` 的内部 cause 暴露给客户端；
- `message == null` 时也返回稳定的固定文本；
- 非 JSON 文件流接口不被强行包装。

### 5.3 `SecurityExceptionAdvice` 与自动配置

- 统一由 `ApiResponseAdvice` 或独立 `SecurityResponseWriter` 生成 JSON，避免重复定义。
- `WapperXAutoConfiguration` 继续使用 `@ConditionalOnMissingBean`，允许业务项目覆盖策略。
- Starter 不直接接管 Spring Security Filter 的 `AuthenticationEntryPoint`，但提供可复用的响应写入工具；业务项目负责把它接入 SecurityConfig。
- 配置项建议增加：`expose-system-message=false`（默认 false）、`include-trace-id=true`、`log-system-exception=true`。

### 5.4 `tokenx` 改造

`TokenInterceptor` 应抛出带显式类别的异常：

- 缺少 Token -> code 401 / HTTP 401；
- Token 无效 -> code 401 / HTTP 401；
- Token 过期 -> code 406 / HTTP 401；前端保留刷新逻辑；
- key 未配置 -> 系统启动配置错误或 HTTP 500，不能返回配置内容。

Interceptor 层无法保证所有容器路径都进入 `@RestControllerAdvice`，因此需要测试真实 MockMvc/嵌入容器行为，必要时在 `HandlerInterceptor` 外层增加统一异常写入 Filter。

## 6. 后端改造设计

### 6.1 第一批：立即阻断系统异常泄漏

优先处理 31 个存在出站/持久化 `getMessage()` 的文件，顺序如下：

1. `ASignService`、`ASignTaskService`、`ASignTaskExecutorService`、`ContractMakeTaskService`。
2. `OnlyOfficeService`、`ContractController`、`ASignCallbackController`、`UploadController`。
3. `CompanyBankController`、`CompanyDailyStatusController`、`CompanyMonthlyTargetController`、`CompanyQualificationController`。
4. `OvernightLogController`、`OvernightSummaryController`、`ProductMonthController`、`CompanyBusinessController`。
5. `TransferRuleController` 及导入、对账、路由服务。

统一模式：

```java
catch (BizException e) {
    throw e;
} catch (Exception e) {
    log.error("业务动作失败, businessId={}", businessId, e);
    throw new BizException(999, "操作失败，请稍后重试", ErrorType.SYSTEM_ERROR, e);
}
```

不要把所有异常无脑改成 `BizException`：如果当前方法是批量导入，应该记录完整异常并把安全分类消息写入行错误；如果是异步任务，则写入安全任务摘要。

### 6.2 第二批：治理 `Result`/Map 失败返回

`ResultGenerator.genFailResult` 和手写 Map 不会进入异常 Advice。按接口风险分层：

- 参数、权限、资源不存在：改为抛显式 `BizException`，由统一 Advice 设置 HTTP 状态。
- 批量处理：保留 `successList/failList/errors` 字段，但 `reason/errorMessage` 只允许安全模板，例如“文件格式错误”“文件读取失败”“数据库保存失败，请联系管理员”。
- `ExcelReadResult.ExcelErrorInfo` 的响应 DTO 中移除 `Exception` 字段；如果短期内因内部诊断代码无法移除，至少对字段/getter 使用 `@JsonIgnore`，并保证异常对象只传给日志方法。不能只清洗 `errorMessage` 而继续序列化 `exception`。
- 导出接口：`sendError` 的 message 改为固定提示，完整异常写日志。
- 回调接口：遵守第三方协议，失败字段保留协议要求的 `error=1`，message 仅返回“处理失败”或协议允许的安全文本。

### 6.3 第三批：异步任务数据治理

异步任务不是 HTTP 异常的延伸，错误被写入数据库后会长期可见。建议：

- `errorMessage` 只保存安全的用户可见摘要；
- `detailsJson` 中 `reason` 只保存分类码和安全 message；
- 完整异常写日志，带 `taskNo`、业务 ID 和 traceId；
- 可以增加 `errorCode`、`errorCategory`、`traceId` 字段，而不是把堆栈塞进 JSON；
- 对历史任务不强制回写原始数据，前端展示层先对旧字段做安全过滤，后续通过任务重跑或数据清洗处理历史记录。

推荐任务结构：

```json
{
  "success": false,
  "errorCode": "FILE_READ_FAILED",
  "reason": "文件读取失败，请稍后重试",
  "traceId": "8f0c..."
}
```

### 6.4 第四批：统一双认证链路

当前 `tokenx` 和 `JwtAuthenticationFilter` 同时校验 Token，且 `/api/asign/**` 的放行规则不同。建议按以下顺序收敛：

1. 先记录两套链路的接口覆盖和线上调用量。
2. 确定唯一认证职责：建议由 Spring Security Filter 建立 `SecurityContext`，`tokenx` 只负责兼容 `UserContext` 或最终下线。
3. 过渡期保留两套，但两者必须使用同一个错误 JSON 写入工具、同一套 HTTP 状态。
4. `SecurityConfig` 配置 `AuthenticationEntryPoint`（401）和 `AccessDeniedHandler`（403）。
5. 清理 `/api/asign/**` 的隐式放行，OnlyOffice/第三方回调改为精确白名单 + HMAC/JWT 校验，不使用整个前缀放行。
6. 统一请求头读取策略，兼容 `Token`、`token`、`Authorization: Bearer`，明确优先级并写测试。

### 6.5 注解与凭据治理

- `@NoWapperX` 只允许出现在 Controller 类或 Controller 方法，清理 `TransferRuleService` 中 5 处无效使用，并增加 ArchUnit 或静态扫描规则。
- 凭据外置和轮换作为独立安全变更实施，不与 HTTP 协议开关绑定；异常治理不能等待凭据迁移才开始，凭据迁移也不能以“响应已脱敏”为由延后。
- 配置加载失败时只记录配置项名称和来源，不记录配置值；对外统一返回系统错误。

## 7. 前端改造设计

### 7.1 Axios 统一错误对象

在 `src/http/index.ts` 中引入统一 `HttpError`，至少包含：

```ts
type HttpError = Error & {
  status?: number
  code?: number | string
  responseData?: unknown
  companySimilarityHandled?: boolean
}
```

处理优先级：

1. 先读取真实 HTTP `status`。
2. 再读取响应体 `code`。
3. HTTP 401 + code 406：刷新 Token 并重放一次，防止无限重试。
4. HTTP 401 其它情况：清空登录态并跳转登录页。
5. HTTP 403：展示“无权限访问”或后端安全 message。
6. HTTP 400/409：展示业务校验/冲突 message。
7. HTTP 500：只展示后端固定安全 message；缺失时使用“系统内部错误，请稍后重试”。

### 7.2 兼容旧协议

过渡期间前端同时兼容：

- HTTP 200 + `code=406`；
- HTTP 401 + `code=406`；
- HTTP 200 + 旧业务码；
- HTTP 4xx/5xx + `ApiResponse`；
- Spring 默认错误体（仅作为降级，不能继续依赖）。

待后端稳定发布并完成监控观察后，删除“HTTP 200 错误”的兼容分支，防止旧协议长期存在。

### 7.3 文件流与异步任务

- Blob/ArrayBuffer 错误 JSON 继续解析，但按 HTTP 状态分类，不直接信任任意 `message`。
- 任务 `errorMessage`、`detailsJson.reason` 只展示后端已经脱敏的字段；前端增加最后一道兜底：检测 SQL 关键字、绝对路径、`jdbc:`、`http://`/`https://`、堆栈格式后替换为通用提示。
- 直接使用 Axios 的下载接口应迁回统一 HTTP 封装，或至少共享同一错误解析函数。
- 不在前端通过正则“清洗 SQL”来替代后端治理；前端过滤只是防御性兜底。

## 8. 测试设计

### 8.1 Starter 单元/MockMvc 测试

新增测试覆盖：

| 测试 | 预期 |
|---|---|
| `BizException(416, "手机号已注册", CONFLICT)` | HTTP 409，body code=416，message 保留 |
| `BizException(500, 原始 SQL, SYSTEM_ERROR)` | HTTP 500，body 不包含 SQL |
| 普通 `RuntimeException("C:\\secret\\file")` | HTTP 500，body 不包含路径 |
| `MethodArgumentNotValidException` | HTTP 400，字段提示可展示 |
| 缺少请求参数 | HTTP 400 |
| 类型转换失败 | HTTP 400 |
| `ResponseStatusException(404, ...)` | HTTP 404，消息按安全策略处理 |
| `AccessDeniedException` | HTTP 403，统一 JSON |
| 方法不支持 | HTTP 405 |
| 文件流正常响应 | 不被 JSON 包装 |
| 文件流已提交后异常 | 不重复写响应，日志保留异常 |

### 8.2 `asign-backend` 集成测试

当前后端测试以服务、Mapper 和 `@SpringBootTest` 为主，没有统一异常 MockMvc 测试。应新增最小 Web 测试应用或在现有 Spring Boot 测试中增加：

- `/api/user/register` 已注册手机号：HTTP 409 + code 416；
- `/api/geo/lookup` 缺少 location：HTTP 400；
- `/api/geo/lookup` 下游异常：HTTP 503 或约定状态，不能出现原始 URL/cause；
- `/api/companies` 无 Token：HTTP 401；
- `/api/companies` 无权限：HTTP 403；
- `/api/asign/confirmPending` 缺 Token：HTTP 401 + code 401（过渡期兼容旧 code 403）；
- 合同文件不存在、非法路径：HTTP 404/400，响应不含服务器绝对路径；
- 模拟 SQL 异常：HTTP 500，响应不含 SQL。
- 序列化 `ExcelReadResult.ExcelErrorInfo`：JSON 不含 `exception`、`cause`、`stackTrace`，只包含行号、列名和安全错误提示。

### 8.3 `asign-frontend` 协议测试

先引入与现有 Vite/Vue 版本匹配的测试运行器，并增加 `test` 脚本。至少覆盖：

- HTTP 200 + code 0：返回业务 data；
- HTTP 200 + code 406 与 HTTP 401 + code 406：都只触发一次 Token 刷新，并正确重放等待队列；
- 刷新失败：队列全部 reject、清理登录态且不循环刷新；
- HTTP 400/409：展示后端安全业务 message；
- HTTP 403：不触发刷新，展示权限提示；
- HTTP 500：忽略未知底层 message，使用固定兜底提示；
- Blob/ArrayBuffer 中的 JSON 错误：能读取统一协议，但不展示 SQL、路径、URL 或堆栈；
- 直接 Axios 下载迁移后与统一 `http` 实例使用同一个错误解析器。

### 8.4 静态门禁

在 CI 中加入扫描，至少阻止新增以下模式（允许日志行，但需人工审查）：

- `throw new BizException(500, ... + e.getMessage())`；
- `genFailResult(e.getMessage())`；
- `response.sendError(..., e.getMessage())`；
- `result.put("error", e.getMessage())`；
- `fail.put("reason", e.getMessage())`；
- `task.setErrorMessage(e.getMessage())`；
- `detailsJson`/`ExcelErrorInfo.errorMessage` 直接使用底层异常消息。

静态扫描不能区分业务安全 message 和系统 message，最终以人工审核 + 测试断言为准。

## 9. 发布顺序与回滚

### 阶段 0：基线

- 固化当前 API 响应样本、前端 Token 刷新行为、文件下载错误行为。
- 记录当前错误码分布和 4xx/5xx 监控基线。
- 只记录敏感配置的文件位置、类型和负责人，不复制实际值；建立待轮换凭据清单。
- 不修改协议。

### 阶段 1：Starter 安全修复

- 发布 `smart-core` 新版本：新增错误类别、cause 和兼容构造器。
- 发布 `wapperx` 新版本：设置 HTTP 状态、系统异常脱敏、统一参数异常。
- 发布 `tokenx` 新版本：显式认证类别和可复用响应工具。
- `asign-backend` 只升级依赖并增加集成测试。

**回滚点：** 保留旧 Starter 版本；配置开关控制是否启用新状态码策略，但系统异常脱敏不提供回滚到泄漏行为的开关。

### 阶段 2：认证与安全入口统一

- 修改 `JwtAuthenticationFilter` 的 `SC_OK`。
- 配置 Security EntryPoint/DeniedHandler。
- 精确整理 Token 白名单。
- 前端同时支持旧/新协议。

### 阶段 3：后端高风险泄漏清理

- 先改同步接口和文件接口，再改批量导入，最后改异步任务持久化。
- 每批提交独立，便于回滚和核对响应兼容性。

### 阶段 4：前端协议收敛

- 所有请求迁移到统一 HTTP 封装。
- 删除直接 Axios 的特殊错误分支。
- 删除 HTTP 200 错误长期兼容逻辑。

### 阶段 5：门禁与监控

- 启用静态扫描门禁。
- 启用仓库 secret scanning；在敏感配置外置后轮换已入库的密码、AccessKey 和私钥，并验证旧凭据失效。
- 监控 4xx/5xx、业务错误码、Token 刷新失败和系统异常 traceId。
- 定期抽查生产响应中是否包含 SQL、路径和第三方 URL。

## 10. 验收标准

必须全部满足：

1. 任意未捕获系统异常的 HTTP 状态不再是 200。
2. 参数、认证、权限、资源不存在和业务冲突的 HTTP 状态符合协议表。
3. `手机号已注册` 等业务错误仍能被前端识别，但业务码和 HTTP 状态分离。
4. 响应体、文件下载错误 JSON、批量明细、异步任务查询结果和 OnlyOffice 回调错误中均不出现 SQL、绝对路径、数据库/OSS 连接信息和堆栈。
5. 日志包含完整 cause、请求路径、业务标识和 traceId。
6. Token 过期刷新只执行一次，请求队列不会死锁或无限重放。
7. Spring Security 默认错误 JSON 不再与 Starter JSON 并存。
8. 文件流和 OnlyOffice 原始协议不被 `wapperx` 误包装。
9. Starter、后端和前端构建/测试通过；新增 MockMvc 和协议兼容测试通过。
10. 新增泄漏模式无法通过 CI 静态检查。
11. `ExcelErrorInfo` 等出站 DTO 不再序列化 `Exception`、cause 或 stackTrace。
12. 仓库当前版本不含明文凭据，已暴露凭据完成轮换且旧值失效，CI 能拦截新增密钥。

## 11. 关键决策摘要

- `throw new BizException(416, "手机号已注册")` 本身是合理的业务表达；不合理的是把 416 当 HTTP 状态，或让系统把所有异常 message 原样返回。
- `log.error("... {}", id, e)` 是保留完整堆栈的标准写法；它必须与“对外固定安全提示”成对出现。
- 只修 `ApiResponseAdvice` 不能解决 Controller/Service 主动构造的 `Result`、批量明细、异步任务和直接写流响应。
- 只改后端状态码不能解决前端仍只识别 HTTP 200 下的 `code=406`；前后端必须同批次设计兼容策略。
- 业务码不做数值范围映射；HTTP 状态必须由显式错误类别决定。
