package com.example.mdc.client.config;

import com.example.mdc.propagator.MdcKeys;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Configuration
public class WebClientConfig {

    @Value("${server.target.url:http://localhost:8080}")
    private String serverUrl;

    @Bean
    public WebClient webClient() {
        return WebClient.builder()
                .baseUrl(serverUrl)
                .filter(ExchangeFilterFunction.ofRequestProcessor(request -> {
                    String requestId = MDC.get(MdcKeys.REQUEST_ID);
                    String traceId = MDC.get(MdcKeys.TRACE_ID);
                    ClientRequest.Builder builder = ClientRequest.from(request);
                    if (requestId != null) {
                        builder.header("X-Request-Id", requestId);
                    }
                    if (traceId != null) {
                        builder.header("X-Trace-Id", traceId);
                    }
                    return Mono.just(builder.build());
                }))
                .build();
    }
}
