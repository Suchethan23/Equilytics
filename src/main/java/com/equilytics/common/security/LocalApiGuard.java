package com.equilytics.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.Set;

/** Defense in depth for the unauthenticated local workspace; not a replacement for user authentication. */
@Component
@org.springframework.core.annotation.Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE)
public class LocalApiGuard extends OncePerRequestFilter {
    private static final Set<String> HOSTS=Set.of("localhost:8080","127.0.0.1:8080","localhost","127.0.0.1");
    private static final Set<String> ORIGINS=Set.of("http://localhost:5173","http://127.0.0.1:5173","http://localhost:4173","http://127.0.0.1:4173","http://localhost:8080","http://127.0.0.1:8080");
    static boolean allowed(String host,String origin,String fetchSite) {
        return host!=null && HOSTS.contains(host.toLowerCase(java.util.Locale.ROOT)) &&
                (origin==null || ORIGINS.contains(origin)) && !"cross-site".equalsIgnoreCase(fetchSite);
    }
    @Override protected boolean shouldNotFilter(HttpServletRequest req) { return !req.getRequestURI().startsWith("/api/"); }
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain) throws ServletException,IOException {
        String remote=req.getRemoteAddr();
        if (!("127.0.0.1".equals(remote)||"::1".equals(remote)||"0:0:0:0:0:0:0:1".equals(remote)) ||
                !allowed(req.getHeader("Host"),req.getHeader("Origin"),req.getHeader("Sec-Fetch-Site"))) {
            res.setStatus(403);res.setContentType("application/problem+json");
            res.getWriter().write("{\"status\":403,\"title\":\"Forbidden\",\"detail\":\"Local workspace access only\"}");return;
        }
        res.setHeader("Cache-Control","no-store");res.setHeader("X-Content-Type-Options","nosniff");
        chain.doFilter(req,res);
    }
}
