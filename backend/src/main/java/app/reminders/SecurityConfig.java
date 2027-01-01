package app.reminders;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.header.HeaderWriterFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
class SecurityConfig {
    // default-src also covers the same-origin service worker and manifest
    private static final String CONTENT_SECURITY_POLICY =
            "default-src 'self'; base-uri 'none'; object-src 'none'; form-action 'self'; frame-ancestors 'none'";

    /**
     * A cookie value that is not a session id is no session. Looked up, one with U+0000 fails in PostgreSQL. A wrapper
     * around Boot's serializer keeps the server.servlet.session.cookie.* settings.
     */
    @Bean
    static BeanPostProcessor onlySessionIds() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String name) {
                if (!(bean instanceof CookieSerializer cookies)) {
                    return bean;
                }
                return new CookieSerializer() {
                    @Override
                    public void writeCookieValue(CookieValue value) {
                        cookies.writeCookieValue(value);
                    }

                    @Override
                    public List<String> readCookieValues(HttpServletRequest request) {
                        return cookies.readCookieValues(request).stream()
                                .filter(id -> id.matches("[0-9a-f-]{36}")) // Spring Session's ids are UUIDs
                                .toList();
                    }
                };
            }
        };
    }

    /** No API path takes an upload, also one that reads no body. Runs after the login and CSRF checks. */
    @Bean
    WebMvcConfigurer noUploads() {
        var refuse = new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
                    throws IOException {
                String type = request.getContentType();
                if (type == null || !type.regionMatches(true, 0, "multipart/", 0, 10)) {
                    return true;
                }
                response.sendError(HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE);
                return false;
            }
        };
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(refuse).addPathPatterns("/api/**");
            }
        };
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, AccountUseCase accounts) throws Exception {
        return http
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/account", "/api/session",
                                "/api/password-reset-requests", "/api/password-resets").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll()) // the site's static files: the sign-in page must load signed out
                .addFilterAfter(new BodyLimitFilter(), HeaderWriterFilter.class) // so a 413 has the headers too
                // before the request is let in or refused, and after CSRF, which needs no database
                .addFilterBefore(new OldPasswordFilter(accounts), AuthorizationFilter.class)
                .csrf(c -> c.spa())
                .exceptionHandling(e -> e.authenticationEntryPoint(
                        (request, response, failure) -> response.sendError(HttpServletResponse.SC_UNAUTHORIZED)))
                .headers(h -> h
                        .contentSecurityPolicy(p -> p.policyDirectives(CONTENT_SECURITY_POLICY))
                        .referrerPolicy(r -> r.policy(ReferrerPolicy.NO_REFERRER))) // reset links carry a token
                .requestCache(c -> c.disable()) // no session for a visitor who is only refused
                .logout(l -> l.disable()) // signing out is DELETE /api/session
                .build();
    }
}
