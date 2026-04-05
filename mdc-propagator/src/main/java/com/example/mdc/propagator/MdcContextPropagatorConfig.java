package com.example.mdc.propagator;

import java.util.Map;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import reactor.core.publisher.Hooks;
import reactor.core.publisher.Operators;
import reactor.core.scheduler.Schedulers;

@Configuration
@Profile("!nopropagator")
@Slf4j
public class MdcContextPropagatorConfig {

    private static final String HOOK_KEY = "mdc-context-propagator";

    @PostConstruct
    public void installHooks() {
        Hooks.onEachOperator(HOOK_KEY,
                Operators.lift((scannable, subscriber) -> new MdcContextLifter<>(subscriber)));

        Schedulers.onScheduleHook(HOOK_KEY, runnable -> {
            Map<String, String> captured = MDC.getCopyOfContextMap();
            return () -> {
                if (captured != null) {
                    MDC.setContextMap(captured);
                }
                try {
                    runnable.run();
                } finally {
                    MDC.clear();
                }
            };
        });

        log.info("MDC context propagation hooks installed");
    }

    @PreDestroy
    public void removeHooks() {
        Hooks.resetOnEachOperator(HOOK_KEY);
        log.info("MDC context propagation hooks removed");
    }
}
