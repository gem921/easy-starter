package cn.smart.ipx.internal;

import cn.smart.ipx.api.IpLocation;
import cn.smart.ipx.api.IpLocationProvider;
import com.maxmind.db.Reader;

import java.io.IOException;
import java.net.InetAddress;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class MaxMindIpLocationProvider implements IpLocationProvider, AutoCloseable {

    private final Reader reader;

    public MaxMindIpLocationProvider(Reader reader) {
        this.reader = reader;
    }

    @Override
    public Optional<IpLocation> lookup(InetAddress address) throws IOException {
        // IPv4 数据库无法查询 IPv6 地址，直接返回空结果。
        if (address.getAddress().length == 16 && reader.getMetadata().getIpVersion() == 4) {
            return Optional.empty();
        }
        Map<?, ?> record = reader.get(address, Map.class);
        if (record == null) {
            return Optional.empty();
        }
        Map<?, ?> country = asMap(record.get("country"));
        Map<?, ?> location = asMap(record.get("location"));
        return Optional.of(new IpLocation(
                address.getHostAddress(),
                text(country.get("iso_code")),
                name(country),
                name(lastSubdivision(record.get("subdivisions"))),
                name(asMap(record.get("city"))),
                text(asMap(record.get("postal")).get("code")),
                coordinate(location.get("latitude")),
                coordinate(location.get("longitude"))
        ));
    }

    private Map<?, ?> lastSubdivision(Object value) {
        if (value instanceof List<?>) {
            List<?> subdivisions = (List<?>) value;
            if (!subdivisions.isEmpty()) {
                // 多级行政区按层级排列，取最后一级作为最具体的区域。
                return asMap(subdivisions.get(subdivisions.size() - 1));
            }
        }
        return Collections.emptyMap();
    }

    private String name(Map<?, ?> record) {
        Map<?, ?> names = asMap(record.get("names"));
        String chinese = text(names.get("zh-CN"));
        // 数据库没有中文名称时回退到英文名称。
        return chinese == null ? text(names.get("en")) : chinese;
    }

    private Map<?, ?> asMap(Object value) {
        return value instanceof Map<?, ?> ? (Map<?, ?>) value : Collections.emptyMap();
    }

    private String text(Object value) {
        return value instanceof String ? (String) value : null;
    }

    private Double coordinate(Object value) {
        return value instanceof Number ? ((Number) value).doubleValue() : null;
    }

    @Override
    public void close() throws IOException {
        reader.close();
    }
}
