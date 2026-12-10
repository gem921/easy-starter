# IP 查询、Excel 和监控接入指南

三个模块可以单独使用。当前构建和测试基线是 JDK 8 与 Spring Boot 2.3.12。先在 `wbs-root` 执行 `mvn clean install`，再在使用方的 POM 中选择需要的依赖。

```xml
<dependencies>
    <dependency>
        <groupId>cn.bs</groupId>
        <artifactId>ipx-spring-boot-starter</artifactId>
        <version>0.0.2-SNAPSHOT</version>
    </dependency>
    <dependency>
        <groupId>cn.bs</groupId>
        <artifactId>excelx-spring-boot-starter</artifactId>
        <version>0.0.2-SNAPSHOT</version>
    </dependency>
    <dependency>
        <groupId>cn.bs</groupId>
        <artifactId>monitorx-spring-boot-starter</artifactId>
        <version>0.0.2-SNAPSHOT</version>
    </dependency>
</dependencies>
```

## IP 查询

在部署环境准备 MaxMind City 或 Country 格式的 `.mmdb` 文件。配置 `database-path` 后注入 `cn.smart.ipx.api.IpLocationService`。查询在本地执行，替换数据文件后重启应用。`lookup` 接收 IPv4 或 IPv6 地址，名称优先返回中文，缺少中文时读取英文。未命中时返回 `Optional.empty()`，地址格式错误时抛出 `IllegalArgumentException`。City 文件可提供城市、行政区、邮编和经纬度，字段可用性以数据文件为准。

```yaml
cn:
  smart:
    ipx:
      database-path: /data/ip/GeoLite2-City.mmdb
      trusted-proxies:
        - 10.10.0.15/32
        - fd00:100::10/128
```

```java
Optional<IpLocation> location = ipLocationService.lookup("8.8.8.8");
```

应用也可以提供 `IpLocationProvider` Bean，由它处理查询，此时无需设置 `database-path`。只获取客户端 IP 时，Servlet 应用可直接注入 `cn.smart.ipx.web.ClientIpResolver`，调用 `resolve(request)`。默认读取连接对端地址。设置 `trusted-proxies` 后，从连接对端开始向左检查 `X-Forwarded-For`，返回遇到的第一个非可信地址。填写实际代理的地址或 CIDR，并确保应用拿到的 `remoteAddr` 是代理检查所依据的连接对端。如果容器已经重写 `remoteAddr`，使用容器自身的可信代理配置。

设置 `cn.smart.ipx.enable=false` 可关闭模块的自动配置。

## Excel

引入依赖后可注入 `cn.smart.excelx.api.ExcelXService`。DTO 使用 `cn.smart.excelx.annotation.ExcelColumn` 标记读写列，导入 DTO 还需无参构造方法。

```java
public class ProductRow {

    @ExcelColumn(name = "商品编号", index = 0, required = true)
    private String code;

    @ExcelColumn(name = "商品名称", index = 1, required = true)
    private String name;

    @ExcelColumn(name = "上架日期", index = 2, dateFormat = "yyyy-MM-dd")
    private LocalDate listedOn;
}
```

```java
ExcelImportReport<ProductRow> report = excelXService.read(inputStream, ProductRow.class);
List<ProductRow> validRows = report.getRows();
List<ExcelRowError> errors = report.getErrors();

excelXService.writeTo(validRows, ProductRow.class, "商品", outputStream);
excelXService.writeTemplateTo(ProductRow.class, "商品", templateOutputStream);
```

导入默认读取第一个工作表，可传入工作表名称。第一行作为表头，导入按表头名称匹配，`index` 决定导出和模板列的位置。错误包含 Excel 行号、列名和提示。必填列缺失或同一列名重复时，整次读取会报错。公式单元格读取文件中已有的计算结果。数字编号建议用 `String` 保留前导零，`BigDecimal`、`BigInteger` 和超过 15 位的 `long` 以文本写入以保留精度。

应用有 `javax.validation.Validator` Bean 时可校验 DTO 约束，例如通过 `spring-boot-starter-validation` 提供。特殊字段类型可注册 `ExcelCellConverter` Bean。批次接口 `readInBatches(inputStream, ProductRow.class, 500, batchConsumer)` 会把通过校验的行分批交给回调，返回错误列表。工作簿由 POI 在内存中读取，批次只减少待处理 DTO 的积累。回调可能在读到后续错误前执行，需要整份文件通过后再写入数据库时，使用 `read` 并先检查 `hasErrors()`。

Servlet 应用可注入 `cn.smart.excelx.web.ExcelWebDownloadService`，在自己的下载接口里调用 `download(response, rows, ProductRow.class, "商品", "商品")` 或 `downloadTemplate(response, ProductRow.class, "商品模板", "商品")`。下载接口返回 `void` 并传入 `HttpServletResponse`，文件写入响应流。设置 `cn.smart.excelx.enable=false` 可关闭自动配置。

## 监控

```yaml
spring:
  application:
    name: inventory-service
cn:
  smart:
    monitorx:
      enable: true
      environment: production
```

启用后可注入 `cn.smart.monitorx.api.MonitorXMetrics`，计数示例为 `monitorXMetrics.increment("inventory.restock", "channel", "system")`。`cn.smart.monitorx.annotation.MonitorX` 可统计 Spring Bean 方法的调用次数与耗时。

```java
@MonitorX(value = "inventory.restock.duration", description = "补货耗时")
public void restock() {
    // 执行补货逻辑。
}
```

计时指标通过 `outcome=success` 或 `outcome=error` 标识结果。`application` 标签默认取 `spring.application.name`，可用 `cn.smart.monitorx.application-name` 覆盖。`common-tags` 可为该模块生成的指标增加标签。注解通过 Spring AOP 生效，适用于由其他 Bean 调用的同步方法。指标标签应使用值域有限的字段，例如业务类型或渠道。

应用已有 `MeterRegistry` 时复用该实例，否则创建本地 registry。需要 HTTP 指标端点时，由应用引入 `spring-boot-starter-actuator` 并配置 `management.endpoints.web.exposure.include`。接入 Prometheus 时，应用还需使用其 Micrometer registry。

已有 OpenTelemetry SDK 或 Java Agent 的应用可设置 `cn.smart.monitorx.tracing-enabled=true`。应用类路径需提供 `opentelemetry-api`。模块优先读取应用中的 `OpenTelemetry` Bean，也支持已注册的全局实例。注解调用会创建业务 Span，有效链路在当前调用期间写入 MDC 的 `trace_id`、`span_id`。日志格式可加入 `%X{trace_id}` 和 `%X{span_id}`，Span 由应用的 OpenTelemetry 配置导出。
