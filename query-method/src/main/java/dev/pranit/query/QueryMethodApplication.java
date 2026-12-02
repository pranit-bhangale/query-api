package dev.pranit.query;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class QueryMethodApplication {

    static void main(String[] args) {
        SpringApplication.run(QueryMethodApplication.class, args);
    }

}
