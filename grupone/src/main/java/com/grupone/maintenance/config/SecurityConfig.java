package com.grupone.maintenance.config;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
public class SecurityConfig {

    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/actuator/health",
                                "/actuator/info",
                                "/api-docs/**",
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs/**")
                        .permitAll()
                        // Administracion de usuarios y parametros del modelo: solo administrador
                        .requestMatchers("/api/v1/users/**")
                        .hasRole("admin")
                        .requestMatchers(HttpMethod.POST, "/api/v1/demo-data/**", "/api/v1/demo-data")
                        .hasRole("admin")
                        .requestMatchers(HttpMethod.POST, "/api/v1/maintenance-plans/**")
                        .hasRole("admin")
                        .requestMatchers(HttpMethod.PUT, "/api/v1/maintenance-plans/**", "/api/v1/predictions/settings",
                                "/api/v1/inventory/settings")
                        .hasRole("admin")
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/maintenance-plans/**")
                        .hasRole("admin")
                        // Asistente de IA: cualquier usuario autenticado del sistema
                        .requestMatchers(HttpMethod.POST, "/api/v1/ai/**")
                        .hasAnyRole("viewer", "mechanic", "manager", "admin")
                        // El mecanico registra ordenes, kilometraje y atiende alertas
                        .requestMatchers(HttpMethod.POST, "/api/v1/maintenance-records/**", "/api/v1/vehicles/*/mileage")
                        .hasAnyRole("mechanic", "manager", "admin")
                        .requestMatchers(HttpMethod.PUT, "/api/v1/maintenance-records/**")
                        .hasAnyRole("mechanic", "manager", "admin")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/alerts/*/status")
                        .hasAnyRole("mechanic", "manager", "admin")
                        // Avisos al cliente desde un vehiculo (correo / WhatsApp)
                        .requestMatchers(HttpMethod.POST, "/api/v1/notifications/vehicles/**")
                        .hasAnyRole("mechanic", "manager", "admin")
                        .requestMatchers(HttpMethod.GET, "/api/v1/**")
                        .hasAnyRole("viewer", "mechanic", "manager", "admin")
                        .requestMatchers(HttpMethod.POST, "/api/v1/**")
                        .hasAnyRole("manager", "admin")
                        .requestMatchers(HttpMethod.PUT, "/api/v1/**")
                        .hasAnyRole("manager", "admin")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/**")
                        .hasAnyRole("manager", "admin")
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/**")
                        .hasRole("admin")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
                .build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Origin"));
        configuration.setExposedHeaders(List.of("Content-Disposition"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    private Converter<Jwt, Collection<GrantedAuthority>> keycloakAuthoritiesConverter() {
        JwtGrantedAuthoritiesConverter scopeConverter = new JwtGrantedAuthoritiesConverter();
        return jwt -> {
            Collection<GrantedAuthority> scopeAuthorities = scopeConverter.convert(jwt);
            Collection<GrantedAuthority> realmAuthorities = extractRealmRoles(jwt);
            return Stream.concat(scopeAuthorities.stream(), realmAuthorities.stream()).toList();
        };
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(keycloakAuthoritiesConverter());
        return converter;
    }

    private Collection<GrantedAuthority> extractRealmRoles(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }

        return roles.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .map(GrantedAuthority.class::cast)
                .toList();
    }
}
