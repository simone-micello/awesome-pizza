package com.awesomepizza.shared.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;

@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(SecurityProperties.class)
public class SecurityConfig {

    private static final String REALM_HEADER = "Basic realm=\"Awesome Pizza Kitchen\"";

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JsonMapper jsonMapper) {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/v1/orders").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/orders/**").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/api/v1/kitchen/**").hasRole("PIZZAIOLO")
                        .anyRequest().authenticated()
                )
                .httpBasic(basic -> basic.authenticationEntryPoint(unauthorizedEntryPoint(jsonMapper)))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(unauthorizedEntryPoint(jsonMapper))
                        .accessDeniedHandler(forbiddenHandler(jsonMapper))
                )
                .build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    public UserDetailsService userDetailsService(SecurityProperties properties, PasswordEncoder passwordEncoder) {
        SecurityProperties.Credentials kitchenCredentials = properties.pizzaiolo();
        UserDetails pizzaiolo = User.builder()
                .username(kitchenCredentials.username())
                .password(passwordEncoder.encode(kitchenCredentials.password()))
                .roles("PIZZAIOLO")
                .build();
        return new InMemoryUserDetailsManager(pizzaiolo);
    }

    private AuthenticationEntryPoint unauthorizedEntryPoint(JsonMapper jsonMapper) {
        return (request, response, authException) -> {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, REALM_HEADER);
            writeProblemDetail(
                    response,
                    jsonMapper,
                    HttpStatus.UNAUTHORIZED,
                    "unauthorized",
                    "Authentication required",
                    "Valid kitchen credentials are required to access this resource",
                    request.getRequestURI()
            );
        };
    }

    private AccessDeniedHandler forbiddenHandler(JsonMapper jsonMapper) {
        return (request, response, accessDeniedException) -> writeProblemDetail(
                response,
                jsonMapper,
                HttpStatus.FORBIDDEN,
                "forbidden",
                "Access denied",
                "You do not have the required role to access this resource",
                request.getRequestURI()
        );
    }

    private static void writeProblemDetail(
            HttpServletResponse response,
            JsonMapper jsonMapper,
            HttpStatus status,
            String typeSlug,
            String title,
            String detail,
            String instancePath
    ) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("urn:awesome-pizza:error:" + typeSlug));
        problem.setTitle(title);
        problem.setInstance(URI.create(instancePath));
        problem.setProperty("timestamp", Instant.now());

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        jsonMapper.writeValue(response.getOutputStream(), problem);
    }
}
