package cn.smart.ipx.api;

public class IpLocation {

    private final String ip;
    private final String countryCode;
    private final String country;
    private final String subdivision;
    private final String city;
    private final String postalCode;
    private final Double latitude;
    private final Double longitude;

    public IpLocation(String ip, String countryCode, String country, String subdivision,
                      String city, String postalCode, Double latitude, Double longitude) {
        this.ip = ip;
        this.countryCode = countryCode;
        this.country = country;
        this.subdivision = subdivision;
        this.city = city;
        this.postalCode = postalCode;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public String getIp() {
        return ip;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public String getCountry() {
        return country;
    }

    public String getSubdivision() {
        return subdivision;
    }

    public String getCity() {
        return city;
    }

    public String getPostalCode() {
        return postalCode;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }
}
