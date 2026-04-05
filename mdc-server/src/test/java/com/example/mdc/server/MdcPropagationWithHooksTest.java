package com.example.mdc.server;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class MdcPropagationWithHooksTest {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void requestId_shouldSurviveBoundedElasticThread() {
        webTestClient.get().uri("/api/demo")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.requestId").isNotEmpty()
                .jsonPath("$.result").value(result -> {
                    assert result.toString().startsWith("done-");
                    assert !result.toString().equals("done-null");
                });
    }
}
