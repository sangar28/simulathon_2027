package com.simulathon;

import jakarta.annotation.PostConstruct;
import java.time.ZoneOffset;
import java.util.TimeZone;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class SimulathonBackendApplication {

    private static final Logger log = LoggerFactory.getLogger(SimulathonBackendApplication.class);

    @PostConstruct
    void configureUtcTimezone() {
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC));
        log.info("Application default timezone set to {}", TimeZone.getDefault().getID());
    }

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC));
        SpringApplication.run(SimulathonBackendApplication.class, args);
    }
}
