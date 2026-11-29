package com.mandipulse.api;

import com.mandipulse.core.Calculator;
import com.mandipulse.core.DealParser;
import com.mandipulse.core.DealStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the plain-Java core classes into Spring. The core has no Spring dependency. */
@Configuration
public class AppConfig {

    @Bean
    public DealParser dealParser() {
        return new DealParser();
    }

    @Bean
    public Calculator calculator() {
        return new Calculator();
    }

    @Bean
    public DealStore dealStore(Calculator calculator) {
        return new DealStore(calculator);
    }
}
