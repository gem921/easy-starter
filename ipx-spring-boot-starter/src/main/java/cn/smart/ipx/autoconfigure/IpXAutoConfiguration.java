package cn.smart.ipx.autoconfigure;

import cn.smart.ipx.properties.IpXProperties;
import cn.smart.ipx.web.ClientIpResolver;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(IpXProperties.class)
@ConditionalOnProperty(prefix = IpXProperties.PREFIX, name = "enable", havingValue = "true", matchIfMissing = true)
public class IpXAutoConfiguration {

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "javax.servlet.http.HttpServletRequest")
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class ClientIpConfiguration {

        @Bean
        @ConditionalOnMissingBean
        public ClientIpResolver clientIpResolver(IpXProperties properties) {
            return new ClientIpResolver(properties.getTrustedProxies());
        }
    }
}
