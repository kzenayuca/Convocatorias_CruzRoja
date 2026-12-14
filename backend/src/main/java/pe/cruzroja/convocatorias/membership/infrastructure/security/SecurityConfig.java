package pe.cruzroja.convocatorias.membership.infrastructure.security;

import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration configuration)
            throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, JdbcUserDetailsService users) throws Exception {
        org.springframework.security.web.AuthenticationEntryPoint unauthorized =
                (request, response, exception) -> {
                    new BearerTokenAuthenticationEntryPoint()
                            .commence(request, response, exception);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write("{\"mensaje\":\"Inicie sesión para continuar.\"}");
                };
        return http.csrf(csrf -> csrf.disable())
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .logout(logout -> logout.disable())
                .oauth2ResourceServer(
                        oauth ->
                                oauth.authenticationEntryPoint(unauthorized)
                                        .jwt(
                                                jwt ->
                                                        jwt.jwtAuthenticationConverter(
                                                                token -> {
                                                                    UUID id;
                                                                    try {
                                                                        id =
                                                                                UUID.fromString(
                                                                                        token
                                                                                                .getSubject());
                                                                    } catch (IllegalArgumentException
                                                                            | NullPointerException
                                                                                    error) {
                                                                        throw new OAuth2AuthenticationException(
                                                                                "invalid_token");
                                                                    }
                                                                    // No se confían roles antiguos
                                                                    // del token: se comprueba la
                                                                    // cuenta actual.
                                                                    var current =
                                                                            users.loadById(id);
                                                                    if (current == null
                                                                            || !current
                                                                                    .isEnabled()) {
                                                                        throw new OAuth2AuthenticationException(
                                                                                "invalid_token");
                                                                    }
                                                                    return UsernamePasswordAuthenticationToken
                                                                            .authenticated(
                                                                                    current,
                                                                                    null,
                                                                                    current
                                                                                            .getAuthorities());
                                                                })))
                .authorizeHttpRequests(
                        auth ->
                                auth.requestMatchers(
                                                "/api/v1/health",
                                                "/api/v1/auth/login",
                                                "/api/v1/auth/register")
                                        .permitAll()
                                        .requestMatchers(
                                                "/swagger-ui.html",
                                                "/swagger-ui/**",
                                                "/v3/api-docs",
                                                "/v3/api-docs/**",
                                                "/v3/api-docs.yaml")
                                        .permitAll()
                                        .requestMatchers("/api/v1/inventory/**")
                                        .hasRole("JEFATURA")
                                        .anyRequest()
                                        .authenticated())
                .exceptionHandling(
                        errors ->
                                errors.authenticationEntryPoint(unauthorized)
                                        .accessDeniedHandler(
                                                (request, response, exception) -> {
                                                    new BearerTokenAccessDeniedHandler()
                                                            .handle(request, response, exception);
                                                    response.setContentType(
                                                            "application/json;charset=UTF-8");
                                                    response.getWriter()
                                                            .write(
                                                                    "{\"mensaje\":\"No tiene permiso para esta operación.\"}");
                                                }))
                .build();
    }
}
