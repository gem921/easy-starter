# Easy Starter 统一响应与异常处理使用规约

## 1. 文档说明

本文面向接入 Easy Starter 的 Spring Boot 项目，规定统一响应、业务异常、HTTP 状态、认证失败、Feign 调用和前端消费方式。

本文以“统一异常能力已经完成改造并正式发布”的版本为前提。接入时请把示例中的 `${easy-starter.version}` 替换为制品仓库中实际发布的稳定版本，并以该版本发布说明中的公开 API 为准。不要在生产环境依赖内容可变的 SNAPSHOT。

适用技术栈：

- Spring Boot Servlet/Web MVC；
- Java 8 及以上；
- 可选 Spring Security；
- 可选 Spring Cloud OpenFeign；
- 任意能够读取 HTTP 状态和 JSON 的前端或客户端。

## 2. 能力边界

统一异常能力由以下模块组成：

| 模块 | 职责 | 是否必需 |
|---|---|---|
| `smart-core` | `ApiResponse`、`BizException`、`ErrorType` | 由其它 Starter 传递引入 |
| `wapperx-spring-boot-starter` | 正常响应包装、MVC 异常转换、HTTP 状态映射 | 是 |
| `tokenx-spring-boot-starter` | Token 校验和认证异常 | 按需 |
| `common-feign-spring-boot-starter` | Feign 成功解包和非 2xx 错误解析 | 按需 |

Starter 负责提供一致的协议基础设施。业务项目仍然负责定义业务码、判断业务失败、配置安全白名单，以及处理文件流、异步任务和第三方回调的专用协议。

本规约使用的公开 Java API 为：

```java
cn.smart.core.dto.ApiResponse
cn.smart.core.exception.BizException
cn.smart.core.exception.ErrorType
cn.smart.wapperx.http.SecurityResponseWriter
```

其中 `smart-core` 不依赖 Spring；`SecurityResponseWriter` 由 `wapperx` 自动配置为 Spring Bean，供 Filter 和 Spring Security 使用。正式版本若调整这些公开类型，必须按语义化版本规则发布并同步迁移说明。

## 3. 引入依赖

### 3.1 Web 项目

```xml
<dependency>
    <groupId>cn.bs</groupId>
    <artifactId>wapperx-spring-boot-starter</artifactId>
    <version>${easy-starter.version}</version>
</dependency>
```

`wapperx-spring-boot-starter` 已依赖 `smart-core`，业务项目通常不需要重复声明 `smart-core`。

### 3.2 Token 校验

```xml
<dependency>
    <groupId>cn.bs</groupId>
    <artifactId>tokenx-spring-boot-starter</artifactId>
    <version>${easy-starter.version}</version>
</dependency>
```

### 3.3 OpenFeign 调用方

```xml
<dependency>
    <groupId>cn.bs</groupId>
    <artifactId>common-feign-spring-boot-starter</artifactId>
    <version>${easy-starter.version}</version>
</dependency>
```

所有 Easy Starter 模块必须使用同一个版本，禁止混用不同版本的 `smart-core`、`wapperx`、`tokenx` 和 Feign Starter。

## 4. 基础配置

```yaml
cn:
  smart:
    wapperx:
      enable: true
      expose-system-message: false
      include-trace-id: true
      log-system-exception: true
```

生产环境规约：

- `expose-system-message` 必须为 `false`；
- `include-trace-id` 建议为 `true`；
- 不允许通过配置开启 SQL、路径、堆栈或第三方原始错误展示；
- 配置项使用全小写 `wapperx`，不再使用历史大小写变体。

启用 Token 校验时：

```yaml
cn:
  smart:
    tokenx:
      enable: true
      key: ${TOKENX_KEY}
      header-name: token
      authorization-header-name: Authorization
      bearer-prefix: "Bearer "
      path-patterns: /api/**
      exclude-path-patterns: /api/auth/login,/api/auth/refresh,/actuator/health
```

Token 密钥必须通过环境变量或配置中心注入，不得提交到代码仓库。白名单必须精确到实际公开接口，禁止为了省事放行整个业务前缀。

## 5. 统一响应协议

### 5.1 成功响应

Controller 可以直接返回业务数据：

```java
@GetMapping("/users/{id}")
public UserDetail getUser(@PathVariable Long id) {
    return userService.getUser(id);
}
```

Starter 统一包装为：

```json
{
  "code": 0,
  "message": "成功",
  "data": {
    "id": 1,
    "name": "Alice"
  }
}
```

成功请求通常使用 HTTP 200；创建资源、无响应体等场景可以按 REST 语义使用 201、204。

### 5.2 失败响应

```json
{
  "code": 10001,
  "message": "用户名已被占用",
  "data": null,
  "traceId": "4f2c1a..."
}
```

字段含义：

| 字段 | 含义 | 客户端用途 |
|---|---|---|
| `code` | 稳定的业务错误码 | 精细业务分支、国际化映射 |
| `message` | 可安全展示的提示 | 页面提示或调用方日志 |
| `data` | 成功数据或约定的错误附加数据 | 默认失败时为 null |
| `traceId` | 服务端日志关联标识 | 报障定位，不参与业务判断 |

客户端必须先判断 HTTP 状态，再判断业务码。不得只通过 `code` 推断请求在网络和网关层是否成功。

## 6. HTTP 状态与错误分类

| `ErrorType` | HTTP 状态 | 典型场景 | message 策略 |
|---|---:|---|---|
| `BAD_REQUEST` | 400 | 参数缺失、格式错误、业务前置条件不满足 | 可展示安全提示 |
| `UNAUTHORIZED` | 401 | 未登录、Token 缺失/无效/过期 | 固定认证提示 |
| `FORBIDDEN` | 403 | 已认证但无操作权限 | 固定权限提示 |
| `NOT_FOUND` | 404 | 用户可查询的资源不存在 | 可展示安全提示 |
| `CONFLICT` | 409 | 唯一键业务冲突、状态冲突、重复提交 | 可展示安全提示 |
| `SYSTEM_ERROR` | 500 | 数据库、文件、网络、第三方 SDK、程序缺陷 | 固定系统提示 |

业务码和 HTTP 状态必须分开定义。业务码可以是 10001，HTTP 状态仍然可以是 409；业务码的数值不应直接转换成 HTTP 状态。

不建议将 422、429、502、503 等全部压缩为 400/500。如果业务确实需要这些标准语义，应先在 Starter 的错误分类中正式扩展并补充契约测试。

## 7. 后端编码规约

### 7.1 可预期业务失败

```java
if (userRepository.existsByUsername(username)) {
    throw new BizException(
            10001,
            "用户名已被占用",
            ErrorType.CONFLICT
    );
}
```

要求：

- `code` 在服务内保持稳定并有文档；
- `message` 是可以直接展示给用户的安全文本；
- `ErrorType` 显式表达 HTTP 语义；
- 不使用 HTTP 状态数字充当所有业务码。

### 7.2 资源不存在

```java
Order order = orderRepository.findById(orderId)
        .orElseThrow(() -> new BizException(
                20001,
                "订单不存在",
                ErrorType.NOT_FOUND
        ));
```

只有用户有权知道该资源是否存在时才返回明确提示。涉及账号枚举、越权探测等场景，应返回统一安全信息。

### 7.3 系统异常

系统异常应保留 cause 和必要业务上下文，由 Starter 返回 HTTP 500 和固定安全提示：

```java
try {
    storageClient.upload(file);
} catch (StorageException exception) {
    log.error("上传文件失败, objectId={}", objectId, exception);
    throw new BizException(
            90001,
            "文件上传失败，请稍后重试",
            ErrorType.SYSTEM_ERROR,
            exception
    );
}
```

仅在需要增加业务上下文、转换错误分类或执行补偿时捕获异常。无法增加信息的异常可以直接向上抛，由 Starter 的兜底处理器记录并转换。

### 7.4 参数校验

优先使用 Bean Validation：

```java
public class CreateUserRequest {
    @NotBlank(message = "用户名不能为空")
    private String username;
}

@PostMapping("/users")
public UserDetail create(@Valid @RequestBody CreateUserRequest request) {
    return userService.create(request);
}
```

校验失败由 Starter 返回 HTTP 400。校验消息不得包含数据库字段名、Java 类名或内部实现细节。

### 7.5 不要重复包装

普通 Controller 不需要手工返回 `ApiResponse.success(...)`：

```java
// 推荐
return userService.getUser(id);

// 除非接口明确需要自行控制协议，否则不推荐
return ApiResponse.success(userService.getUser(id));
```

Starter 能识别已包装的 `ApiResponse`，但全项目应选择一种一致写法，避免一部分接口返回业务对象、一部分接口手工包装。

### 7.6 `@NoWapperX` 的使用范围

`@NoWapperX` 只用于不应套用统一 JSON 的 Controller 类或 Controller 方法，例如文件下载、流式响应和第三方固定格式回调。

```java
@NoWapperX
@GetMapping("/files/{id}")
public ResponseEntity<Resource> download(@PathVariable Long id) {
    return fileService.download(id);
}
```

禁止把 `@NoWapperX` 标在 Service、Mapper 或普通工具方法上。该注解只关闭正常返回值包装，不关闭异常处理，也不代表响应内容已经安全。

### 7.7 批量处理和部分成功

批量导入允许返回“部分成功”业务结果：

```json
{
  "successCount": 8,
  "failureCount": 2,
  "errors": [
    {"row": 3, "code": "INVALID_DATE", "message": "日期格式不正确"}
  ]
}
```

这类结果通常仍是 HTTP 200，因为服务器成功执行了批处理并返回完整结果。只有整个请求无法解析、未认证或系统执行失败时才使用 4xx/5xx。

错误 DTO 禁止包含 `Exception`、cause、stackTrace、SQL 或服务器路径。完整异常只进入服务端日志。

### 7.8 异步任务

异步任务失败已脱离原 HTTP 请求，数据库建议只保存：

```json
{
  "status": "FAILED",
  "errorCode": "FILE_PROCESS_FAILED",
  "message": "文件处理失败，请稍后重试",
  "traceId": "4f2c1a..."
}
```

禁止把异常对象或堆栈序列化到任务表、消息队列或任务查询接口。

## 8. Spring Security 接入规约

Spring Security 的认证失败发生在 MVC Controller 之前，普通 `@RestControllerAdvice` 不能覆盖所有场景。项目必须让以下入口使用 Starter 提供的统一安全响应写入器：

- `AuthenticationEntryPoint`：HTTP 401；
- `AccessDeniedHandler`：HTTP 403；
- 自定义 JWT/API Key Filter：按 401/403 写入；
- `RequestRejectedException` 等安全防火墙异常：按对应 4xx 写入。

同一个请求只能有一套认证主链路。不要同时让多个 Filter/Interceptor 重复校验同一 Token 并分别返回不同 JSON。

Spring Boot 2.x / Spring Security 5 接入示例：

```java
@Configuration
@EnableWebSecurity
public class SecurityConfig extends WebSecurityConfigurerAdapter {
    private final SecurityResponseWriter responseWriter;

    public SecurityConfig(SecurityResponseWriter responseWriter) {
        this.responseWriter = responseWriter;
    }

    @Override
    protected void configure(HttpSecurity http) throws Exception {
        http.exceptionHandling()
                .authenticationEntryPoint((request, response, exception) ->
                        responseWriter.write(
                                response,
                                ErrorType.UNAUTHORIZED,
                                40100,
                                "请先登录"
                        ))
                .accessDeniedHandler((request, response, exception) ->
                        responseWriter.write(
                                response,
                                ErrorType.FORBIDDEN,
                                40300,
                                "无权限执行该操作"
                        ));
    }
}
```

自定义认证 Filter 也必须注入同一个 `SecurityResponseWriter`。写出错误后应立即结束 Filter 链，已经提交的 response 不得再次写入。

Token 过期建议使用：

```json
HTTP/1.1 401 Unauthorized
{
  "code": 40101,
  "message": "登录状态已过期",
  "data": null
}
```

前端通过 HTTP 401 + 明确的 Token 过期业务码决定是否刷新。Token 缺失、签名无效等其它 401 不应无限尝试刷新。

## 9. Feign 接入规约

引入 `common-feign-spring-boot-starter` 后：

- HTTP 2xx + `code == 0`：自动解包 `data`；
- HTTP 2xx + 非零 `code`：作为业务协议异常处理，用于兼容旧服务；
- HTTP 4xx/5xx + 统一错误体：由 ErrorDecoder 解析为可识别的下游调用异常；
- 普通 JSON、数组、文本、文件：交给 Spring Cloud 默认解码器；
- 下游 5xx：不得把下游 SQL、路径或堆栈继续传给本服务客户端。

```java
@FeignClient(name = "user-service")
public interface UserClient {
    @GetMapping("/users/{id}")
    UserDetail getUser(@PathVariable("id") Long id);
}
```

调用方必须根据业务幂等性配置重试。400、401、403、404、409 默认不应自动重试；连接超时、503 等是否重试由具体业务决定。

## 10. 前端和客户端规约

### 10.1 判断顺序

1. 读取 HTTP 状态；
2. 读取响应体 `code`；
3. 401：仅在业务码表示 Token 过期时刷新一次；
4. 403：展示无权限提示；
5. 400/404/409：展示后端提供的安全业务消息；
6. 500：展示固定系统提示，并允许用户提供 traceId 报障；
7. 网络错误和超时：使用客户端自己的网络提示。

### 10.2 Axios 示例

```ts
api.interceptors.response.use(
  response => response.data?.code === 0
    ? response.data.data
    : Promise.reject(toApiError(response.status, response.data)),
  error => {
    const status = error.response?.status
    const body = error.response?.data
    return Promise.reject(toApiError(status, body))
  }
)
```

生产实现还需要处理 Token 单次刷新队列、刷新失败退出登录、Blob 中的 JSON 错误，以及防止请求无限重放。

禁止在每个页面各写一套 Axios 错误处理，也不要仅以 `response.status === 200` 判断业务成功。

## 11. 错误码管理

每个服务应维护错误码表，至少包含：

| 字段 | 示例 |
|---|---|
| code | 10001 |
| 名称 | USERNAME_CONFLICT |
| HTTP 状态 | 409 |
| 默认消息 | 用户名已被占用 |
| 使用场景 | 用户注册、修改用户名 |
| 是否可重试 | 否 |

规约：

- `0` 只表示成功；
- 错误码发布后不得改变原语义；
- 不同含义不得复用同一个错误码；
- HTTP 状态不占用业务码分段；
- 前端业务分支依赖 code，不依赖中文 message；
- message 可以国际化，code 必须稳定。

## 12. 日志和可观测性

系统异常日志至少包含：

- traceId；
- 请求方法和路径；
- 必要的业务 ID；
- 完整异常 cause 和堆栈；
- 当前服务名和环境。

日志不得记录 Token、密码、私钥、完整身份证号、银行卡号或未脱敏个人信息。不要为了排查异常直接打印完整请求对象、配置对象或第三方响应对象。

网关和监控应分别统计 HTTP 4xx、HTTP 5xx、业务码和下游依赖错误，不能再使用“HTTP 200 比例”代替成功率。

## 13. 接入验收清单

项目上线前必须验证：

- 正常 Controller 返回值只包装一次；
- 参数错误返回 HTTP 400；
- 未认证返回 HTTP 401；
- 无权限返回 HTTP 403；
- 资源不存在返回 HTTP 404；
- 业务冲突返回 HTTP 409，同时保留业务码；
- 未捕获异常返回 HTTP 500、固定消息和 traceId；
- 系统错误响应不包含 SQL、路径、URL、类名、cause 或 stackTrace；
- 文件下载和流式响应没有被 JSON 包装；
- Spring Security 与 MVC 使用同一种错误结构；
- Token 刷新最多执行一次且失败队列能够结束；
- Feign 能处理 2xx 成功响应和非 2xx 统一错误；
- 批量明细和异步任务不序列化异常对象；
- 自动化测试覆盖主要 HTTP 状态和客户端协议分支。

完成以上检查后，项目才视为符合 Easy Starter 统一响应与异常处理规约。
