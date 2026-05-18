package cn.smart.tokenx.interceptors;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.exceptions.ValidateException;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.hutool.jwt.JWT;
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
        if(ObjectUtil.isEmpty(token)){
            BizException.throwBizException(403,"token不能为空");
        }
        //开始验证token
        boolean b = false;
        try {
            JWTValidator.of(token)
                    .validateAlgorithm(JWTSignerUtil.hs256(jwtKey.getBytes())) // 验证第3部分的签名是否正确
                    .validateDate(DateUtil.date()); //验证是否过期
            b=true;
        }
        catch (ValidateException ex){
            log.debug("token已过期", ex);
            BizException.throwBizException(406,"token时间过期");
        }
        catch (Exception ex){
            log.debug("token校验失败", ex);
        }
        if(b==false){
            //验证不通过
            BizException.throwBizException(403,"token不正确或失效");
        }
        //验证通过
        final JWT jwt = JWTUtil.parseToken(token);
        UserSession userSession = JSONUtil.toBean(jwt.getPayload().toString(), UserSession.class);
        UserContext.set(userSession); //把userSession 贴到当前线程的脑门上

        return  true;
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
