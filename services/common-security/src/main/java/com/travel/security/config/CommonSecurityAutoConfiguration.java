package com.travel.security.config;

import com.travel.security.error.RestAccessDeniedHandler;
import com.travel.security.error.RestAuthenticationEntryPoint;
import com.travel.security.jwt.JwtAuthoritiesConverter;
import java.nio.charset.StandardCharsets;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@AutoConfiguration
@EnableConfigurationProperties(SecurityProperties.class)
public class CommonSecurityAutoConfiguration {

    public static final String ROLE_HIERARCHY =
            "ROLE_ADMIN > ROLE_MANAGER\nROLE_MANAGER > ROLE_TRAVELER";

    @Bean
    @ConditionalOnMissingBean
    public RoleHierarchy roleHierarchy() {
        return RoleHierarchyImpl.fromHierarchy(ROLE_HIERARCHY);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass({HttpSecurity.class, SecurityFilterChain.class})
    static class ServletSecurityConfiguration {

        @Bean
        @ConditionalOnMissingBean(JwtDecoder.class)
        JwtDecoder jwtDecoder(SecurityProperties properties) {
            NimbusJwtDecoder decoder = NimbusJwtDecoder
                    .withJwkSetUri(properties.getJwt().getJwkSetUri())
                    .build();
            decoder.setJwtValidator(
                    JwtValidators.createDefaultWithIssuer(properties.getJwt().getIssuer()));
            return decoder;
        }

        @Bean
        @ConditionalOnMissingBean(SecurityFilterChain.class)
        SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityProperties properties,
                RoleHierarchy roleHierarchy) throws Exception {
            JwtAuthoritiesConverter authoritiesConverter = new JwtAuthoritiesConverter(
                    roleHierarchy, properties.getJwt().getRoleClaim());
            JwtAuthenticationConverter jwtConverter = new JwtAuthenticationConverter();
            jwtConverter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);

            RestAuthenticationEntryPoint entryPoint = new RestAuthenticationEntryPoint();
            RestAccessDeniedHandler accessDeniedHandler = new RestAccessDeniedHandler();

            http
                    .csrf(AbstractHttpConfigurer::disable)
                    .httpBasic(AbstractHttpConfigurer::disable)
                    .formLogin(AbstractHttpConfigurer::disable)
                    .logout(AbstractHttpConfigurer::disable)
                    .sessionManagement(session ->
                            session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .authorizeHttpRequests(auth -> {
                        if (!properties.getPublicPaths().isEmpty()) {
                            auth.requestMatchers(properties.getPublicPaths().toArray(String[]::new))
                                    .permitAll();
                        }
                        auth.anyRequest().hasRole("ADMIN");
                    })
                    .exceptionHandling(exceptions -> exceptions
                            .authenticationEntryPoint(entryPoint)
                            .accessDeniedHandler(accessDeniedHandler))
                    .oauth2ResourceServer(oauth -> oauth
                            .authenticationEntryPoint(entryPoint)
                            .accessDeniedHandler(accessDeniedHandler)
                            .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtConverter)));
            return http.build();
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.REACTIVE)
    @ConditionalOnClass({ServerHttpSecurity.class, SecurityWebFilterChain.class})
    static class ReactiveSecurityConfiguration {

        @Bean
        @ConditionalOnMissingBean(ReactiveJwtDecoder.class)
        ReactiveJwtDecoder reactiveJwtDecoder(SecurityProperties properties) {
            NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder
                    .withJwkSetUri(properties.getJwt().getJwkSetUri())
                    .build();
            decoder.setJwtValidator(
                    JwtValidators.createDefaultWithIssuer(properties.getJwt().getIssuer()));
            return decoder;
        }

        @Bean
        @ConditionalOnMissingBean(SecurityWebFilterChain.class)
        SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http,
                SecurityProperties properties, RoleHierarchy roleHierarchy) {
            JwtAuthoritiesConverter authoritiesConverter = new JwtAuthoritiesConverter(
                    roleHierarchy, properties.getJwt().getRoleClaim());
            ReactiveJwtAuthenticationConverter jwtConverter = new ReactiveJwtAuthenticationConverter();
            jwtConverter.setJwtGrantedAuthoritiesConverter(
                    jwt -> Flux.fromIterable(authoritiesConverter.convert(jwt)));

            ServerAuthenticationEntryPoint entryPoint = (exchange, ex) ->
                    writeReactiveError(exchange.getResponse(), HttpStatus.UNAUTHORIZED,
                            "{\"status\":401,\"error\":\"unauthorized\",\"message\":\"Authentication is required\"}");
            ServerAccessDeniedHandler accessDeniedHandler = (exchange, ex) ->
                    writeReactiveError(exchange.getResponse(), HttpStatus.FORBIDDEN,
                            "{\"status\":403,\"error\":\"forbidden\",\"message\":\"You do not have permission to access this resource\"}");

            http
                    .csrf(ServerHttpSecurity.CsrfSpec::disable)
                    .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                    .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                    .logout(ServerHttpSecurity.LogoutSpec::disable)
                    .authorizeExchange(exchanges -> {
                        if (!properties.getPublicPaths().isEmpty()) {
                            exchanges.pathMatchers(properties.getPublicPaths().toArray(String[]::new))
                                    .permitAll();
                        }
                        exchanges.anyExchange().hasRole("ADMIN");
                    })
                    .exceptionHandling(exceptions -> exceptions
                            .authenticationEntryPoint(entryPoint)
                            .accessDeniedHandler(accessDeniedHandler))
                    .oauth2ResourceServer(oauth -> oauth
                            .authenticationEntryPoint(entryPoint)
                            .accessDeniedHandler(accessDeniedHandler)
                            .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtConverter)));
            return http.build();
        }

        private Mono<Void> writeReactiveError(ServerHttpResponse response, HttpStatus status,
                String body) {
            response.setStatusCode(status);
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            DataBuffer buffer = response.bufferFactory()
                    .wrap(body.getBytes(StandardCharsets.UTF_8));
            return response.writeWith(Mono.just(buffer));
        }
    }
}
