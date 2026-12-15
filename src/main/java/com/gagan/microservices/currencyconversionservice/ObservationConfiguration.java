package com.gagan.microservices.currencyconversionservice;

import io.micrometer.observation.ObservationPredicate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.observation.ServerRequestObservationContext;

@Configuration
public class ObservationConfiguration {

    // Don't trace actuator requests: Kubernetes calls /actuator/health/... every few seconds,
    // and those spans would flood Zipkin and hide the real requests.
    @Bean
    ObservationPredicate noActuatorObservations() {
        return (name, context) -> !(context instanceof ServerRequestObservationContext serverContext
                && serverContext.getCarrier().getRequestURI().startsWith("/actuator"));
    }
}
