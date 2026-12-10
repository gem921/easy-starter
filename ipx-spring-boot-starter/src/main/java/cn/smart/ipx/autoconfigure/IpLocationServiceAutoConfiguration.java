package cn.smart.ipx.autoconfigure;

import cn.smart.ipx.api.IpLocationProvider;
import cn.smart.ipx.api.IpLocationService;
import cn.smart.ipx.properties.IpXProperties;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@AutoConfigureAfter(IpLocationProviderAutoConfiguration.class)
@ConditionalOnBean(IpLocationProvider.class)
@ConditionalOnProperty(prefix = IpXProperties.PREFIX, name = "enable", havingValue = "true", matchIfMissing = true)
public class IpLocationServiceAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public IpLocationService ipLocationService(IpLocationProvider provider) {
        return new IpLocationService(provider);
    }
}
