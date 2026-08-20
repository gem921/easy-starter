package cn.smart.feign.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = DecoderXProperty.DECODERX_PRE)
public class DecoderXProperty {
    public static final String DECODERX_PRE = "cn.smart.decoderx";
    private boolean enable;

    public boolean isEnable() {
        return enable;
    }

    public void setEnable(boolean enable) {
        this.enable = enable;
    }
}
