package io.github.luigiiorio.jobfinder;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class GreenhouseClient {

    private final RestClient restClient = RestClient.create("https://boards-api.greenhouse.io/v1/boards");

    public List<Job> fetchJobs(String board) {
        Response response = restClient.get()
                .uri("/{board}/jobs", board)
                .retrieve()
                .body(Response.class);

        return response.jobs().stream()
                .map(j -> new Job(board, j.title(), j.location().name(), j.absolute_url()))
                .toList();
    }

    // Shape of the Greenhouse JSON: only the fields we need
    record Response(List<GreenhouseJob> jobs) {
    }

    record GreenhouseJob(String title, String absolute_url, Location location) {
    }

    record Location(String name) {
    }
}
