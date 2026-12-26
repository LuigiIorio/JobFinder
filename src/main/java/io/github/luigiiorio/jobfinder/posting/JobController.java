package io.github.luigiiorio.jobfinder.posting;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class JobController {

    private final JobPostingRepository jobPostingRepository;

    public JobController(JobPostingRepository jobPostingRepository) {
        this.jobPostingRepository = jobPostingRepository;
    }

    /** The open postings saved by the sync, newest first. It never calls the job boards. */
    @GetMapping("/jobs")
    public List<OpenJob> jobs() {
        return jobPostingRepository.findOpenJobs();
    }
}
