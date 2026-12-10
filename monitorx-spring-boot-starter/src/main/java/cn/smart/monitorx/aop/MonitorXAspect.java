package cn.smart.monitorx.aop;

import cn.smart.monitorx.annotation.MonitorX;
import cn.smart.monitorx.api.MonitorXMetrics;
import cn.smart.monitorx.internal.MonitorXTrace;
import io.micrometer.core.instrument.Timer;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

@Aspect
public class MonitorXAspect {

    private static final Logger LOGGER = LoggerFactory.getLogger(MonitorXAspect.class);

    private final MonitorXMetrics monitorXMetrics;
    private final ObjectProvider<MonitorXTrace> traceProvider;

    public MonitorXAspect(MonitorXMetrics monitorXMetrics, ObjectProvider<MonitorXTrace> traceProvider) {
        this.monitorXMetrics = monitorXMetrics;
        this.traceProvider = traceProvider;
    }

    @Around(value = "@annotation(monitorX)", argNames = "joinPoint,monitorX")
    public Object recordMethodTime(ProceedingJoinPoint joinPoint, MonitorX monitorX) throws Throwable {
        String timerName = monitorX.value();
        if (timerName == null || timerName.trim().isEmpty()) {
            timerName = joinPoint.getSignature().getDeclaringType().getSimpleName()
                    + "." + joinPoint.getSignature().getName();
        }
        MonitorXTrace.Call trace = startTrace(timerName);
        Timer.Sample sample = startSample(timerName);
        String outcome = "success";
        try {
            return joinPoint.proceed();
        } catch (Throwable ex) {
            outcome = "error";
            throw ex;
        } finally {
            // 在方法结束时统一停止计时并关闭追踪，成功和异常路径都会执行。
            if (sample != null) {
                try {
                    monitorXMetrics.stopSampleWithDescription(sample, timerName, monitorX.description(),
                            "outcome", outcome);
                } catch (RuntimeException ex) {
                    LOGGER.debug("无法记录指标 {}", timerName, ex);
                }
            }
            if (trace != null) {
                try (MonitorXTrace.Call call = trace) {
                    if ("error".equals(outcome)) {
                        call.markError();
                    }
                } catch (RuntimeException ex) {
                    LOGGER.debug("无法结束链路追踪 {}", timerName, ex);
                }
            }
        }
    }

    private Timer.Sample startSample(String name) {
        try {
            return monitorXMetrics.startSample();
        } catch (RuntimeException ex) {
            LOGGER.debug("无法开始记录指标 {}", name, ex);
            return null;
        }
    }

    private MonitorXTrace.Call startTrace(String name) {
        try {
            MonitorXTrace trace = traceProvider.getIfUnique();
            return trace == null ? null : trace.start(name);
        } catch (RuntimeException ex) {
            LOGGER.debug("无法开始链路追踪 {}", name, ex);
            return null;
        }
    }
}
