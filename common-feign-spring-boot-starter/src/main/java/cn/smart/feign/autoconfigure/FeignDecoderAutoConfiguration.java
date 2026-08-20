package cn.smart.feign.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;
import cn.smart.feign.decoder.CustomResponseDecoder;
import cn.smart.feign.properties.DecoderXProperty;
import feign.optionals.OptionalDecoder;
import feign.codec.Decoder;
import org.springframework.beans.factory.ObjectFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.http.HttpMessageConverters;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.openfeign.support.ResponseEntityDecoder;
import org.springframework.cloud.openfeign.support.SpringDecoder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(DecoderXProperty.class)
@ConditionalOnClass(Decoder.class)
@ConditionalOnProperty(prefix = DecoderXProperty.DECODERX_PRE, name = "enable", havingValue = "true", matchIfMissing = true)
public class FeignDecoderAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    public Decoder customResponseDecoder(ObjectFactory<HttpMessageConverters> messageConverters,
                                         ObjectProvider<ObjectMapper> objectMapperProvider) {
        Decoder springDecoder = new OptionalDecoder(
                new ResponseEntityDecoder(new SpringDecoder(messageConverters)));
        ObjectMapper objectMapper = objectMapperProvider.getIfAvailable(ObjectMapper::new);
        return new CustomResponseDecoder(springDecoder, objectMapper);
    }
}
