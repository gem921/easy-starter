package cn.smart.monitorx.internal;

import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Scope;
import org.slf4j.MDC;

import java.util.function.Supplier;

public class OpenTelemetryTrace implements MonitorXTrace {

    private static final String TRACE_ID = "trace_id";
    private static final String SPAN_ID = "span_id";

    private final Supplier<OpenTelemetry> telemetryProvider;

    public OpenTelemetryTrace(Supplier<OpenTelemetry> telemetryProvider) {
        this.telemetryProvider = telemetryProvider;
    }

    @Override
    public Call start(String name) {
        OpenTelemetry telemetry = telemetryProvider.get();
        if (telemetry == null) {
            telemetry = GlobalOpenTelemetry.get();
        }
        Span span = telemetry.getTracer("cn.smart.monitorx").spanBuilder(name).startSpan();
        SpanContext context = span.getSpanContext();
        if (!context.isValid()) {
            span.end();
            return null;
        }
        // 保存进入当前 Span 前的 MDC 值，供嵌套调用结束后恢复。
        String previousTraceId = MDC.get(TRACE_ID);
        String previousSpanId = MDC.get(SPAN_ID);
        Scope scope = span.makeCurrent();
        MDC.put(TRACE_ID, context.getTraceId());
        MDC.put(SPAN_ID, context.getSpanId());
        return new Call() {
            @Override
            public void markError() {
                span.setStatus(StatusCode.ERROR);
            }

            @Override
            public void close() {
                try {
                    scope.close();
                } finally {
                    try {
                        // 恢复上层追踪信息，避免当前 Span 结束后污染线程上下文。
                        restore(TRACE_ID, previousTraceId);
                        restore(SPAN_ID, previousSpanId);
                    } finally {
                        span.end();
                    }
                }
            }
        };
    }

    private void restore(String key, String previousValue) {
        if (previousValue == null) {
            MDC.remove(key);
        } else {
            MDC.put(key, previousValue);
        }
    }
}
