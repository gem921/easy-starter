package cn.smart.monitorx.autoconfigure;

import cn.smart.monitorx.aop.MonitorXAspect;
import cn.smart.monitorx.api.MonitorXMetrics;
import cn.smart.monitorx.internal.MonitorXTrace;
import cn.smart.monitorx.internal.OpenTelemetryTrace;
import cn.smart.monitorx.properties.MonitorXProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.opentelemetry.api.OpenTelemetry;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
@ConditionalOnClass({MeterRegistry.class, Aspect.class})
@ConditionalOnProperty(prefix = MonitorXProperties.PREFIX, name = "enable", havingValue = "true")
@EnableConfigurationProperties(MonitorXProperties.class)
@AutoConfigureAfter(name = {
        "org.springframework.boot.actuate.autoconfigure.metrics.MetricsAutoConfiguration",
        "org.springframework.boot.actuate.autoconfigure.metrics.CompositeMeterRegistryAutoConfiguration",
        "org.springframework.boot.actuate.autoconfigure.metrics.export.simple.SimpleMetricsExportAutoConfiguration"
})
public class MonitorXAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(MeterRegistry.class)
    public SimpleMeterRegistry monitorXMeterRegistry() {
        return new SimpleMeterRegistry();
    }

    @Bean
    @ConditionalOnMissingBean
    public MonitorXMetrics monitorXMetrics(MeterRegistry meterRegistry,
                                            MonitorXProperties properties,
                                            Environment environment) {
        return new MonitorXMetrics(meterRegistry, properties, environment);
    }

    @Bean
    @ConditionalOnMissingBean
    public MonitorXAspect monitorXAspect(MonitorXMetrics monitorXMetrics, ObjectProvider<MonitorXTrace> traceProvider) {
        return new MonitorXAspect(monitorXMetrics, traceProvider);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "io.opentelemetry.api.OpenTelemetry")
    @ConditionalOnProperty(prefix = MonitorXProperties.PREFIX, name = "tracing-enabled", havingValue = "true")
    static class TraceConfiguration {

        @Bean
        @ConditionalOnMissingBean(MonitorXTrace.class)
        MonitorXTrace monitorXTrace(ObjectProvider<OpenTelemetry> telemetryProvider) {
            return new OpenTelemetryTrace(telemetryProvider::getIfUnique);
        }
    }
}
