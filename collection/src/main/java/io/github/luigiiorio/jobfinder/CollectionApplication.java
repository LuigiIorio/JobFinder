package io.github.luigiiorio.jobfinder;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Downloads the ads of the companies that are due, sends them to the other services and turns itself off. */
@SpringBootApplication
public class CollectionApplication {

    public static void main(String[] args) {
        System.exit(SpringApplication.exit(SpringApplication.run(CollectionApplication.class, args)));
    }
}
