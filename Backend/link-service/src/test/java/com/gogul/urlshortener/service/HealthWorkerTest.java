package com.gogul.urlshortener.service;

import java.net.InetAddress;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class HealthWorkerTest {
    @Test void restrictsNetworksWithoutIssuingRequests() throws Exception {
        for (String ip:new String[]{"127.0.0.1","10.1.1.1","172.16.2.2","192.168.0.1","169.254.169.254",
                "100.64.0.1","198.18.0.1","0.0.0.0","224.0.0.1","::1","fc00::1","ff02::1"})
            assertThat(HealthWorker.publicAddress(InetAddress.getByName(ip))).as(ip).isFalse();
        assertThat(HealthWorker.publicAddress(InetAddress.getByName("1.1.1.1"))).isTrue();
    }
}
