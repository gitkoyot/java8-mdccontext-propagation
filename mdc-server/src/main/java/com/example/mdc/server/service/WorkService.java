package com.example.mdc.server.service;

import com.example.mdc.propagator.MdcKeys;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Service
@Slf4j
public class WorkService {

    public Mono<String> doWork() {
        return Mono.fromCallable(() -> {
                    log.info("[WorkService] Executing on boundedElastic thread: {}",
                            Thread.currentThread().getName());
                    Thread.sleep(100);
                    String requestId = MDC.get(MdcKeys.REQUEST_ID);
                    log.info("[WorkService] requestId from MDC = {}", requestId);
                    return "done-" + requestId;
                })
                .subscribeOn(Schedulers.boundedElastic())
                .doOnNext(val -> log.info("[WorkService] After boundedElastic, thread: {}, requestId: {}",
                        Thread.currentThread().getName(), MDC.get(MdcKeys.REQUEST_ID)));
    }
}
