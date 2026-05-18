package cn.smart.pagex.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = PageXProperty.PAGE_PRE)
public class PageXProperty {
    public static final String PAGE_PRE = "cn.smart.pagex";
    public static final String LEGACY_PAGE_PRE = "cn.smart.pageX";

    private boolean enable;
    private int defaultPageNum = 1;
    private int defaultPageSize = 10;
    private int maxPageSize = 0;

}
