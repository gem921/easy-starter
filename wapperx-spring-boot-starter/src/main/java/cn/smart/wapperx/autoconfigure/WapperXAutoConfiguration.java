package cn.smart.wapperx.autoconfigure;

import cn.smart.wapperx.advice.ApiResponseAdvice;
import cn.smart.wapperx.advice.SecurityExceptionAdvice;
import cn.smart.wapperx.aop.WapperXAop;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

@Configuration
@ConditionalOnProperty(prefix = "cn.smart.wapperX", name = "enable", havingValue = "true")
@Import({ApiResponseAdvice.class, SecurityExceptionAdvice.class})
public class WapperXAutoConfiguration {
}
