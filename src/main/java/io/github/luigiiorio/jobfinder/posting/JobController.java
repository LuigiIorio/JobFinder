package io.github.luigiiorio.jobfinder.posting;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Jobs")
public class JobController {

    private final JobPostingRepository jobPostingRepository;

    public JobController(JobPostingRepository jobPostingRepository) {
        this.jobPostingRepository = jobPostingRepository;
    }

    @GetMapping("/jobs")
    @Operation(summary = "List the open jobs", description = """
            Every open job saved by the sync, newest first, also the ones Claude has not read yet. \
            It is the whole list, so the answer is long. It never calls the job boards.""")
    public List<OpenJob> jobs() {
        return jobPostingRepository.findOpenJobs();
    }
}
