package com.equilytics.account;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.LogoutFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.time.Duration;
import java.util.Set;

@Configuration(proxyBeanMethods=false)
@EnableWebSecurity
class AccountSecurity {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); }
    @Bean SecurityFilterChain workspaceSecurity(HttpSecurity http, AccountService accounts, PasswordEncoder encoder,
            @Value("${equilytics.accounts.shared-market-data:false}") boolean shared) throws Exception {
        var provider = new DaoAuthenticationProvider(accounts);
        provider.setPasswordEncoder(encoder);
        http.authenticationProvider(provider)
            .requestCache(c -> c.disable())
            .exceptionHandling(e -> e.authenticationEntryPoint((req,res,ex)->problem(res,401,"Authentication required"))
                .accessDeniedHandler((req,res,ex)->problem(res,403,"Access denied or CSRF token invalid")))
            .authorizeHttpRequests(a -> {
                a.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                 .requestMatchers(HttpMethod.GET,"/api/auth/csrf","/api/auth/session").permitAll()
                 .requestMatchers(HttpMethod.POST,"/api/auth/login","/api/auth/register").permitAll()
                 .requestMatchers("/api/admin/**","/api/market-data/**","/api/instruments/**","/api/stocks/*/quote").hasRole("ADMIN")
                 .requestMatchers(HttpMethod.GET,"/api/stocks","/api/stocks/search","/api/stocks/*","/api/stocks/*/analysis","/api/stocks/*/advanced-analysis","/api/stocks/*/candles","/api/stocks/*/candles/latest","/api/stocks/*/candles/latest-time").hasAnyRole(shared ? new String[]{"ADMIN","USER"}:new String[]{"ADMIN"})
                 .requestMatchers("/api/stocks","/api/stocks/**").hasRole("ADMIN")
                 .requestMatchers("/api/me/**").authenticated()
                 .anyRequest().denyAll();
            })
            // Default session-backed CSRF protection is intentionally retained, including login/logout.
            .formLogin(f -> f.loginPage("/login").loginProcessingUrl("/api/auth/login").usernameParameter("email")
                .successHandler((req,res,auth)->res.setStatus(204))
                .failureHandler((req,res,ex)->problem(res,401,"Invalid email or password")))
            .logout(l -> l.logoutUrl("/api/auth/logout").invalidateHttpSession(true).clearAuthentication(true)
                .deleteCookies("EQSESSION").logoutSuccessHandler((req,res,auth)->res.setStatus(204)))
            .sessionManagement(s -> s.sessionFixation(f -> f.changeSessionId()))
            .addFilterBefore(new AttemptFilter(),UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(new SessionValidityFilter(accounts),LogoutFilter.class);
        return http.build();
    }
    static void problem(HttpServletResponse res,int status,String detail) throws IOException {
        res.setStatus(status); res.setContentType("application/problem+json"); res.setHeader("Cache-Control","no-store");
        // Only fixed server-authored strings are passed here.
        res.getWriter().write("{\"status\":"+status+",\"detail\":\""+detail+"\"}");
    }
    private static final class SessionValidityFilter extends OncePerRequestFilter {
        private final AccountService accounts;
        SessionValidityFilter(AccountService accounts) { this.accounts=accounts; }
        @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain) throws ServletException,IOException {
            var auth=SecurityContextHolder.getContext().getAuthentication();
            String expected=req.getHeader("X-Equilytics-User");
            if (expected!=null && (!(auth!=null && auth.getPrincipal() instanceof AccountPrincipal p) || !Long.toString(p.id()).equals(expected))) {
                problem(res,401,"Account changed; sign in again"); return;
            }
            if (auth!=null && auth.getPrincipal() instanceof AccountPrincipal p) {
                var session=req.getSession(false);
                if (session==null || System.currentTimeMillis()-session.getCreationTime()>Duration.ofHours(12).toMillis() || !accounts.current(p)) {
                    SecurityContextHolder.clearContext(); if(session!=null) session.invalidate();
                    problem(res,401,"Session expired; sign in again"); return;
                }
            }
            chain.doFilter(req,res);
        }
    }
    // Bounded single-instance abuse control; not a distributed production limiter.
    private static final class AttemptFilter extends OncePerRequestFilter {
        private final AttemptBudget budget=new AttemptBudget();
        @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain) throws ServletException,IOException {
            String path=req.getRequestURI().substring(req.getContextPath().length());
            if ("POST".equals(req.getMethod()) && Set.of("/api/auth/login","/api/auth/register","/api/me/password","/api/admin/users").contains(path)) {
                String key=path;
                if (path.equals("/api/auth/login")) {
                    try { key=path+":"+AccountRules.email(req.getParameter("email")); }
                    catch(IllegalArgumentException ex) { key=path+":invalid"; }
                } else {
                    var auth=SecurityContextHolder.getContext().getAuthentication();
                    if(auth!=null && auth.getPrincipal() instanceof AccountPrincipal p) key=path+":"+p.id();
                }
                if (!budget.take(key,System.nanoTime())) { res.setHeader("Retry-After","300"); problem(res,429,"Too many account attempts; try again later"); return; }
                if (path.equals("/api/auth/login") && !AccountRules.loginPasswordAllowed(req.getParameter("password"))) { problem(res,401,"Invalid email or password"); return; }
            }
            chain.doFilter(req,res);
        }
    }
}
