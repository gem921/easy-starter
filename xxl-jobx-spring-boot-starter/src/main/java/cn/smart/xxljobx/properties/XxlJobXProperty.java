package cn.smart.xxljobx.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "cn.smart.xxljobx")
public class XxlJobXProperty {
    private Admin admin = new Admin();
    private Executor executor = new Executor();
    private String accessToken;

    @Data
    public static class Admin {
        private String addresses;
    }

    @Data
    public static class Executor {
        private String appname;
        private String address;
        private String ip;
        private int port;
        private String logPath;
        private int logRetentionDays;
    }
}
