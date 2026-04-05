package com.example.mdc.client;

import com.example.mdc.client.service.ServerCallerService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;

@SpringBootApplication(scanBasePackages = "com.example.mdc")
@Slf4j
public class ClientApplication {

    public static void main(String[] args) {
        SpringApplication.run(ClientApplication.class, args);
    }

    @Bean
    @Profile("!test")
    public CommandLineRunner run(ServerCallerService service) {
        return args -> {
            log.info("=== Starting MDC propagation demo ===");
            String result = service.callServer().block();
            log.info("=== Final result: {} ===", result);
            log.info("=== Demo complete. Check log lines above for requestId presence. ===");
        };
    }
}
