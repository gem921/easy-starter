package cn.smart.tokenx.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = TokenXProperty.TOKENX_PRE)
public class TokenXProperty {
    public static final String TOKENX_PRE = "cn.smart.tokenx";
    private boolean enable;
    private String key;
    private String pathPatterns = "/api/**";
    private String excludePathPatterns;
    private int order = 1;
    private String headerName = "token";
    private String authorizationHeaderName = "Authorization";
    private String bearerPrefix = "Bearer ";
}
