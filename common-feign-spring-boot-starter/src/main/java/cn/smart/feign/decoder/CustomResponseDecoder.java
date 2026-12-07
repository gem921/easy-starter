package cn.smart.feign.decoder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import cn.smart.core.exception.BizException;
import feign.FeignException;
import feign.Response;
import feign.Util;
import feign.codec.DecodeException;
import feign.codec.Decoder;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public class CustomResponseDecoder implements Decoder {
    private static final String CONTENT_LENGTH = "Content-Length";
    private static final String CONTENT_TYPE = "Content-Type";
    private static final Collection<String> JSON_CONTENT_TYPE =
            java.util.Collections.singletonList("application/json;charset=UTF-8");

    private final Decoder delegate;
    private final ObjectMapper objectMapper;

    public CustomResponseDecoder(Decoder delegate, ObjectMapper objectMapper) {
        this.delegate = delegate;
        this.objectMapper = objectMapper;
    }

    @Override
    public Object decode(Response response, Type type) throws IOException, DecodeException, FeignException {
        if (response.body() == null) {
            return delegate.decode(response, type);
        }
        if (!mayContainJson(response)) {
            return delegate.decode(response, type);
        }

        byte[] originalBody = Util.toByteArray(response.body().asInputStream());
        if (originalBody.length == 0) {
            return delegate.decode(rebuildResponse(response, originalBody, false), type);
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(originalBody);
        } catch (IOException ignored) {
            return delegate.decode(rebuildResponse(response, originalBody, false), type);
        }

        if (!isApiResponse(root)) {
            return delegate.decode(rebuildResponse(response, originalBody, false), type);
        }

        int code = readCode(root.get("code"), response);
        String message = readMessage(root);
        if (code != 0) {
            throw new BizException(code, message);
        }

        JsonNode data = root.get("data");
        if (data.isNull()) {
            return delegate.decode(rebuildResponse(response, new byte[0], true), type);
        }
        boolean stringTarget = data.isTextual() && resolveBodyClass(type) == String.class;
        byte[] unwrappedBody = stringTarget
                ? data.textValue().getBytes(StandardCharsets.UTF_8)
                : objectMapper.writeValueAsBytes(data);
        return delegate.decode(rebuildResponse(response, unwrappedBody, true), type);
    }

    private boolean mayContainJson(Response response) {
        for (Map.Entry<String, Collection<String>> header : response.headers().entrySet()) {
            if (CONTENT_TYPE.equalsIgnoreCase(header.getKey())) {
                for (String value : header.getValue()) {
                    String normalized = value.toLowerCase(Locale.ROOT);
                    if (normalized.contains("/json") || normalized.contains("+json")) {
                        return true;
                    }
                }
                return false;
            }
        }
        return true;
    }

    private Class<?> resolveBodyClass(Type type) {
        org.springframework.core.ResolvableType resolvableType =
                org.springframework.core.ResolvableType.forType(type);
        Class<?> resolved = resolvableType.resolve();
        while (resolved != null
                && (resolved == java.util.Optional.class
                || org.springframework.http.HttpEntity.class.isAssignableFrom(resolved))
                && resolvableType.hasGenerics()) {
            resolvableType = resolvableType.getGeneric(0);
            resolved = resolvableType.resolve();
        }
        return resolved;
    }

    private boolean isApiResponse(JsonNode root) {
        return root != null
                && root.isObject()
                && root.has("code")
                && root.has("data")
                && (root.has("message") || root.has("msg"));
    }

    private int readCode(JsonNode codeNode, Response response) {
        if (codeNode != null && codeNode.canConvertToInt()) {
            return codeNode.intValue();
        }
        if (codeNode != null && codeNode.isTextual()) {
            try {
                return Integer.parseInt(codeNode.textValue());
            } catch (NumberFormatException ignored) {
                // Report malformed envelope below.
            }
        }
        throw new DecodeException(response.status(), "响应中的 code 不是有效整数", response.request());
    }

    private String readMessage(JsonNode root) {
        JsonNode message = root.has("message") ? root.get("message") : root.get("msg");
        return message == null || message.isNull() ? "下游服务调用失败" : message.asText();
    }

    private Response rebuildResponse(Response response, byte[] body, boolean unwrapped) {
        Map<String, Collection<String>> headers = new LinkedHashMap<>();
        response.headers().forEach((name, values) -> {
            if (!CONTENT_LENGTH.equalsIgnoreCase(name)
                    && !(unwrapped && CONTENT_TYPE.equalsIgnoreCase(name))) {
                headers.put(name, values);
            }
        });
        headers.put(CONTENT_LENGTH, java.util.Collections.singletonList(String.valueOf(body.length)));
        if (unwrapped) {
            headers.put(CONTENT_TYPE, JSON_CONTENT_TYPE);
        }
        return response.toBuilder().headers(headers).body(body).build();
    }
}
