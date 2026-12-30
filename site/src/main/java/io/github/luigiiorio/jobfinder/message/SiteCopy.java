package io.github.luigiiorio.jobfinder.message;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.ReadingMessage;
import io.github.luigiiorio.jobfinder.analysis.ReadingStatus;
import io.github.luigiiorio.jobfinder.analysis.ReadingStatusRepository;
import io.github.luigiiorio.jobfinder.analysis.UnknownCities;
import io.github.luigiiorio.jobfinder.company.Company;
import io.github.luigiiorio.jobfinder.company.CompanyMessage;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.PostingMessage;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The copy of the ads that the site shows. It changes only here, with what the other services say.
 * The messages can arrive in any order, and twice: the result is always the same. An ad can come before its company, and the
 * answer of Claude before the ad or before its new text: what cannot be shown yet is kept, and waits for the rest.
 */
@Component
public class SiteCopy {

    private final CompanyRepository companies;
    private final JobPostingRepository postings;
    private final AnalysisRepository analyses;
    private final ReadingStatusRepository readings;
    private final UnknownCities unknownCities;

    SiteCopy(CompanyRepository companies, JobPostingRepository postings, AnalysisRepository analyses, ReadingStatusRepository readings,
             UnknownCities unknownCities) {
        this.companies = companies;
        this.postings = postings;
        this.analyses = analyses;
        this.readings = readings;
        this.unknownCities = unknownCities;
    }

    @Transactional
    public void receive(CompanyMessage message) {
        companies.addIfMissing(message.id(), message.name());
        companies.findToChange(message.id()).receive(message);
    }

    @Transactional
    public void receive(PostingMessage message) {
        companies.addIfMissing(message.companyId(), message.company());
        postings.oneAtATime(message.id());
        JobPosting posting = postings.findById(message.id()).orElseGet(() -> new JobPosting(message.id()));
        posting.receive(message, companies.getReferenceById(message.companyId()));
        posting.setAnalysisStatus(readings.findById(message.id()).filter(reading -> reading.isAbout(posting))
                .map(ReadingStatus::getStatus).orElse(AnalysisStatus.WAITING));
        postings.save(posting);
    }

    /** If it is not about the text that the site has, the status of the ad stays: only the facts change. */
    @Transactional
    public void receive(ReadingMessage message) {
        postings.oneAtATime(message.postingId());
        ReadingStatus reading = readings.save(new ReadingStatus(message.postingId(), message.contentHash(), message.status()));
        postings.findById(message.postingId()).filter(reading::isAbout)
                .ifPresent(posting -> posting.setAnalysisStatus(message.status()));
        if (message.facts() != null) {
            Analysis analysis = analyses.findByJobPostingId(message.postingId())
                    .orElseGet(() -> new Analysis(postings.getReferenceById(message.postingId())));
            analysis.update(message);
            analyses.save(analysis);
            unknownCities.lookIn(analysis);
        }
    }
}
