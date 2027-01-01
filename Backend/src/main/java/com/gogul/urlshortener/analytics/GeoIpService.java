package com.gogul.urlshortener.analytics;

import java.io.File;
import java.net.InetAddress;
import java.net.UnknownHostException;

import com.maxmind.geoip2.DatabaseReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class GeoIpService implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(GeoIpService.class);
    private final DatabaseReader reader;

    public GeoIpService(@Value("${app.geoip.database-path:}") String databasePath) {
        DatabaseReader candidate = null;
        if (databasePath != null && !databasePath.isBlank()) {
            try {
                candidate = new DatabaseReader.Builder(new File(databasePath)).build();
            } catch (Exception exception) {
                log.warn("GeoLite2 database could not be opened; locations will be Unknown: {}", databasePath);
            }
        }
        reader = candidate;
    }

    public GeoLocation lookup(String ipAddress) {
        if (reader == null || ipAddress == null || ipAddress.isBlank() || isPrivateOrLocal(ipAddress)) return GeoLocation.unknown();
        try {
            var response = reader.city(InetAddress.getByName(ipAddress));
            return new GeoLocation(response.getCountry().getIsoCode(), response.getCountry().getName(), response.getCity().getName());
        } catch (Exception ignored) {
            return GeoLocation.unknown();
        }
    }

    private boolean isPrivateOrLocal(String value) {
        try {
            InetAddress address = InetAddress.getByName(value);
            return address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress() || address.isSiteLocalAddress();
        } catch (UnknownHostException exception) {
            return true;
        }
    }

    @Override
    public void close() throws Exception {
        if (reader != null) reader.close();
    }
}
