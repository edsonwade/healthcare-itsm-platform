package com.itsupport.commandcenter.config.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.itsupport.commandcenter.identity.application.AuthProperties;
import com.itsupport.commandcenter.identity.infrastructure.JwtAccessTokenIssuer;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.savedrequest.NullRequestCache;

/**
 * Stateless filter chain (ADR-019, SECURITY_ARCHITECTURE.md §2–§4).
 *
 * <ul>
 *   <li>Every {@code /api/**} request needs a valid ES256 Bearer access token, except sign-in,
 *       refresh, sign-out (they work with the refresh cookie and check Origin + header themselves)
 *       and the health endpoint. Anything else is denied.</li>
 *   <li>No HTTP session, no saved request, no form or basic login, no CSRF token (no ambient
 *       credential reaches the API: the access token is a header; the cookie endpoints are guarded).</li>
 *   <li>While {@code pwd_change_required} is true only {@code /auth/password}, {@code /auth/me} and
 *       {@code /auth/logout} answer; everything else is 403.</li>
 *   <li>{@code VIEWER} is read-only: requests other than GET/HEAD need {@code OWNER} or {@code ANALYST}.
 *       Owner-only services add {@code @PreAuthorize("hasRole('OWNER')")}.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
@EnableConfigurationProperties(AuthProperties.class)
public class SecurityConfig {

    static final String AUTH = "/api/v1/auth";
    /** Endpoints that use the refresh cookie: a Bearer header there is ignored by the filter. */
    private static final Set<String> COOKIE_ENDPOINTS = Set.of(AUTH + "/login", AUTH + "/refresh", AUTH + "/logout");

    private static final String CONTENT_SECURITY_POLICY =
            "default-src 'self'; img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'";

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, AuthProperties properties, ObjectMapper objectMapper)
            throws Exception {
        ProblemSecurityHandlers problems = new ProblemSecurityHandlers(objectMapper);
        AuthorizationManager<RequestAuthorizationContext> passwordChanged = new PasswordChangedAuthorization();
        AuthorizationManager<RequestAuthorizationContext> writer = AuthorizationManagers.allOf(passwordChanged,
                AuthorityAuthorizationManager.hasAnyRole("OWNER", "ANALYST"));

        http
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .rememberMe(AbstractHttpConfigurer::disable)
                .anonymous(anonymous -> { })
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.requestCache(new NullRequestCache()))
                .exceptionHandling(errors -> errors.authenticationEntryPoint(problems).accessDeniedHandler(problems))
                .oauth2ResourceServer(resource -> resource
                        .bearerTokenResolver(bearerTokenResolver())
                        .authenticationEntryPoint(problems)
                        .accessDeniedHandler(problems)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY))
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.SAME_ORIGIN))
                        .frameOptions(frame -> frame.deny())
                        .addHeaderWriter(new StaticHeadersWriter("Permissions-Policy",
                                "camera=(), microphone=(), geolocation=(), payment=()")))
                .authorizeHttpRequests(requests -> {
                    requests.requestMatchers(HttpMethod.POST, COOKIE_ENDPOINTS.toArray(String[]::new)).permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/v1/health").permitAll();
                    if (properties.publicApiDocs()) {
                        requests.requestMatchers(HttpMethod.GET, "/api/docs", "/api/docs/**", "/swagger-ui/**")
                                .permitAll();
                    }
                    requests.requestMatchers(HttpMethod.POST, AUTH + "/password").authenticated()
                            .requestMatchers(HttpMethod.GET, AUTH + "/me").authenticated()
                            .requestMatchers(HttpMethod.GET, "/api/**").access(passwordChanged)
                            .requestMatchers(HttpMethod.HEAD, "/api/**").access(passwordChanged)
                            .requestMatchers("/api/**").access(writer)
                            .anyRequest().denyAll();
                });
        return http.build();
    }

    /** Header only (never a query or form parameter); ignored on the cookie endpoints. */
    private static BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver header = new DefaultBearerTokenResolver();
        header.setAllowUriQueryParameter(false);
        header.setAllowFormEncodedBodyParameter(false);
        return (HttpServletRequest request) -> COOKIE_ENDPOINTS.contains(request.getRequestURI())
                ? null
                : header.resolve(request);
    }

    /** {@code roles} claim → {@code ROLE_*} authorities; principal name = {@code sub} (user id). */
    private static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName(JwtAccessTokenIssuer.CLAIM_ROLES);
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }
}
