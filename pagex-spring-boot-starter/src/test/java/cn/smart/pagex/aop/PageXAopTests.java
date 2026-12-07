package cn.smart.pagex.aop;

import cn.smart.pagex.api.PageParam;
import cn.smart.pagex.properties.PageXProperty;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PageXAopTests {

    @Test
    void appliesMaximumToDefaultPageSize() throws Throwable {
        PageXProperty properties = new PageXProperty();
        properties.setDefaultPageSize(10);
        properties.setMaxPageSize(5);

        Page<?> page = pageDuringQuery(properties, 0);

        assertThat(page.getPageSize()).isEqualTo(5);
        assertThat(PageHelper.getLocalPage()).isNull();
    }

    @Test
    void doesNotStartPagingWhenPageSizeIsMissing() throws Throwable {
        assertThat(pageDuringQuery(new PageXProperty(), null)).isNull();
    }

    private Page<?> pageDuringQuery(PageXProperty properties, Integer pageSize) throws Throwable {
        PageParam pageParam = mock(PageParam.class);
        when(pageParam.getPageNum()).thenReturn(1);
        when(pageParam.getPageSize()).thenReturn(pageSize);
        ProceedingJoinPoint query = mock(ProceedingJoinPoint.class);
        when(query.getArgs()).thenReturn(new Object[]{pageParam});
        when(query.proceed()).thenAnswer(invocation -> PageHelper.getLocalPage());
        return (Page<?>) new PageXAop(properties).around(query);
    }
}
