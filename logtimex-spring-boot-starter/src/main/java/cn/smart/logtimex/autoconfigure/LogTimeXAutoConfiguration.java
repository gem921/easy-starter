package cn.smart.logtimex.autoconfigure;

import cn.smart.logtimex.aop.LogTimeXAop;
import cn.smart.logtimex.properties.LogTimeXProperty;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnClass(Aspect.class)
@EnableConfigurationProperties(LogTimeXProperty.class)
@ConditionalOnProperty(prefix = LogTimeXProperty.LOGTIMEX_PRE, name = "enable", havingValue = "true")
public class LogTimeXAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public LogTimeXAop logTimeXAop() {
        return new LogTimeXAop();
    }
}
