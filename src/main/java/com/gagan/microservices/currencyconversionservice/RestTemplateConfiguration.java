package com.gagan.microservices.currencyconversionservice;

import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
public class RestTemplateConfiguration {

    // A RestTemplate created by Spring (not with 'new') is instrumented by Sleuth,
    // so calls to currency-exchange carry the trace headers and show up in the same Zipkin trace.
    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder) {
        return builder.build();
    }
}
