package cn.smart.monitorx.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;

@ConfigurationProperties(prefix = MonitorXProperties.PREFIX)
public class MonitorXProperties {

    public static final String PREFIX = "cn.smart.monitorx";

    private boolean enable;
    private boolean tracingEnabled;
    private String applicationName;
    private String environment;
    private Map<String, String> commonTags = new LinkedHashMap<String, String>();

    public boolean isEnable() {
        return enable;
    }

    public void setEnable(boolean enable) {
        this.enable = enable;
    }

    public boolean isTracingEnabled() {
        return tracingEnabled;
    }

    public void setTracingEnabled(boolean tracingEnabled) {
        this.tracingEnabled = tracingEnabled;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public void setApplicationName(String applicationName) {
        this.applicationName = applicationName;
    }

    public String getEnvironment() {
        return environment;
    }

    public void setEnvironment(String environment) {
        this.environment = environment;
    }

    public Map<String, String> getCommonTags() {
        return commonTags;
    }

    public void setCommonTags(Map<String, String> commonTags) {
        this.commonTags = commonTags == null
                ? new LinkedHashMap<String, String>()
                : new LinkedHashMap<String, String>(commonTags);
    }
}
