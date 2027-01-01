package com.gogul.urlshortener.service;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name="HEALTH_CHECKS_ENABLED",havingValue="true")
public class HealthWorker {
    private final JdbcTemplate db;
    private final Set<String> hosts;

    public HealthWorker(JdbcTemplate db,@Value("${HEALTH_ALLOWED_HOSTS:}") String allowed) {
        this.db=db;
        hosts=new HashSet<>(Arrays.asList(allowed.toLowerCase(Locale.ROOT).split(",")));
    }

    static boolean publicAddress(InetAddress addr) {
        if (!(addr instanceof Inet4Address) || addr.isSiteLocalAddress() || addr.isLinkLocalAddress()
                || addr.isAnyLocalAddress() || addr.isLoopbackAddress() || addr.isMulticastAddress()) return false;
        byte[] ip=addr.getAddress();
        int a=ip[0]&255,b=ip[1]&255;
        return a>0 && a<224 && !(a==100 && b>=64 && b<128)
                && !(a==192 && (b==0 || b==88)) && !(a==198 && (b==18 || b==19 || b==51))
                && !(a==203 && b==0);
    }

    // Connect to the checked address directly. TLS authenticates the original hostname.
    private int check(URI uri) throws IOException {
        String host=uri.getHost();
        if (!"https".equalsIgnoreCase(uri.getScheme()) || host==null || !hosts.contains(host.toLowerCase(Locale.ROOT))
                || uri.getRawUserInfo()!=null || (uri.getPort()!=-1 && uri.getPort()!=443))
            throw new SecurityException();
        var addresses=InetAddress.getAllByName(host);
        for (var address:addresses) if (!publicAddress(address)) throw new SecurityException();
        var factory=(SSLSocketFactory)SSLSocketFactory.getDefault();
        try (var raw=new Socket(Proxy.NO_PROXY)) {
            raw.connect(new InetSocketAddress(addresses[0],443),2000);
            raw.setSoTimeout(3000);
            try(var tls=(SSLSocket)factory.createSocket(raw,host,443,true)) {
                tls.setSoTimeout(3000);
                var params=tls.getSSLParameters();
                params.setEndpointIdentificationAlgorithm("HTTPS");
                tls.setSSLParameters(params);
                tls.startHandshake();
                String path=URI.create(uri.toASCIIString()).getRawPath();
                if (path.isEmpty()) path="/";
                String request="HEAD "+path+" HTTP/1.1\r\nHost: "+host+"\r\nConnection: close\r\n\r\n";
                tls.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
                String status=new String(tls.getInputStream().readNBytes(12),StandardCharsets.US_ASCII);
                if (!status.matches("HTTP/1[.]([01]) [1-5][0-9]{2}")) throw new IOException();
                return Integer.parseInt(status.substring(9));
            }
        }
    }

    @Scheduled(fixedDelayString="${HEALTH_INTERVAL_MS:60000}",scheduler="healthScheduler")
    public void run() {
        var row=db.queryForList("""
            WITH due AS (
              SELECT link_id,original_url FROM link_health JOIN urls ON id=link_id
              WHERE deleted_at IS NULL AND next_check<=now() AND seeded_at IS NULL AND password_hash IS NULL
                AND (expires_at IS NULL OR expires_at>now())
              ORDER BY next_check LIMIT 1 FOR UPDATE OF link_health SKIP LOCKED
            )
            UPDATE link_health h SET next_check=now()+interval '1 day' FROM due d
            WHERE h.link_id=d.link_id RETURNING h.link_id,d.original_url
            """);
        for (var item:row) {
            Integer status=null;
            String outcome;
            try {
                status=check(URI.create((String)item.get("original_url")));
                outcome=status<300?"available":status<400?"redirect not followed":"http error";
            } catch(SecurityException | IllegalArgumentException blocked) { outcome="outside policy"; }
              catch(IOException network) { outcome="unreachable"; }
            db.update("UPDATE link_health SET checked_at=now(),status=?,outcome=? WHERE link_id=?",
                    status,outcome,item.get("link_id"));
        }
    }
}
