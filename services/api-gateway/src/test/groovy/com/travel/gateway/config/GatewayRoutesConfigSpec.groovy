package com.travel.gateway.config

import org.springframework.boot.autoconfigure.web.reactive.WebFluxProperties
import org.springframework.cloud.gateway.handler.predicate.PathRoutePredicateFactory
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder
import org.springframework.context.support.GenericApplicationContext
import org.springframework.http.HttpMethod
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilterChain
import reactor.core.publisher.Mono
import spock.lang.Specification

class GatewayRoutesConfigSpec extends Specification {

    GatewayRoutesConfig config = new GatewayRoutesConfig()

    def 'builds auth user travel and payment routes'() {
        given:
        def context = new GenericApplicationContext()
        context.beanFactory.registerSingleton(
                'pathRoutePredicateFactory',
                new PathRoutePredicateFactory(new WebFluxProperties()))
        context.refresh()
        def builder = new RouteLocatorBuilder(context)

        when:
        def locator = config.routes(
                builder,
                'http://auth:8081',
                'http://user:8082',
                'http://travel:8083',
                'http://payment:8084')
        def routes = locator.getRoutes().collectList().block()

        then:
        routes*.id == ['auth-service', 'user-service', 'travel-service', 'payment-service']
        routes*.uri*.toString() == [
                'http://auth:8081',
                'http://user:8082',
                'http://travel:8083',
                'http://payment:8084'
        ]
        routes.every { it.predicate != null }

        cleanup:
        context.close()
    }

    def 'cors filter allows configured frontend origin and headers'() {
        given:
        def filter = config.corsWebFilter('http://localhost:4200')
        def request = MockServerHttpRequest.method(HttpMethod.OPTIONS, 'http://localhost:8080/api/users')
                .header('Origin', 'http://localhost:4200')
                .header('Access-Control-Request-Method', 'GET')
                .header('Access-Control-Request-Headers', 'Authorization, Content-Type')
                .build()
        def exchange = MockServerWebExchange.from(request)
        WebFilterChain chain = { ServerWebExchange ignored -> Mono.empty() }

        when:
        filter.filter(exchange, chain).block()

        then:
        def headers = exchange.response.headers
        headers.getFirst('Access-Control-Allow-Origin') == 'http://localhost:4200'
        headers.getAccessControlAllowMethods()*.name() as Set ==
                (['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'OPTIONS'] as Set)
        (headers.getAccessControlAllowHeaders() as Set) ==
                (['Authorization', 'Content-Type'] as Set)
        headers.getFirst('Access-Control-Max-Age') == '3600'
    }
}
