package cn.smart.ipx.autoconfigure;

import cn.smart.ipx.api.IpLocationProvider;
import cn.smart.ipx.internal.MaxMindIpLocationProvider;
import cn.smart.ipx.properties.IpXProperties;
import com.maxmind.db.Reader;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

@Configuration(proxyBeanMethods = false)
@AutoConfigureAfter(IpXAutoConfiguration.class)
@ConditionalOnClass(Reader.class)
@ConditionalOnProperty(prefix = IpXProperties.PREFIX, name = "enable", havingValue = "true", matchIfMissing = true)
public class IpLocationProviderAutoConfiguration {

    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean(IpLocationProvider.class)
    @ConditionalOnProperty(prefix = IpXProperties.PREFIX, name = "database-path")
    public MaxMindIpLocationProvider maxMindIpLocationProvider(IpXProperties properties) throws IOException {
        String databasePath = properties.getDatabasePath();
        if (databasePath == null || databasePath.trim().isEmpty()) {
            throw new IllegalArgumentException("cn.smart.ipx.database-path 不能为空");
        }
        File databaseFile = new File(databasePath);
        if (!databaseFile.isFile()) {
            throw new FileNotFoundException("IP 数据库文件不存在: " + databaseFile.getAbsolutePath());
        }
        Reader reader = new Reader(databaseFile);
        String databaseType = reader.getMetadata().getDatabaseType();
        if (!databaseType.endsWith("-City") && !databaseType.endsWith("-Country")) {
            reader.close();
            throw new IllegalArgumentException("IP 数据库必须是 MaxMind City 或 Country 格式: " + databaseType);
        }
        return new MaxMindIpLocationProvider(reader);
    }
}
