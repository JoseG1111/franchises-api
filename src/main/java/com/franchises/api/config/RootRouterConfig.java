package com.franchises.api.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;

import java.net.URI;

import static org.springframework.web.reactive.function.server.RequestPredicates.GET;
import static org.springframework.web.reactive.function.server.RouterFunctions.route;

/**
 * Sends visitors of the root URL to the interactive API documentation.
 */
@Configuration
public class RootRouterConfig {

    @Bean
    public RouterFunction<ServerResponse> rootRedirect() {
        return route(GET("/"), request -> ServerResponse.temporaryRedirect(URI.create("/swagger-ui.html")).build());
    }
}
