package cn.smart.wapperx.autoconfigure;

import cn.smart.wapperx.advice.ApiResponseAdvice;
import cn.smart.wapperx.advice.SecurityExceptionAdvice;
import cn.smart.wapperx.properties.WapperXProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

@Configuration
@ConditionalOnClass(ResponseBodyAdvice.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableConfigurationProperties(WapperXProperty.class)
@ConditionalOnProperty(prefix = WapperXProperty.WAPPERX_PRE, name = "enable", havingValue = "true")
public class WapperXAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ApiResponseAdvice apiResponseAdvice() {
        return new ApiResponseAdvice();
    }

    @Configuration
    @ConditionalOnClass(AccessDeniedException.class)
    static class SecurityAdviceConfiguration {

        @Bean
        @ConditionalOnMissingBean
        public SecurityExceptionAdvice securityExceptionAdvice() {
            return new SecurityExceptionAdvice();
        }
    }
}
