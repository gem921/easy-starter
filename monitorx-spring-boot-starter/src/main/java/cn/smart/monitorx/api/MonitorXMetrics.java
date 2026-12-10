package cn.smart.monitorx.api;

import cn.smart.monitorx.properties.MonitorXProperties;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

public class MonitorXMetrics {

    private static final Logger LOGGER = LoggerFactory.getLogger(MonitorXMetrics.class);

    private final MeterRegistry meterRegistry;
    private final Map<String, String> commonTags;

    public MonitorXMetrics(MeterRegistry meterRegistry, MonitorXProperties properties, Environment environment) {
        this.meterRegistry = meterRegistry;
        this.commonTags = buildCommonTags(properties, environment);
    }

    public Counter counter(String name, String... tags) {
        return counterWithDescription(name, null, tags);
    }

    public Counter counterWithDescription(String name, String description, String... tags) {
        Counter.Builder builder = Counter.builder(name).tags(toTags(mergeTags(tags)));
        if (description != null && !description.trim().isEmpty()) {
            builder.description(description);
        }
        return builder.register(meterRegistry);
    }

    public void increment(String name, String... tags) {
        counter(name, tags).increment();
    }

    public Timer timer(String name, String... tags) {
        return timerWithDescription(name, null, mergeTags(tags));
    }

    public void record(String name, Runnable action, String... tags) {
        record(name, new Supplier<Void>() {
            @Override
            public Void get() {
                action.run();
                return null;
            }
        }, tags);
    }

    public <T> T record(String name, Supplier<T> action, String... tags) {
        Map<String, String> allTags = mergeTags(tags);
        long startNanos = System.nanoTime();
        String outcome = "success";
        try {
            return action.get();
        } catch (RuntimeException | Error ex) {
            outcome = "error";
            throw ex;
        } finally {
            // 无论操作成功还是失败都记录耗时，并通过 outcome 标签区分结果。
            allTags.put("outcome", outcome);
            try {
                timerWithDescription(name, null, allTags).record(System.nanoTime() - startNanos, TimeUnit.NANOSECONDS);
            } catch (RuntimeException ex) {
                // 指标记录失败只写日志，不覆盖业务操作的返回值或异常。
                LOGGER.debug("无法记录指标 {}", name, ex);
            }
        }
    }

    public Timer.Sample startSample() {
        return Timer.start(meterRegistry);
    }

    public long stopSample(Timer.Sample sample, String name, String... tags) {
        return sample.stop(timer(name, tags));
    }

    public long stopSampleWithDescription(Timer.Sample sample, String name, String description, String... tags) {
        return sample.stop(timerWithDescription(name, description, mergeTags(tags)));
    }

    private Timer timerWithDescription(String name, String description, Map<String, String> tags) {
        Timer.Builder builder = Timer.builder(name).tags(toTags(tags));
        if (description != null && !description.trim().isEmpty()) {
            builder.description(description);
        }
        return builder.register(meterRegistry);
    }

    private Map<String, String> buildCommonTags(MonitorXProperties properties, Environment environment) {
        Map<String, String> tags = new LinkedHashMap<String, String>();
        String applicationName = properties.getApplicationName();
        if (applicationName == null || applicationName.trim().isEmpty()) {
            applicationName = environment.getProperty("spring.application.name");
        }
        putIfPresent(tags, "application", applicationName);
        putIfPresent(tags, "environment", properties.getEnvironment());
        for (Map.Entry<String, String> entry : properties.getCommonTags().entrySet()) {
            putIfPresent(tags, entry.getKey(), entry.getValue());
        }
        return tags;
    }

    private Map<String, String> mergeTags(String... tags) {
        Map<String, String> result = new LinkedHashMap<String, String>(commonTags);
        if (tags == null) {
            return result;
        }
        if (tags.length % 2 != 0) {
            throw new IllegalArgumentException("指标标签必须按 key/value 成对传入");
        }
        for (int i = 0; i < tags.length; i += 2) {
            putIfPresent(result, tags[i], tags[i + 1]);
        }
        return result;
    }

    private Tags toTags(Map<String, String> tags) {
        Tags result = Tags.empty();
        for (Map.Entry<String, String> entry : tags.entrySet()) {
            result = result.and(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private void putIfPresent(Map<String, String> tags, String key, String value) {
        if (key != null && !key.trim().isEmpty() && value != null) {
            tags.put(key.trim(), value);
        }
    }
}
