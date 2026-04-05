package com.example.mdc.server;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Hooks;
import reactor.core.scheduler.Schedulers;

import static org.junit.jupiter.api.Assertions.assertNull;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("nopropagator")
@DirtiesContext
class MdcPropagationWithoutHooksTest {

    @Autowired
    private WebTestClient webTestClient;

    @BeforeAll
    static void resetAllHooks() {
        Hooks.resetOnEachOperator();
        Hooks.resetOnLastOperator();
        Schedulers.resetFactory();
    }

    @Test
    void requestId_shouldBeLostWithoutPropagator() {
        webTestClient.get().uri("/api/demo")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.requestId").value(val -> assertNull(val))
                .jsonPath("$.result").isEqualTo("done-null");
    }
}
