package com.gogul.urlshortener.config;

import java.io.IOException;
import java.net.*;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@ConditionalOnProperty(name="LOCAL_GATEWAY_HOST")
public class GatewayFilter extends OncePerRequestFilter {
    private final String gateway;
    private volatile String trusted="";
    private volatile long refresh;

    public GatewayFilter(@Value("${LOCAL_GATEWAY_HOST}") String gateway) {
        this.gateway=gateway;
    }

    private String address() {
        if (System.currentTimeMillis()>=refresh) {
            try { trusted=InetAddress.getByName(gateway).getHostAddress(); }
            catch (UnknownHostException ignored) { trusted=""; }
            refresh=System.currentTimeMillis()+15000;
        }
        return trusted;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
            throws IOException,ServletException {
        String ip=req.getHeader("X-Forwarded-For");
        if (ip!=null && ip.matches("[0-9a-fA-F:.]{3,45}") && req.getRemoteAddr().equals(address())) {
            chain.doFilter(new HttpServletRequestWrapper(req) {
                @Override public String getRemoteAddr() { return ip; }
            },res);
        } else chain.doFilter(req,res);
    }
}
