package cn.smart.feign.decoder;

import cn.hutool.core.util.TypeUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;

import cn.smart.core.exception.BizException;
import feign.FeignException;
import feign.Response;
import feign.Util;
import feign.codec.DecodeException;
import feign.codec.Decoder;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Map;

@Slf4j
public class CustomResponseDecoder implements Decoder {

    @Override
    public Object decode(Response response, Type type) throws IOException, DecodeException, FeignException {
        if (response.body() == null) {
            throw new DecodeException(response.status(), "没有数据响应", response.request());
        }

        String bodyStr = Util.toString(response.body().asReader(Util.UTF_8));
        JSONObject jsonObject = JSONUtil.parseObj(bodyStr, true);

        // 判断是否符合标准返回格式
        if (jsonObject.get("code") == null || (!jsonObject.containsKey("message") && !jsonObject.containsKey("msg"))) {
            // 非标准格式，直接返回原数据
            return jsonObject;
        }

        // 标准格式处理
        int code = jsonObject.getInt("code");
        Object data = jsonObject.get("data");
        String message = jsonObject.getStr("message", jsonObject.getStr("msg"));
        if (code != 0) {
            throw new BizException(code, message);
        }

        try {
            Class<?> targetClass = TypeUtil.getClass(type);
            if (data == null) {
                return null;
            }

            if (String.class == targetClass) {
                return data.toString();
            }

            // 支持 List 类型
            if (List.class.isAssignableFrom(targetClass)) {
                Type typeArgument = TypeUtil.getTypeArgument(type);
                Class<?> elementClass = TypeUtil.getClass(typeArgument);
                return JSONUtil.toList(data.toString(), elementClass);
            }
            if (Map.class.isAssignableFrom(targetClass)) {
                return JSONUtil.parseObj(data);
            }

            // 支持基本类型
            if (targetClass.isPrimitive() || targetClass.getName().startsWith("java.lang")) {
                return data;
            }

            // 支持自定义对象
            return JSONUtil.toBean(data.toString(), targetClass);

        } catch (Exception e) {
            log.error("Feign 响应解析错误: {}", bodyStr, e);
            throw new DecodeException(1111, "openfeign解析错误", response.request());
        }
    }
}
