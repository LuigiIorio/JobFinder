package io.github.luigiiorio.jobfinder;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

class KeepAliveTest {

    /** Otherwise the load balancer sends a request on a connection that the service is closing, and the visitor sees an error 502. */
    @Test
    void theServicesKeepAConnectionLongerThanTheLoadBalancer() throws IOException {
        Matcher loadBalancer = Pattern.compile("idle_timeout\\.timeout_seconds, Value: '(\\d+)'").matcher(Files.readString(Path.of("../infra/4-app.yaml")));
        assertThat(loadBalancer.find()).isTrue();
        Properties common = PropertiesLoaderUtils.loadProperties(new ClassPathResource("common.properties"));

        assertThat(DurationStyle.detectAndParse(common.getProperty("server.tomcat.keep-alive-timeout")))
                .isGreaterThan(Duration.ofSeconds(Long.parseLong(loadBalancer.group(1))));
    }
}
