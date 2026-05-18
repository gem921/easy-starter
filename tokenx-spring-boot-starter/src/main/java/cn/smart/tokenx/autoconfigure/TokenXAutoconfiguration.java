package cn.smart.tokenx.autoconfigure;

import cn.smart.tokenx.config.WebConfig;
import cn.smart.tokenx.properties.TokenXProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@ConditionalOnClass(WebMvcConfigurer.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableConfigurationProperties(TokenXProperty.class)
@ConditionalOnProperty(prefix = TokenXProperty.TOKENX_PRE, name = "enable", havingValue = "true", matchIfMissing = false)
//领头羊
@Import({WebConfig.class})
public class TokenXAutoconfiguration {
}
