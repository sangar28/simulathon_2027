package com.simulathon.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({
    GoogleDriveProperties.class,
    Round2Properties.class
})
public class Round2Config {
}
