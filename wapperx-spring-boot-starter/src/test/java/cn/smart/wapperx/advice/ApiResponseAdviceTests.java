package cn.smart.wapperx.advice;

import cn.hutool.json.JSONUtil;
import cn.smart.core.annotation.NoWapperX;
import cn.smart.core.dto.ApiResponse;
import cn.smart.core.exception.BizException;
import cn.smart.core.exception.BizValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;

import java.nio.file.InvalidPathException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ApiResponseAdviceTests {
    private final ApiResponseAdvice advice = new ApiResponseAdvice();

    @Test
    void declaresWrappedStringsAsUtf8JsonAndIncludesNullData() {
        ServerHttpResponse response = mock(ServerHttpResponse.class);
        HttpHeaders headers = new HttpHeaders();
        when(response.getHeaders()).thenReturn(headers);

        String wrapped = (String) advice.beforeBodyWrite("中文", null, MediaType.TEXT_PLAIN,
                StringHttpMessageConverter.class, null, response);
        String wrappedNull = (String) advice.beforeBodyWrite(null, null, MediaType.TEXT_PLAIN,
                StringHttpMessageConverter.class, null, response);

        assertThat(headers.getContentType()).isEqualTo(new MediaType(MediaType.APPLICATION_JSON, StandardCharsets.UTF_8));
        assertThat(JSONUtil.parseObj(wrapped).getStr("data")).isEqualTo("中文");
        assertThat(wrappedNull).contains("\"data\":null");
    }

    @Test
    void skipsPlainTextEndpointsExplicitlyExcludedFromWrapping() throws Exception {
        MethodParameter returnType = new MethodParameter(getClass().getDeclaredMethod("plainText"), -1);
        assertThat(advice.supports(returnType, StringHttpMessageConverter.class)).isFalse();
    }

    @NoWapperX
    private String plainText() {
        return "ok";
    }

    @Test
    void hidesUnexpectedExceptionDetails() {
        ApiResponse<Object> response =
                advice.handleException(new IllegalStateException("SQL failed at C:\\private\\db.sql"));

        assertThat(response.getCode()).isEqualTo(999);
        assertThat(response.getMessage()).isEqualTo("系统处理失败，请稍后重试");
        assertThat(response.getMessage()).doesNotContain("SQL", "private", "db.sql");
    }

    @Test
    void preservesBusinessErrorMessages() {
        ApiResponse<Object> response = advice.handleException(new BizException(403, "token不正确或失效"));
        ApiResponse<Object> slashMessage = advice.handleException(new BizException(400, "合同类型只支持电子/纸质合同"));

        assertThat(response.getCode()).isEqualTo(403);
        assertThat(response.getMessage()).isEqualTo("token不正确或失效");
        assertThat(slashMessage.getMessage()).isEqualTo("合同类型只支持电子/纸质合同");
    }

    @Test
    void hidesSensitiveDetailsInBusinessMessages() {
        String[] unsafeMessages = {
                "SQL: select * from users",
                "文件读取失败：/deploy/releases/template.docx",
                "文件读取失败：/invoice.docx",
                "文件读取失败：D:\\private\\template.docx",
                "导出失败\n\tat example.Export.write(Export.java:42)"
        };
        for (String message : unsafeMessages) {
            ApiResponse<Object> response = advice.handleException(new BizException(500, message));
            assertThat(response.getCode()).isEqualTo(500);
            assertThat(response.getMessage()).isEqualTo("系统处理失败，请稍后重试");
        }
    }

    @Test
    void preservesInputValidationMessages() {
        ApiResponse<Object> response = advice.handleException(new BizValidationException("缺少渠道信息"));

        assertThat(response.getCode()).isEqualTo(999);
        assertThat(response.getMessage()).isEqualTo("缺少渠道信息");
    }

    @Test
    void hidesUnverifiedArgumentExceptionDetails() {
        ApiResponse<Object> response = advice.handleException(
                new IllegalArgumentException("Unable to read C:\\private\\upload.xlsx"));

        assertThat(response.getCode()).isEqualTo(999);
        assertThat(response.getMessage()).isEqualTo("系统处理失败，请稍后重试");
        assertThat(advice.handleException(new InvalidPathException("C:\\private\\upload.xlsx", "Invalid path"))
                .getMessage()).isEqualTo("系统处理失败，请稍后重试");
        assertThat(advice.handleException(
                new BizValidationException("SQL: select * from company")).getMessage())
                .isEqualTo("系统处理失败，请稍后重试");
    }

    @Test
    void preservesParameterValidationMessages() {
        BindException exception = new BindException(new Object(), "request");
        exception.addError(new FieldError("request", "amount", "金额格式不正确"));

        ApiResponse<Object> response = advice.handleBindException(exception);
        assertThat(response.getCode()).isEqualTo(400);
        assertThat(response.getMessage()).isEqualTo("金额格式不正确");
    }

    @Test
    void hidesBindingExceptionDetails() {
        BindException exception = new BindException(new Object(), "request");
        exception.addError(new FieldError("request", "pageSize", "bad input", true, null, null,
                "Failed to bind: C:\\private\\db.sql"));

        assertThat(advice.handleBindException(exception).getMessage()).isEqualTo("参数格式不正确: pageSize");
    }
}
