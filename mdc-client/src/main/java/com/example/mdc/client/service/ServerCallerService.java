package com.example.mdc.client.service;

import java.util.Map;
import java.util.UUID;

import com.example.mdc.propagator.MdcKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Service
@RequiredArgsConstructor
@Slf4j
public class ServerCallerService {

    private final WebClient webClient;

    public Mono<String> callServer() {
        String requestId = UUID.randomUUID().toString().substring(0, 8);
        String traceId = "trace-" + UUID.randomUUID().toString().substring(0, 8);

        MDC.put(MdcKeys.REQUEST_ID, requestId);
        MDC.put(MdcKeys.TRACE_ID, traceId);

        log.info("[Client] Starting call with requestId={}, traceId={}", requestId, traceId);

        // Capture the full MDC snapshot (all keys, not just ours)
        Map<String, String> mdcSnapshot = MDC.getCopyOfContextMap();

        return webClient.get()
                .uri("/api/demo")
                .retrieve()
                .bodyToMono(String.class)
                .publishOn(Schedulers.boundedElastic())
                .doOnNext(body -> log.info("[Client] Response on boundedElastic thread: {}, requestId={}",
                        Thread.currentThread().getName(), MDC.get(MdcKeys.REQUEST_ID)))
                .map(body -> {
                    log.info("[Client] Mapping on thread: {}, requestId={}",
                            Thread.currentThread().getName(), MDC.get(MdcKeys.REQUEST_ID));
                    return "Client processed: " + body;
                })
                .contextWrite(ctx -> ctx.put(MdcKeys.MDC_CONTEXT_MAP, mdcSnapshot));
    }
}
