package com.nammakovai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Entry point: starts the web server and wires all components together. */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class NammaKovaiApplication {

    public static void main(String[] args) {
        SpringApplication.run(NammaKovaiApplication.class, args);
    }
}
