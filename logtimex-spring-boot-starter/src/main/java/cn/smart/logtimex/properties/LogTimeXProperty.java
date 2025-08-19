package cn.smart.logtimex.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = LogTimeXProperty.PAGE_PRE)
public class LogTimeXProperty {
    public static final String PAGE_PRE = "cn.smart.logtimex";
    private boolean enable; //是否启用
}
