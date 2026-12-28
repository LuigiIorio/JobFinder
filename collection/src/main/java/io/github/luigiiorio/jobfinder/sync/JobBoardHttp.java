package io.github.luigiiorio.jobfinder.sync;

import java.net.http.HttpClient;
import java.time.Duration;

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
}
