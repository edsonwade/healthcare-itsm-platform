package com.itsupport.commandcenter;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the Personal IT Support Command Center backend (modular monolith, ADR-001).
 */
@SpringBootApplication
public class CommandCenterApplication {

    public static void main(String[] args) {
        SpringApplication.run(CommandCenterApplication.class, args);
    }
}
