package cn.smart.ipx.internal;

import java.net.InetAddress;

public class IpCidrRange {

    private final byte[] network;
    private final int prefixLength;

    public IpCidrRange(String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("可信代理配置不能为空");
        }
        String[] parts = value.trim().split("/", -1);
        if (parts.length > 2) {
            throw new IllegalArgumentException("可信代理网段格式不正确: " + value);
        }
        InetAddress address = IpAddressUtil.parse(parts[0]);
        this.network = address.getAddress();
        int maxPrefix = network.length * 8;
        try {
            this.prefixLength = parts.length == 1
                    ? maxPrefix
                    : Integer.parseInt(parts[1]);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("可信代理网段格式不正确: " + value, ex);
        }
        if (prefixLength < 0 || prefixLength > maxPrefix) {
            throw new IllegalArgumentException("可信代理网段掩码超出范围: " + value);
        }
        maskNetwork();
    }

    public boolean contains(String value) {
        InetAddress candidate;
        try {
            candidate = IpAddressUtil.parse(value);
        } catch (IllegalArgumentException ex) {
            return false;
        }
        byte[] address = candidate.getAddress();
        if (address.length != network.length) {
            return false;
        }
        // 先比较完整字节；前缀不是 8 的倍数时，再比较剩余的高位。
        int wholeBytes = prefixLength / 8;
        int remainingBits = prefixLength % 8;
        for (int i = 0; i < wholeBytes; i++) {
            if (network[i] != address[i]) {
                return false;
            }
        }
        if (remainingBits == 0) {
            return true;
        }
        int mask = 0xFF << (8 - remainingBits);
        return (network[wholeBytes] & mask) == (address[wholeBytes] & mask);
    }

    private void maskNetwork() {
        // 清除网段地址中的主机位，统一成网络地址后再进行比较。
        int wholeBytes = prefixLength / 8;
        int remainingBits = prefixLength % 8;
        if (remainingBits > 0) {
            network[wholeBytes] = (byte) (network[wholeBytes] & (0xFF << (8 - remainingBits)));
            wholeBytes++;
        }
        for (int i = wholeBytes; i < network.length; i++) {
            network[i] = 0;
        }
    }
}
