package com.example.mdc.server.controller;

import java.util.HashMap;
import java.util.Map;

import com.example.mdc.propagator.MdcKeys;
import com.example.mdc.server.service.WorkService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Slf4j
public class DemoController {

    private final WorkService workService;

    @GetMapping("/demo")
    public Mono<Map<String, String>> demo() {
        log.info("[Controller] Handling request on thread: {}", Thread.currentThread().getName());

        return workService.doWork()
                .map(result -> {
                    log.info("[Controller] Mapping result on thread: {}", Thread.currentThread().getName());
                    Map<String, String> response = new HashMap<>();
                    response.put("result", result);
                    response.put("requestId", MDC.get(MdcKeys.REQUEST_ID));
                    return response;
                });
    }
}
