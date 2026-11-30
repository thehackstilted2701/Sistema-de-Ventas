package com.proyecto5.ventas.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Los endpoints administrativos siguen disponibles solo desde localhost. */
@Component
@Order(1)
public class AccesoLocalFilter implements Filter {
    @Value("${ventas.mobile.token:}")
    private String mobileToken;

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse res = (HttpServletResponse) response;
        String path = req.getRequestURI();
        if (path.startsWith("/api/mobile/")) {
            if (mobileToken == null || mobileToken.isBlank()) {
                res.sendError(503, "Configurar VENTAS_MOBILE_TOKEN en el servidor");
                return;
            }
            String token = req.getHeader("X-API-Key");
            if (token == null || !MessageDigest.isEqual(
                    mobileToken.getBytes(StandardCharsets.UTF_8),
                    token.getBytes(StandardCharsets.UTF_8))) {
                res.sendError(401, "Token de acceso incorrecto");
                return;
            }
        } else {
            String ip = req.getRemoteAddr();
            boolean local = "127.0.0.1".equals(ip) || "::1".equals(ip)
                    || "0:0:0:0:0:0:0:1".equals(ip) || "::ffff:127.0.0.1".equalsIgnoreCase(ip);
            if (!local) {
                res.sendError(403, "La administracion web solo es local");
                return;
            }
            // Protección básica frente a formularios POST desde un sitio externo.
            // No sustituye Spring Security/CSRF para una implementación pública.
            if ("POST".equalsIgnoreCase(req.getMethod())) {
                String sitio = req.getHeader("Sec-Fetch-Site");
                String origen = req.getHeader("Origin");
                String esperado = req.getScheme()+"://"+req.getServerName()+":"+req.getServerPort();
                if ("cross-site".equalsIgnoreCase(sitio)
                        || (origen != null && !origen.equalsIgnoreCase(esperado))) {
                    res.sendError(403, "Solicitud desde un origen externo bloqueada");
                    return;
                }
            }
        }
        chain.doFilter(request, response);
    }
}
