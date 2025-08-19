package cn.smart.feign.decoder;
import cn.smart.core.exception.BizException;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import feign.Response;
import feign.codec.Decoder;
import feign.FeignException;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
public class CustomResponseDecoder implements Decoder {
    @Override
    public Object decode(Response response, Type type) throws IOException, FeignException {
        if (response.body() == null) {
            BizException.throwBizException(400, "无返回数据");
            return null;
        }
        String body = readStream(response.body().asInputStream());

        JSONObject obj = JSON.parseObject(body);
        int code = obj.getInteger("code");

        if (code == 0) {
            Object dataObj = obj.get("data");
            if (dataObj == null) {
                return null;
            }
            if (type == String.class) {
                return dataObj.toString();
            }
            return JSON.parseObject(JSON.toJSONString(dataObj), type);
        } else {
            String msg = obj.getString("msg");
            BizException.throwBizException(code, msg);
            return null;
        }
    }
    private String readStream(InputStream is) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }
}
