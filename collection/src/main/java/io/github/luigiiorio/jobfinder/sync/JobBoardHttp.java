package io.github.luigiiorio.jobfinder.sync;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** The HTTP settings shared by all job board clients. */
final class JobBoardHttp {

    private JobBoardHttp() {
    }

    /** Without time limits, a job board that never answers would block the sync forever. */
    static RestClient.Builder clientBuilder() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(60));
        factory.enableCompression(true); // big boards are almost 2 MB of text
        return RestClient.builder().requestFactory(factory);
    }

    /** A page as text. If the answer does not say how its letters are written it is UTF-8, as everywhere today: Spring would read "München" wrong. */
    static String text(RestClient.RequestHeadersSpec<?> request) {
        ResponseEntity<byte[]> answer = request.retrieve().toEntity(byte[].class);
        if (answer.getBody() == null) {
            return "";
        }
        MediaType type = answer.getHeaders().getContentType();
        return new String(answer.getBody(), type == null || type.getCharset() == null ? StandardCharsets.UTF_8 : type.getCharset());
    }
}
