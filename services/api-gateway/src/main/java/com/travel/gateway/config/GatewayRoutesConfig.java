package com.travel.gateway.config;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

@Configuration
public class GatewayRoutesConfig {

    @Bean
    public RouteLocator routes(RouteLocatorBuilder builder,
            @Value("${services.auth.url:http://localhost:8081}") String authServiceUrl,
            @Value("${services.user.url:http://localhost:8082}") String userServiceUrl,
            @Value("${services.travel.url:http://localhost:8083}") String travelServiceUrl,
            @Value("${services.payment.url:http://localhost:8084}") String paymentServiceUrl) {
        return builder.routes()
                .route("auth-service", route -> route
                        .path("/api/auth/**", "/.well-known/jwks.json")
                        .uri(authServiceUrl))
                .route("user-service", route -> route
                        .path("/api/users", "/api/users/**")
                        .uri(userServiceUrl))
                .route("travel-service", route -> route
                        .path("/api/travels", "/api/travels/**")
                        .uri(travelServiceUrl))
                .route("payment-service", route -> route
                        .path("/api/payments", "/api/payments/**")
                        .uri(paymentServiceUrl))
                .build();
    }

    @Bean
    public CorsWebFilter corsWebFilter(
            @Value("${services.frontend.origin:http://localhost:4200}") String frontendOrigin) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of(frontendOrigin));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        configuration.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return new CorsWebFilter(source);
    }
}
