package cn.smart.tokenx.config;

import cn.hutool.core.util.StrUtil;
import cn.smart.tokenx.interceptors.TokenInterceptor;
import cn.smart.tokenx.properties.TokenXProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.ArrayList;
import java.util.List;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    private final TokenXProperty tokenXProperty;

    public WebConfig(TokenXProperty tokenXProperty) {
        this.tokenXProperty = tokenXProperty;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new TokenInterceptor(tokenXProperty))
                .addPathPatterns(splitPatterns(tokenXProperty.getPathPatterns()))
                .excludePathPatterns(splitPatterns(tokenXProperty.getExcludePathPatterns()))
                .order(tokenXProperty.getOrder());
    }

    private List<String> splitPatterns(String patterns) {
        if (StrUtil.isBlank(patterns)) {
            return new ArrayList<>();
        }
        return StrUtil.splitTrim(patterns, ",");
    }
}
