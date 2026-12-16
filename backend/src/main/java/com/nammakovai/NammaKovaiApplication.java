package com.nammakovai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Entry point: starts the web server and wires all components together. */
@SpringBootApplication
public class NammaKovaiApplication {

    public static void main(String[] args) {
        SpringApplication.run(NammaKovaiApplication.class, args);
    }
}
