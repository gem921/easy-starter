package cn.smart.wapperx.converter;

import cn.hutool.json.JSONUtil;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

/**
 * Lets ResponseBodyAdvice handle null values declared as void.
 */
public class VoidResponseHttpMessageConverter implements HttpMessageConverter<Object> {

    private static final List<MediaType> MEDIA_TYPES =
            Collections.singletonList(MediaType.APPLICATION_JSON);

    @Override
    public boolean canRead(Class<?> clazz, MediaType mediaType) {
        return false;
    }

    @Override
    public boolean canWrite(Class<?> clazz, MediaType mediaType) {
        boolean voidType = Void.TYPE == clazz || Void.class == clazz;
        return voidType && (mediaType == null || MediaType.APPLICATION_JSON.isCompatibleWith(mediaType));
    }

    @Override
    public List<MediaType> getSupportedMediaTypes() {
        return MEDIA_TYPES;
    }

    @Override
    public Object read(Class<?> clazz, HttpInputMessage inputMessage)
            throws HttpMessageNotReadableException {
        throw new HttpMessageNotReadableException("Void response converter does not support reading", inputMessage);
    }

    @Override
    public void write(Object body, MediaType contentType, HttpOutputMessage outputMessage)
            throws IOException, HttpMessageNotWritableException {
        byte[] bytes = JSONUtil.toJsonStr(body).getBytes(StandardCharsets.UTF_8);
        outputMessage.getHeaders().setContentType(MediaType.APPLICATION_JSON_UTF8);
        outputMessage.getHeaders().setContentLength(bytes.length);
        outputMessage.getBody().write(bytes);
    }
}
