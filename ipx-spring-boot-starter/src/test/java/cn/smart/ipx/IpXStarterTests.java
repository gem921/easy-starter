package cn.smart.ipx;

import cn.smart.ipx.api.IpLocationProvider;
import cn.smart.ipx.api.IpLocationService;
import cn.smart.ipx.web.ClientIpResolver;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IpXStarterTests {

    @Test
    void supportsCustomProviderWithoutServletOrDatabase() {
        List<Integer> addressLengths = new ArrayList<>();
        new ApplicationContextRunner().withUserConfiguration(TestApplication.class)
                .withBean(IpLocationProvider.class, () -> address -> {
                    addressLengths.add(address.getAddress().length);
                    return Optional.empty();
                })
                .run(context -> {
                    assertThat(context).hasSingleBean(IpLocationService.class).doesNotHaveBean(ClientIpResolver.class);
                    IpLocationService service = context.getBean(IpLocationService.class);
                    assertThat(service.lookup("192.0.2.1")).isEmpty();
                    assertThat(service.lookup("2001:db8::1")).isEmpty();
                    assertThatThrownBy(() -> service.lookup("example.com")).isInstanceOf(IllegalArgumentException.class);
                    assertThat(addressLengths).containsExactly(4, 16);
                });
    }

    @Test
    void walksForwardedChainOnlyThroughTrustedProxies() {
        new WebApplicationContextRunner().withUserConfiguration(TestApplication.class)
                .withPropertyValues("cn.smart.ipx.trusted-proxies[0]=10.10.0.0/16",
                        "cn.smart.ipx.trusted-proxies[1]=fd00::/8")
                .run(context -> {
                    assertThat(context).hasSingleBean(ClientIpResolver.class).doesNotHaveBean(IpLocationService.class);
                    ClientIpResolver resolver = context.getBean(ClientIpResolver.class);
                    MockHttpServletRequest request = new MockHttpServletRequest();
                    request.setRemoteAddr("10.10.0.2");
                    request.addHeader("X-Forwarded-For", "192.0.2.7");
                    request.addHeader("X-Forwarded-For", "2001:db8::2, fd00::1");
                    assertThat(resolver.resolve(request)).isEqualTo("2001:db8::2");

                    request.setRemoteAddr("192.0.2.9");
                    assertThat(resolver.resolve(request)).isEqualTo("192.0.2.9");
                });
    }

    @Test
    void supportsDisabledModeAndValidatesTrustedProxyNetworks() {
        new WebApplicationContextRunner().withUserConfiguration(TestApplication.class)
                .withPropertyValues("cn.smart.ipx.enable=false")
                .run(context -> assertThat(context).doesNotHaveBean(ClientIpResolver.class));

        new WebApplicationContextRunner().withUserConfiguration(TestApplication.class)
                .withPropertyValues("cn.smart.ipx.trusted-proxies[0]=10.0.0.1/99")
                .run(context -> assertThat(context).hasFailed());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
