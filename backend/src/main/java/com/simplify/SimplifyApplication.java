package com.simplify;

import com.simplify.config.JwtProperties;
import com.simplify.config.PasswordResetProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({JwtProperties.class, PasswordResetProperties.class})
public class SimplifyApplication {

    public static void main(String[] args) {
        SpringApplication.run(SimplifyApplication.class, args);
    }
}
