package cn.smart.feign.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = DecoderXProperty.DECODERX_PRE)
public class DecoderXProperty {
    public static final String DECODERX_PRE = "cn.smart.decoderx";
    private boolean enable; //是否启用
}
