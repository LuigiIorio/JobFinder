package io.github.luigiiorio.jobfinder;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class JobController {

    private final GreenhouseClient greenhouseClient;
    private final List<String> boards;

    public JobController(GreenhouseClient greenhouseClient,
                         @Value("${jobfinder.greenhouse.boards}") List<String> boards) {
        this.greenhouseClient = greenhouseClient;
        this.boards = boards;
    }

    @GetMapping("/jobs")
    public List<Job> jobs() {
        return boards.stream()
                .flatMap(board -> greenhouseClient.fetchJobs(board).stream())
                .toList();
    }
}
