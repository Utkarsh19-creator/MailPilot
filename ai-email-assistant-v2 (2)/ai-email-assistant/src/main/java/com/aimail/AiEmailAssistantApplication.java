package com.aimail;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AiEmailAssistantApplication {
    public static void main(String[] args) {
        SpringApplication.run(AiEmailAssistantApplication.class, args);
    }
}
