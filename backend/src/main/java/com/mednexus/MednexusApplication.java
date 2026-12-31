package com.mednexus;

import com.mednexus.config.DatabaseUrl;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class MednexusApplication {
    public static void main(String[] args) {
        DatabaseUrl.apply(System.getenv("DATABASE_URL"));
        SpringApplication.run(MednexusApplication.class, args);
    }
}
