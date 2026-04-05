package com.example.mdc.client;

import java.util.HashMap;
import java.util.Map;

import com.example.mdc.propagator.MdcKeys;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;

import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ClientMdcPropagationTest {

    @Test
    void mdcContext_shouldPropagateAcrossBoundedElasticThreads() {
        Map<String, String> mdcMap = new HashMap<>();
        mdcMap.put(MdcKeys.REQUEST_ID, "test-1234");
        mdcMap.put(MdcKeys.TRACE_ID, "trace-5678");

        StepVerifier.create(
                Mono.fromCallable(() -> {
                            String requestId = MDC.get(MdcKeys.REQUEST_ID);
                            assertNotNull(requestId, "requestId should be present on boundedElastic thread");
                            return requestId;
                        })
                        .subscribeOn(Schedulers.boundedElastic())
                        .contextWrite(ctx -> ctx.put(MdcKeys.MDC_CONTEXT_MAP, mdcMap))
        )
                .expectNext("test-1234")
                .verifyComplete();
    }

    @Test
    void mdcContext_shouldContainTraceId() {
        Map<String, String> mdcMap = new HashMap<>();
        mdcMap.put(MdcKeys.REQUEST_ID, "req-aaaa");
        mdcMap.put(MdcKeys.TRACE_ID, "trace-bbbb");

        StepVerifier.create(
                Mono.fromCallable(() -> {
                            String traceId = MDC.get(MdcKeys.TRACE_ID);
                            assertNotNull(traceId, "traceId should be present on boundedElastic thread");
                            return traceId;
                        })
                        .subscribeOn(Schedulers.boundedElastic())
                        .contextWrite(ctx -> ctx.put(MdcKeys.MDC_CONTEXT_MAP, mdcMap))
        )
                .expectNext("trace-bbbb")
                .verifyComplete();
    }
}
