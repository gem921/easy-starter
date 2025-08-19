package cn.smart.logtimex.autoconfigure;

import cn.smart.logtimex.aop.LogTimeXAop;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

@Configuration
@ConditionalOnProperty(prefix = "cn.smart.logtimex", name = "enable", havingValue = "true")
@Import({LogTimeXAop.class})
public class LogTimeXAutoConfiguration {

}
