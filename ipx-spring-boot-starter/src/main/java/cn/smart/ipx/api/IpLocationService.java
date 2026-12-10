package cn.smart.ipx.api;

import cn.smart.ipx.internal.IpAddressUtil;

import java.io.IOException;
import java.util.Optional;

public class IpLocationService {

    private final IpLocationProvider provider;

    public IpLocationService(IpLocationProvider provider) {
        this.provider = provider;
    }

    public Optional<IpLocation> lookup(String ip) throws IOException {
        return provider.lookup(IpAddressUtil.parse(ip));
    }
}
