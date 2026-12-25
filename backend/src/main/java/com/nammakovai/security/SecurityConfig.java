package com.nammakovai.security;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/** Who may call which address. Every request passes through these rules first. */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private static final String AUTH_PATH = "/api/v1/auth/";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityErrorHandler errorHandler, RateLimiter limiter,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errorPages) throws Exception {
        return http
                // Right after we know who is asking.
                .addFilterAfter(new RequestLimitFilter(limiter, errorPages), AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(rules -> rules
                        // Internal forward to the error page; the original request was already checked.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        // Open to everyone:
                        .requestMatchers(HttpMethod.POST, AUTH_PATH + "register", AUTH_PATH + "login",
                                AUTH_PATH + "refresh", AUTH_PATH + "logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/categories", "/api/v1/cuisines",
                                "/api/v1/destinations", "/api/v1/restaurants", "/api/v1/places", "/api/v1/places/*",
                                "/api/v1/places/*/reviews", "/api/v1/areas", "/api/v1/areas/*",
                                "/api/v1/events", "/api/v1/events/*", "/media/**").permitAll()
                        .requestMatchers("/actuator/health/**").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        // Administrators only:
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        // Everything else needs a login. If we forget to add a rule for a new
                        // address, it is locked, not open.
                        .anyRequest().authenticated())
                .oauth2ResourceServer(server -> server
                        .bearerTokenResolver(bearerTokenResolver())
                        .authenticationEntryPoint(errorHandler)
                        .accessDeniedHandler(errorHandler)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(errorHandler)
                        .accessDeniedHandler(errorHandler))
                // The server remembers nothing between requests; the token says who you are.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // CSRF attacks abuse cookies that browsers send by themselves. Our API reads the
                // Authorization header, which browsers never add alone, and the one cookie we use
                // is SameSite=Strict, so other websites cannot trigger it.
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .build();
    }

    /** BCrypt is slow on purpose: 2^12 rounds make guessing stolen hashes very expensive. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    /**
     * Ignores access tokens on /auth/ addresses. An expired access token is exactly why
     * the app calls /auth/refresh, so it must not get the request rejected there.
     */
    private static BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver standard = new DefaultBearerTokenResolver();
        return request -> request.getRequestURI().startsWith(request.getContextPath() + AUTH_PATH)
                ? null
                : standard.resolve(request);
    }

    /** Turns "roles": ["ADMIN"] in the token into ROLE_ADMIN, the form hasRole("ADMIN") looks for. */
    private static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(AccessTokenService.ROLES_CLAIM);
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }
}
