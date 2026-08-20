package cn.smart.feign.autoconfigure;

import feign.codec.Decoder;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.http.HttpMessageConverters;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class FeignDecoderAutoConfigurationTests {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withBean(HttpMessageConverters.class, HttpMessageConverters::new)
            .withConfiguration(AutoConfigurations.of(FeignDecoderAutoConfiguration.class));

    @Test
    void createsDecoderByDefault() {
        contextRunner.run(context -> assertThat(context).hasSingleBean(Decoder.class));
    }

    @Test
    void canDisableDecoder() {
        contextRunner.withPropertyValues("cn.smart.decoderx.enable=false")
                .run(context -> assertThat(context).doesNotHaveBean(Decoder.class));
    }

    @Test
    void backsOffWhenApplicationProvidesDecoder() {
        Decoder applicationDecoder = (response, type) -> null;

        contextRunner.withBean(Decoder.class, () -> applicationDecoder)
                .run(context -> assertThat(context.getBean(Decoder.class)).isSameAs(applicationDecoder));
    }
}
