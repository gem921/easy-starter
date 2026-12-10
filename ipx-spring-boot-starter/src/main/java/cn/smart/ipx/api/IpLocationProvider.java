package cn.smart.ipx.api;

import java.io.IOException;
import java.net.InetAddress;
import java.util.Optional;

public interface IpLocationProvider {

    Optional<IpLocation> lookup(InetAddress address) throws IOException;
}
