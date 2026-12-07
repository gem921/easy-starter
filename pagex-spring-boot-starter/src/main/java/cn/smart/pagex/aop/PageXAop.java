package cn.smart.pagex.aop;

import cn.smart.pagex.api.PageParam;
import cn.smart.pagex.properties.PageXProperty;
import com.github.pagehelper.PageHelper;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.*;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.servlet.http.HttpServletRequest;
import java.lang.reflect.Method;

@Aspect
@Slf4j
public class PageXAop {
    private final PageXProperty pageXProperty;

    public PageXAop(PageXProperty pageXProperty) {
        this.pageXProperty = pageXProperty;
    }

    //切点
    @Pointcut("@annotation(cn.smart.core.annotation.PageX)")
    public void point() {
    }

    @Around("point()")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {

        Integer pageNum = null;
        Integer pageSize = null;

        for (Object arg : joinPoint.getArgs()) {
            if (arg instanceof PageParam) {
                PageParam pageParam = (PageParam) arg;
                pageNum = pageParam.getPageNum();
                pageSize = pageParam.getPageSize();
                break;
            }
        }
        if (pageNum == null || pageSize == null) {
            for (Object arg : joinPoint.getArgs()) {
                if (arg == null) {
                    continue;
                }
                if (pageNum == null) {
                    pageNum = readIntegerProperty(arg, "getPageNum");
                }
                if (pageSize == null) {
                    pageSize = readIntegerProperty(arg, "getPageSize");
                }
                if (pageNum != null && pageSize != null) {
                    break;
                }
            }
        }

        if (pageNum == null || pageSize == null) {
            RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
            if (attributes instanceof ServletRequestAttributes) {
                HttpServletRequest request =
                        ((ServletRequestAttributes) attributes).getRequest();

                if (pageNum == null) {
                    String p = request.getParameter("pageNum");
                    if (p != null && !p.isEmpty()) {
                        pageNum = Integer.valueOf(p);
                    }
                }

                if (pageSize == null) {
                    String s = request.getParameter("pageSize");
                    if (s != null && !s.isEmpty()) {
                        pageSize = Integer.valueOf(s);
                    }
                }
            }
        }

        if (pageNum != null && pageSize != null) {
            pageNum = normalizePageNum(pageNum);
            pageSize = normalizePageSize(pageSize);
            PageHelper.startPage(pageNum, pageSize);
        }

        try {
            return joinPoint.proceed();
        } finally {
            PageHelper.clearPage();
        }
    }

    private Integer normalizePageNum(Integer pageNum) {
        if (pageNum == null || pageNum < 1) {
            return pageXProperty.getDefaultPageNum();
        }
        return pageNum;
    }

    private Integer normalizePageSize(Integer pageSize) {
        if (pageSize == null || pageSize < 1) {
            pageSize = pageXProperty.getDefaultPageSize();
        }
        int maxPageSize = pageXProperty.getMaxPageSize();
        if (maxPageSize > 0) {
            return Math.min(Math.max(1, pageSize), maxPageSize);
        }
        return pageSize;
    }

    private Integer readIntegerProperty(Object target, String methodName) {
        try {
            Method method = target.getClass().getMethod(methodName);
            Object value = method.invoke(target);
            if (value == null || value.toString().isEmpty()) {
                return null;
            }
            if (value instanceof Number) {
                return ((Number) value).intValue();
            }
            return Integer.valueOf(value.toString());
        } catch (Exception e) {
            log.debug("读取分页参数失败: {}#{}", target.getClass().getName(), methodName, e);
            return null;
        }
    }
}
