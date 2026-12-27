package io.github.luigiiorio.jobfinder.analysis;

import java.time.Instant;
import java.util.List;

import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.PostingLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Has Claude read the postings that need it, one at a time, and saves the facts. */
@Service
public class AnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);

    /** After this many unusable answers the posting is FAILED, until its text changes. */
    static final int MAX_ATTEMPTS = 3;
    /** Circuit breaker: this many failures in a row mean a general problem, so the round stops. */
    static final int MAX_FAILURES_IN_A_ROW = 5;

    private final JobPostingRepository jobPostingRepository;
    private final AnalysisRepository analysisRepository;
    private final ClaudeClient claudeClient;
    private final DailyLimit dailyLimit;
    private final PostingLock postingLock;
    private final TransactionTemplate transactionTemplate;
    private final RoundLock roundLock;
    private final ClaudeModel model;

    public AnalysisService(JobPostingRepository jobPostingRepository, AnalysisRepository analysisRepository,
                           ClaudeClient claudeClient, DailyLimit dailyLimit, PostingLock postingLock,
                           TransactionTemplate transactionTemplate, RoundLock roundLock,
                           @Value("${jobfinder.analysis.model}") String model) {
        this.jobPostingRepository = jobPostingRepository;
        this.analysisRepository = analysisRepository;
        this.claudeClient = claudeClient;
        this.dailyLimit = dailyLimit;
        this.postingLock = postingLock;
        this.transactionTemplate = transactionTemplate;
        this.roundLock = roundLock;
        this.model = ClaudeModel.withId(model);
    }

    /**
     * One round: every waiting posting is tried once, the newest first, up to the limit of this round and to
     * the daily limit, which holds for all the rounds of the day. One round at a time.
     */
    public AnalysisSummary analyzeWaiting(int limit) {
        return roundLock.tryRun(() -> runRound(jobPostingRepository.findIdsToAnalyze(Limit.of(limit))))
                .orElseGet(() -> {
                    log.info("Analysis: a round is already running, nothing started");
                    return new Round().summary("another round is already running");
                });
    }

    private AnalysisSummary runRound(List<Long> postingIds) {
        Round round = new Round();
        String stopped = null;
        for (Long id : postingIds) {
            if (dailyLimit.left(Instant.now()) == 0) {
                stopped = "daily limit of " + dailyLimit.value() + " reached";
                log.warn("Analysis: {}, {} postings keep waiting until tomorrow", stopped,
                        jobPostingRepository.countByClosedAtIsNullAndAnalysisStatus(AnalysisStatus.WAITING));
                break;
            }
            // One posting per lock: between two postings a sync can start, and this round goes on after it
            postingLock.run(() -> {
                analyze(id, round);
                return null;
            });
            if (round.failuresInARow >= MAX_FAILURES_IN_A_ROW) {
                stopped = MAX_FAILURES_IN_A_ROW + " failures in a row";
                log.error("Analysis: stopped after {}, it starts again at the next round", stopped);
                break;
            }
        }
        AnalysisSummary summary = round.summary(stopped);
        log.info("Analysis finished with {}: {} waiting, {} analyzed, {} failed, {} without an answer, {} dollars",
                model.id, postingIds.size(), summary.analyzed(), summary.failed(), summary.noAnswer(), summary.dollars());
        return summary;
    }

    private void analyze(Long id, Round round) {
        JobPosting posting = jobPostingRepository.findById(id).orElseThrow();
        if (!posting.isOpen() || posting.getAnalysisStatus() != AnalysisStatus.WAITING) {
            return; // a sync closed it while this round was running
        }
        JobText text = JobText.of(posting);
        ClaudeClient.Answer answer;
        try {
            // Outside the transaction: Claude takes seconds, and the database must not wait for it
            answer = claudeClient.read(text, model);
        } catch (ClaudeUnavailableException e) {
            log.warn("Analysis of posting {}: Claude did not answer, the attempt does not count: {}", id, e.getMessage());
            round.noAnswer();
            return;
        }
        dailyLimit.countPaidAnswer(Instant.now());
        round.tokens = round.tokens.plus(answer.usage());

        String problem = answer.problem();
        if (problem == null) {
            try {
                saveFacts(id, AnswerChecker.check(answer.facts(), text));
                round.analyzed();
                return;
            } catch (UnusableAnswerException e) {
                problem = e.getMessage();
            } catch (RuntimeException e) {
                problem = "facts not saved: " + e;
            }
        }
        log.warn("Analysis of posting {} failed: {}", id, problem);
        saveFailure(id, problem);
        round.failed();
    }

    private void saveFacts(Long id, Facts facts) {
        transactionTemplate.executeWithoutResult(status -> {
            JobPosting posting = jobPostingRepository.findById(id).orElseThrow();
            Analysis analysis = analysisRepository.findByJobPosting(posting).orElseGet(() -> new Analysis(posting));
            analysis.update(facts, model.id, Instant.now());
            analysisRepository.save(analysis);
            posting.analysisDone();
            if (isOutside(facts)) {
                // The location filter let it in: its place can be added to the ones to drop
                log.info("Analysis: outside the allowed countries {}: location \"{}\", {} ({})", facts.countries(),
                        posting.getLocation(), posting.getTitle(), posting.getCompany().getName());
            }
        });
    }

    /** Unknown is not outside. */
    private static boolean isOutside(Facts facts) {
        return !facts.countries().isEmpty() && facts.countries().stream().noneMatch(country ->
                country.equals(AnswerChecker.ANYWHERE_IN_EU) || AllowedCountries.CODES.contains(country));
    }

    private void saveFailure(Long id, String problem) {
        transactionTemplate.executeWithoutResult(status ->
                jobPostingRepository.findById(id).orElseThrow().analysisFailed(problem, MAX_ATTEMPTS));
    }

    /** Counts what happens in one round. */
    private class Round {

        private int analyzed;
        private int failed;
        private int noAnswer;
        private int failuresInARow;
        private TokenUsage tokens = TokenUsage.NONE;

        void analyzed() {
            analyzed++;
            failuresInARow = 0;
        }

        void failed() {
            failed++;
            failuresInARow++;
        }

        void noAnswer() {
            noAnswer++;
            failuresInARow++;
        }

        AnalysisSummary summary(String stopped) {
            return new AnalysisSummary(model.id, analyzed, failed, noAnswer, stopped, tokens, tokens.dollars(model));
        }
    }
}
