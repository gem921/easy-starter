package cn.smart.logtimex.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = LogTimeXProperty.LOGTIMEX_PRE)
public class LogTimeXProperty {
    public static final String LOGTIMEX_PRE = "cn.smart.logtimex";
    private boolean enable; //是否启用
}
