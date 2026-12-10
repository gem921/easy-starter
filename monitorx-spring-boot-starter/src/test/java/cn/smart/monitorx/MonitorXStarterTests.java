package cn.smart.monitorx;

import cn.smart.monitorx.annotation.MonitorX;
import cn.smart.monitorx.api.MonitorXMetrics;
import cn.smart.monitorx.autoconfigure.MonitorXAutoConfiguration;
import io.micrometer.core.instrument.MeterRegistry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Scope;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class MonitorXStarterTests {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(TestApplication.class);

    @Test
    void staysOffByDefault() {
        runner.run(context -> assertThat(context).doesNotHaveBean(MonitorXMetrics.class));
    }

    @Test
    void disabledModeDoesNotCreateMonitoringInfrastructure() {
        runner.withPropertyValues("cn.smart.monitorx.enable=true")
                .run(context -> assertThat(context).hasSingleBean(MonitorXMetrics.class));
        runner.withPropertyValues("cn.smart.monitorx.enable=false")
                .run(context -> assertThat(context).doesNotHaveBean(MonitorXMetrics.class));
    }

    @Test
    void recordsAnnotatedCallsWithActuatorRegistryWhenTracingApiIsAbsent() {
        runner.withClassLoader(new FilteredClassLoader("io.opentelemetry"))
                .withPropertyValues("cn.smart.monitorx.enable=true", "cn.smart.monitorx.tracing-enabled=true",
                        "spring.application.name=sample", "cn.smart.monitorx.environment=test")
                .run(context -> {
                    assertThat(context).hasSingleBean(MeterRegistry.class).doesNotHaveBean("monitorXMeterRegistry");
                    Operations operations = context.getBean(Operations.class);
                    assertThat(operations.run(false)).isEqualTo("ok");
                    assertThatThrownBy(() -> operations.run(true)).isInstanceOf(IllegalStateException.class);
                    MeterRegistry registry = context.getBean(MeterRegistry.class);
                    assertThat(registry.get("sample.process")
                            .tags("application", "sample", "environment", "test", "outcome", "success")
                            .timer().count()).isEqualTo(1);
                    assertThat(registry.get("sample.process").tag("outcome", "error").timer().count()).isEqualTo(1);
                });
    }

    @Test
    void createsChildSpanAndRestoresLogContextWithLocalRegistry() {
        InMemorySpanExporter exporter = InMemorySpanExporter.create();
        try (SdkTracerProvider provider = SdkTracerProvider.builder()
                .addSpanProcessor(SimpleSpanProcessor.create(exporter)).build()) {
            OpenTelemetrySdk sdk = OpenTelemetrySdk.builder().setTracerProvider(provider).build();
            new ApplicationContextRunner()
                    .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class,
                            MonitorXAutoConfiguration.class))
                    .withBean(Operations.class)
                    .withBean(OpenTelemetrySdk.class, () -> sdk)
                    .withPropertyValues("cn.smart.monitorx.enable=true", "cn.smart.monitorx.tracing-enabled=true")
                    .run(context -> {
                        assertThat(context).hasBean("monitorXMeterRegistry");
                        Span parent = sdk.getTracer("test").spanBuilder("parent").startSpan();
                        try (Scope ignored = parent.makeCurrent()) {
                            MDC.put("trace_id", "previous");
                            assertThatThrownBy(() -> context.getBean(Operations.class).run(true))
                                    .isInstanceOf(IllegalStateException.class)
                                    .hasMessage(parent.getSpanContext().getTraceId());
                            assertThat(MDC.get("trace_id")).isEqualTo("previous");
                            assertThat(MDC.get("span_id")).isNull();
                        } finally {
                            MDC.remove("trace_id");
                            parent.end();
                        }
                        assertThat(exporter.getFinishedSpanItems()).anySatisfy(span -> {
                            assertThat(span.getName()).isEqualTo("sample.process");
                            assertThat(span.getParentSpanId()).isEqualTo(parent.getSpanContext().getSpanId());
                            assertThat(span.getStatus().getStatusCode()).isEqualTo(StatusCode.ERROR);
                        });
                    });
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class TestApplication {
        @Bean
        Operations operations() {
            return new Operations();
        }
    }

    public static class Operations {
        @MonitorX("sample.process")
        public String run(boolean fail) {
            if (fail) {
                String traceId = MDC.get("trace_id");
                throw new IllegalStateException(traceId == null ? "测试异常" : traceId);
            }
            return "ok";
        }
    }
}
