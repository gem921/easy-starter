package cn.smart.excelx.autoconfigure;

import cn.smart.excelx.api.ExcelCellConverter;
import cn.smart.excelx.api.ExcelXService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.validation.Validator;
import java.util.stream.Collectors;

@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(name = "org.apache.poi.xssf.usermodel.XSSFWorkbook")
@ConditionalOnProperty(prefix = "cn.smart.excelx", name = "enable", havingValue = "true", matchIfMissing = true)
public class ExcelXAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ExcelXService excelXService(ObjectProvider<Validator> validatorProvider,
                                       ObjectProvider<ExcelCellConverter> converters) {
        return new ExcelXService(validatorProvider.getIfUnique(), converters.orderedStream()
                .collect(Collectors.toList()));
    }
}
