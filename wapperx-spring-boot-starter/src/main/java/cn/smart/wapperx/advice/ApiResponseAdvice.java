package cn.smart.wapperx.advice;

import cn.hutool.json.JSONConfig;
import cn.hutool.json.JSONUtil;
import cn.smart.core.annotation.NoWapperX;
import cn.smart.core.dto.ApiResponse;
import cn.smart.core.exception.BizException;
import cn.smart.core.exception.BizValidationException;
import cn.smart.core.exception.ErrorMessageSanitizer;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageInfo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.MethodParameter;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.ResourceHttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestControllerAdvice
@Slf4j
public class ApiResponseAdvice implements ResponseBodyAdvice<Object> {
    @Override
    public boolean supports(MethodParameter methodParameter, Class aClass) {
        Class<?> declaringClass = methodParameter.getDeclaringClass();
        //判断类上是否有NoWapper注解,如果有，则不包装
        if (declaringClass.isAnnotationPresent(NoWapperX.class)) {
            return false;
        }
        //判断方法上是否有NoWapper注解,如果有，则不包装
        if (methodParameter.hasMethodAnnotation(NoWapperX.class)) {
            return false;
        }
        Class<?> parameterType = methodParameter.getParameterType();
        if ((Void.TYPE == parameterType || Void.class == parameterType)
                && writesDirectlyToResponse(methodParameter)) {
            return false;
        }
        if (ResponseEntity.class.isAssignableFrom(parameterType)
                || Resource.class.isAssignableFrom(parameterType)
                || StreamingResponseBody.class.isAssignableFrom(parameterType)
                || byte[].class == parameterType) {
            return false;
        }
        if (ByteArrayHttpMessageConverter.class == aClass
                || ResourceHttpMessageConverter.class == aClass) {
            return false;
        }
        return true;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ApiResponse<Object> handleMethodArgumentNotValidException(MethodArgumentNotValidException e) {
        return ApiResponse.error(400, getFieldErrorMessage(e.getBindingResult().getFieldError()));
    }

    @ExceptionHandler(BindException.class)
    public ApiResponse<Object> handleBindException(BindException e) {
        return ApiResponse.error(400, getFieldErrorMessage(e.getBindingResult().getFieldError()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ApiResponse<Object> handleMethodArgumentTypeMismatchException(MethodArgumentTypeMismatchException e) {
        return ApiResponse.error(400, "参数格式不正确: " + e.getName());
    }

    @ExceptionHandler(Exception.class)
    public ApiResponse<Object> handleException(Exception e) {
        int code = e instanceof BizException ? ((BizException) e).getCode() : 999;
        if ((e instanceof BizException || e instanceof BizValidationException)
                && !ErrorMessageSanitizer.containsSensitiveDetails(e.getMessage())) {
            return ApiResponse.error(code, e.getMessage());
        }
        log.error("接口处理异常", e);
        return ApiResponse.error(code, "系统处理失败，请稍后重试");
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter methodParameter, MediaType mediaType, Class aClass, ServerHttpRequest serverHttpRequest, ServerHttpResponse serverHttpResponse) {
        //如果是ApiResponse类型，直接返回
        if(body instanceof ApiResponse){
            return body;
        }
        ApiResponse<Object> apiResponse = ApiResponse.success(body); // 这里可以根据业务逻辑返回不同的状态码和消息

        //如果返回类性是String类型，把ApiResponse转换成String类型
        if(aClass == StringHttpMessageConverter.class){
            serverHttpResponse.getHeaders().setContentType(
                    new MediaType(MediaType.APPLICATION_JSON, StandardCharsets.UTF_8));
            return JSONUtil.toJsonStr(apiResponse, JSONConfig.create().setIgnoreNullValue(false));
        }

        if (body instanceof PageInfo){
            PageInfo<?> pageInfo = (PageInfo<?>) body;
            Map<String,Object> data = new HashMap<String, Object>();
            data.put("items",pageInfo.getList());
            data.put("total",pageInfo.getTotal());
            data.put("pageNum",pageInfo.getPageNum());
            data.put("pageSize",pageInfo.getPageSize());
            return ApiResponse.success(data);
        }
        if (body instanceof Page){
            Page page = (Page) body;
            long total = page.getTotal();
            List items = page.getResult();
            //System.out.println(items);
            HashMap map = new HashMap();
            map.put("total",total);
            map.put("items",items);
            //System.out.println(ApiResponse.success(map));
            return  ApiResponse.success(map);
        }
        return apiResponse;
    }

    private boolean writesDirectlyToResponse(MethodParameter methodParameter) {
        for (Class<?> parameterType : methodParameter.getExecutable().getParameterTypes()) {
            String typeName = parameterType.getName();
            if ("javax.servlet.http.HttpServletResponse".equals(typeName)
                    || "jakarta.servlet.http.HttpServletResponse".equals(typeName)
                    || ServerHttpResponse.class.isAssignableFrom(parameterType)) {
                return true;
            }
        }
        return false;
    }

    private String getFieldErrorMessage(FieldError fieldError) {
        if (fieldError == null) {
            return "参数校验失败";
        }
        if (fieldError.isBindingFailure()) {
            return "参数格式不正确: " + fieldError.getField();
        }
        String message = fieldError.getDefaultMessage();
        return message == null || ErrorMessageSanitizer.containsSensitiveDetails(message)
                ? "参数校验失败: " + fieldError.getField() : message;
    }
}
