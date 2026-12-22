package com.pandora.fine;

import com.pandora.fine.config.FineProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(exclude = {UserDetailsServiceAutoConfiguration.class})
@EnableFeignClients
@EnableScheduling
@EnableConfigurationProperties(FineProperties.class)
public class FinePenaltyServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(FinePenaltyServiceApplication.class, args);
    }
}
