package cn.smart.tokenx.interceptors;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.hutool.jwt.JWT;
import cn.hutool.jwt.JWTPayload;
import cn.hutool.jwt.JWTUtil;
import cn.hutool.jwt.JWTValidator;
import cn.hutool.jwt.signers.JWTSignerUtil;
import cn.smart.core.exception.BizException;
import cn.smart.core.model.UserSession;
import cn.smart.core.util.UserContext;
import cn.smart.tokenx.properties.TokenXProperty;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Date;

@Slf4j
public class TokenInterceptor implements HandlerInterceptor {
    private final TokenXProperty tokenXProperty;

    public TokenInterceptor(TokenXProperty tokenXProperty) {
        this.tokenXProperty = tokenXProperty;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        UserContext.remove();
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }

        String jwtKey = tokenXProperty.getKey();
        if (StrUtil.isBlank(jwtKey)) {
            BizException.throwBizException(500, "tokenx key未配置");
        }

        String token = resolveToken(request);
        if (StrUtil.isEmpty(token)) {
            throw new BizException(403, "token不能为空");
        }
        try {
            JWT jwt = JWTUtil.parseToken(token);
            JWTValidator validator = JWTValidator.of(jwt)
                    .validateAlgorithm(JWTSignerUtil.hs256(jwtKey.getBytes()));
            Date now = DateUtil.date();
            Date expiresAt = jwt.getPayloads().getDate(JWTPayload.EXPIRES_AT);
            if (expiresAt != null && expiresAt.before(now)) {
                throw new BizException(406, "token时间过期");
            }
            validator.validateDate(now);
            UserSession userSession = JSONUtil.toBean(jwt.getPayload().toString(), UserSession.class);
            UserContext.set(userSession);
            return true;
        } catch (BizException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.debug("token校验失败", ex);
            throw new BizException(403, "token不正确或失效");
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.remove();
    }

    private String resolveToken(HttpServletRequest request) {
        String token = request.getHeader(tokenXProperty.getHeaderName());
        if (StrUtil.isNotBlank(token)) {
            return token;
        }
        String authorization = request.getHeader(tokenXProperty.getAuthorizationHeaderName());
        String bearerPrefix = tokenXProperty.getBearerPrefix();
        if (StrUtil.isNotBlank(authorization) && StrUtil.isNotBlank(bearerPrefix)
                && StrUtil.startWithIgnoreCase(authorization, bearerPrefix)) {
            return StrUtil.subAfter(authorization, bearerPrefix, false);
        }
        return null;
    }
}
