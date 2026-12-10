package cn.smart.excelx.autoconfigure;

import cn.smart.excelx.api.ExcelXService;
import cn.smart.excelx.web.ExcelWebDownloadService;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@AutoConfigureAfter(ExcelXAutoConfiguration.class)
@ConditionalOnClass(name = "javax.servlet.http.HttpServletResponse")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnBean(ExcelXService.class)
@ConditionalOnProperty(prefix = "cn.smart.excelx", name = "enable", havingValue = "true", matchIfMissing = true)
public class ExcelWebAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ExcelWebDownloadService excelWebDownloadService(ExcelXService excelXService) {
        return new ExcelWebDownloadService(excelXService);
    }
}
