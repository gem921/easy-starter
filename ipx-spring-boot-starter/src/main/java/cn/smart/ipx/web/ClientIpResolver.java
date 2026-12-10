package cn.smart.ipx.web;

import cn.smart.ipx.internal.IpAddressUtil;
import cn.smart.ipx.internal.IpCidrRange;

import javax.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

public class ClientIpResolver {

    private final List<IpCidrRange> trustedProxies;

    public ClientIpResolver(List<String> trustedProxyValues) {
        List<IpCidrRange> ranges = new ArrayList<IpCidrRange>();
        if (trustedProxyValues != null) {
            for (String value : trustedProxyValues) {
                ranges.add(new IpCidrRange(value));
            }
        }
        this.trustedProxies = Collections.unmodifiableList(ranges);
    }

    public String resolve(HttpServletRequest request) {
        String remoteAddress = request.getRemoteAddr();
        if (remoteAddress == null || remoteAddress.trim().isEmpty()) {
            return remoteAddress;
        }
        // 只有直接连接方属于可信代理时，才采用它提供的转发地址。
        if (!isTrusted(remoteAddress)) {
            return remoteAddress;
        }
        Enumeration<String> headers = request.getHeaders("X-Forwarded-For");
        List<String> forwardedAddresses = new ArrayList<>();
        while (headers != null && headers.hasMoreElements()) {
            Collections.addAll(forwardedAddresses, headers.nextElement().split(",", -1));
        }
        String currentAddress = remoteAddress;
        // 转发链按客户端到代理的顺序排列，因此从末尾向前逐跳回溯。
        for (int i = forwardedAddresses.size() - 1; i >= 0; i--) {
            if (!isTrusted(currentAddress)) {
                break;
            }
            String forwardedAddress = forwardedAddresses.get(i).trim();
            try {
                IpAddressUtil.parse(forwardedAddress);
            } catch (IllegalArgumentException ex) {
                return remoteAddress;
            }
            currentAddress = forwardedAddress;
        }
        return currentAddress;
    }

    private boolean isTrusted(String address) {
        for (IpCidrRange range : trustedProxies) {
            if (range.contains(address)) {
                return true;
            }
        }
        return false;
    }
}
