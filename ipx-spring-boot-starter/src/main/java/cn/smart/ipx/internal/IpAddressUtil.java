package cn.smart.ipx.internal;

import java.net.InetAddress;
import java.net.UnknownHostException;

public final class IpAddressUtil {

    private IpAddressUtil() {
    }

    public static InetAddress parse(String value) {
        if (value == null) {
            throw new IllegalArgumentException("IP 地址不能为空");
        }
        String ip = value.trim();
        if (ip.isEmpty() || ip.length() > 45 || ip.indexOf('%') >= 0) {
            throw new IllegalArgumentException("IP 地址格式不正确: " + value);
        }
        if (ip.indexOf(':') >= 0) {
            if (!ip.matches("[0-9a-fA-F:.]+")) {
                throw new IllegalArgumentException("IP 地址格式不正确: " + value);
            }
            try {
                return InetAddress.getByName(ip);
            } catch (UnknownHostException ex) {
                throw new IllegalArgumentException("IP 地址格式不正确: " + value, ex);
            }
        }
        String[] parts = ip.split("\\.", -1);
        if (parts.length != 4) {
            throw new IllegalArgumentException("IP 地址格式不正确: " + value);
        }
        byte[] bytes = new byte[4];
        for (int i = 0; i < parts.length; i++) {
            if (!parts[i].matches("[0-9]{1,3}")) {
                throw new IllegalArgumentException("IP 地址格式不正确: " + value);
            }
            int octet;
            try {
                octet = Integer.parseInt(parts[i]);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("IP 地址格式不正确: " + value, ex);
            }
            if (octet > 255) {
                throw new IllegalArgumentException("IP 地址格式不正确: " + value);
            }
            bytes[i] = (byte) octet;
        }
        try {
            return InetAddress.getByAddress(bytes);
        } catch (UnknownHostException ex) {
            throw new IllegalArgumentException("IP 地址格式不正确: " + value, ex);
        }
    }
}
