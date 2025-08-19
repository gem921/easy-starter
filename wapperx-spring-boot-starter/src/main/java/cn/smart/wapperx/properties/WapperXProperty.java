package cn.smart.wapperx.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = WapperXProperty.WAPPERX_PRE)
public class WapperXProperty {
    public static final String WAPPERX_PRE = "cn.smart.wapperx";
    private boolean enable;

}
