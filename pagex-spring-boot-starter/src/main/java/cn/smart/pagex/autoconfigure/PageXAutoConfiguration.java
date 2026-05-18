package cn.smart.pagex.autoconfigure;

import com.github.pagehelper.PageHelper;
import cn.smart.pagex.aop.PageXAop;
import cn.smart.pagex.properties.PageXProperty;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnClass({Aspect.class, PageHelper.class})
@EnableConfigurationProperties(PageXProperty.class)
@ConditionalOnProperty(prefix = PageXProperty.PAGE_PRE, name = "enable", havingValue = "true")
public class PageXAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public PageXAop pageXAop(PageXProperty pageXProperty) {
        return new PageXAop(pageXProperty);
    }
}
