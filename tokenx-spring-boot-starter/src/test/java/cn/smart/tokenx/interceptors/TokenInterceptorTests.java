package cn.smart.tokenx.interceptors;

import cn.hutool.jwt.JWTPayload;
import cn.hutool.jwt.JWTUtil;
import cn.smart.core.exception.BizException;
import cn.smart.core.util.UserContext;
import cn.smart.tokenx.properties.TokenXProperty;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TokenInterceptorTests {
    private static final String TEST_KEY = "tokenx-signing-key-for-local-tests";

    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/test");
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final Object handler = new Object();
    private TokenInterceptor interceptor;

    @BeforeEach
    void setUp() {
        TokenXProperty properties = new TokenXProperty();
        properties.setKey(TEST_KEY);
        interceptor = new TokenInterceptor(properties);
    }

    @Test
    void expiredTokenReturns406() {
        request.addHeader("token", signToken(TEST_KEY, -60, null));

        assertThat(assertThrows(BizException.class, () -> interceptor.preHandle(request, response, handler))
                .getCode()).isEqualTo(406);
        assertThat(UserContext.get()).isNull();
    }

    @Test
    void invalidSignatureReturns403EvenIfExpirationHasPassed() {
        request.addHeader("token", signToken("unrelated-signing-key-for-local-tests", -60, null));

        assertThat(assertThrows(BizException.class, () -> interceptor.preHandle(request, response, handler))
                .getCode()).isEqualTo(403);
    }

    @Test
    void tokenThatIsNotYetValidReturns403() {
        request.addHeader("token", signToken(TEST_KEY, 120, 60L));

        assertThat(assertThrows(BizException.class, () -> interceptor.preHandle(request, response, handler))
                .getCode()).isEqualTo(403);
    }

    @Test
    void validTokenPopulatesAndClearsUserContext() throws Exception {
        request.addHeader("token", signToken(TEST_KEY, 120, null));

        try {
            assertThat(interceptor.preHandle(request, response, handler)).isTrue();
            assertThat(UserContext.get().getId()).isEqualTo(7);
        } finally {
            interceptor.afterCompletion(request, response, handler, null);
        }
        assertThat(UserContext.get()).isNull();
    }

    private String signToken(String key, long expiresIn, Long validIn) {
        long now = TimeUnit.MILLISECONDS.toSeconds(System.currentTimeMillis());
        Map<String, Object> claims = new HashMap<>();
        claims.put("id", 7);
        claims.put(JWTPayload.EXPIRES_AT, now + expiresIn);
        if (validIn != null) {
            claims.put(JWTPayload.NOT_BEFORE, now + validIn);
        }
        return JWTUtil.createToken(claims, key.getBytes());
    }
}
