package com.csvprocessor;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Main entry point for the CSV Processor Spring Boot application.
 *
 * @SpringBootApplication combines:
 * - @Configuration: defines bean configuration
 * - @EnableAutoConfiguration: auto-configures Spring Web & JDBC from pom.xml
 * - @ComponentScan: discovers Controllers, Services, and Repositories in com.csvprocessor
 */
@SpringBootApplication
public class CsvProcessorApplication {

    public static void main(String[] args) {
        SpringApplication.run(CsvProcessorApplication.class, args);
    }
}
