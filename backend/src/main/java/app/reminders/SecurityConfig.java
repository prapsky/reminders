package app.reminders;

import jakarta.servlet.http.HttpServletResponse;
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

@Configuration
class SecurityConfig {
    // default-src also covers the same-origin service worker and manifest
    private static final String CONTENT_SECURITY_POLICY =
            "default-src 'self'; base-uri 'none'; object-src 'none'; form-action 'self'; frame-ancestors 'none'";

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
