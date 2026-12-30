package io.github.luigiiorio.jobfinder;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/** What the bots send. With the real Tomcat, because it is the one that reads the addresses, and without a client, which would correct them. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class UnreadableRequestTest {

    @LocalServerPort
    int port;

    @ParameterizedTest
    @ValueSource(strings = {
            "GET /?levels=%zz HTTP/1.1\r\nHost: localhost\r\n",
            "GET /?levels=%ff HTTP/1.1\r\nHost: localhost\r\n",
            "POST /seen HTTP/1.1\r\nHost: localhost\r\nContent-Type: application/x-www-form-urlencoded\r\nContent-Length: 5\r\n",
            "POST /seen HTTP/1.1\r\nHost: localhost\r\nContent-Type: multipart/form-data\r\nContent-Length: 5\r\n"})
    void isAWrongRequestAndNotAnError(String request, CapturedOutput output) throws IOException {
        assertThat(answerTo(request + "Connection: close\r\n\r\n" + (request.startsWith("POST") ? "a=%zz" : ""))).startsWith("HTTP/1.1 400");
        assertThat(output).doesNotContain(" ERROR ");
    }

    private String answerTo(String request) throws IOException {
        try (Socket browser = new Socket("localhost", port)) {
            browser.setSoTimeout(20_000);
            browser.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
            return new String(browser.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
