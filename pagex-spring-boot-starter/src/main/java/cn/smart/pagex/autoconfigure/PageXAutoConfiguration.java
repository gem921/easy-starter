package cn.smart.pagex.autoconfigure;

import cn.smart.pagex.aop.PageXAop;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

@Configuration
@ConditionalOnProperty(prefix = "cn.smart.pageX", name = "enable", havingValue = "true")
@Import({PageXAop.class})
public class PageXAutoConfiguration {
}
