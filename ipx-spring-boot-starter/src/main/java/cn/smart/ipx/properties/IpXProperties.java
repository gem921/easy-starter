package cn.smart.ipx.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = IpXProperties.PREFIX)
public class IpXProperties {

    public static final String PREFIX = "cn.smart.ipx";

    private boolean enable = true;
    private String databasePath;
    private List<String> trustedProxies = new ArrayList<String>();

    public boolean isEnable() {
        return enable;
    }

    public void setEnable(boolean enable) {
        this.enable = enable;
    }

    public String getDatabasePath() {
        return databasePath;
    }

    public void setDatabasePath(String databasePath) {
        this.databasePath = databasePath;
    }

    public List<String> getTrustedProxies() {
        return trustedProxies;
    }

    public void setTrustedProxies(List<String> trustedProxies) {
        this.trustedProxies = trustedProxies == null
                ? new ArrayList<String>()
                : new ArrayList<String>(trustedProxies);
    }
}
