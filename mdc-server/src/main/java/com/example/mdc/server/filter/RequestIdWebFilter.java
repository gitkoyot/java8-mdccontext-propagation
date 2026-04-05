package com.example.mdc.server.filter;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.example.mdc.propagator.MdcKeys;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class RequestIdWebFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String requestId = UUID.randomUUID().toString().substring(0, 8);

        Map<String, String> mdcMap = new HashMap<>();
        mdcMap.put(MdcKeys.REQUEST_ID, requestId);

        String traceId = exchange.getRequest().getHeaders().getFirst("X-Trace-Id");
        if (traceId != null) {
            mdcMap.put(MdcKeys.TRACE_ID, traceId);
        }

        MDC.setContextMap(mdcMap);
        log.info("[Filter] Incoming request: {} {}", exchange.getRequest().getMethod(),
                exchange.getRequest().getPath());

        return chain.filter(exchange)
                .contextWrite(ctx -> ctx.put(MdcKeys.MDC_CONTEXT_MAP, mdcMap));
    }
}
