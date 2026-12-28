package io.github.luigiiorio.jobfinder.analysis;

import java.time.Instant;
import java.util.List;

import io.github.luigiiorio.jobfinder.analysis.Allowance.Outcome;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.PostingLock;
import io.github.luigiiorio.jobfinder.posting.WaitingPosting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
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
        return analyzeWaiting(limit, dailyLimit.value(), false);
    }

    /**
     * The same, started by hand with its own rules.
     *
     * @param limitOfTheDay in place of the daily limit, for this round only
     * @param clearTitles   read only the postings whose title is surely a developer job
     */
    public AnalysisSummary analyzeWaiting(int limit, int limitOfTheDay, boolean clearTitles) {
        return roundLock.tryRun(() -> read(toRead(limit, clearTitles), upTo(limitOfTheDay)))
                .orElseGet(() -> {
                    log.info("Analysis: a round is already running, nothing started");
                    return new Round().summary("another round is already running");
                });
    }

    private List<Long> toRead(int limit, boolean clearTitles) {
        return jobPostingRepository.findWaiting().stream()
                .filter(posting -> !clearTitles || ClearDeveloperTitle.matches(posting.title()))
                .limit(limit)
                .map(WaitingPosting::id)
                .toList();
    }

    private Allowance upTo(int limitOfTheDay) {
        return new Allowance() {
            @Override
            public String reached() {
                if (dailyLimit.left(Instant.now(), limitOfTheDay) > 0) {
                    return null;
                }
                String reached = "daily limit of " + limitOfTheDay + " reached";
                log.warn("Analysis: {}, {} postings keep waiting until tomorrow", reached,
                        jobPostingRepository.countByClosedAtIsNullAndAnalysisStatus(AnalysisStatus.WAITING));
                return reached;
            }

            @Override
            public void paid(TokenUsage usage) {
                dailyLimit.countPaidAnswer(Instant.now());
            }
        };
    }

    /** Reads these waiting postings, until the allowance ends. Whoever calls it has the lock of the paid rounds. */
    AnalysisSummary read(List<Long> postingIds, Allowance allowance) {
        return read(postingIds, AnalysisStatus.WAITING, allowance);
    }

    /** The same for postings already read, because the instructions changed. If the new answer cannot be used, the old facts stay. */
    AnalysisSummary readAgain(List<Long> postingIds, Allowance allowance) {
        return read(postingIds, AnalysisStatus.DONE, allowance);
    }

    private AnalysisSummary read(List<Long> postingIds, AnalysisStatus toRead, Allowance allowance) {
        Round round = new Round();
        String stopped = null;
        for (Long id : postingIds) {
            stopped = allowance.reached();
            if (stopped != null) {
                break;
            }
            // One posting per lock: between two postings a sync can start, and this round goes on after it
            postingLock.run(() -> {
                allowance.tried(id, analyze(id, toRead, round, allowance));
                return null;
            });
            if (round.failuresInARow >= MAX_FAILURES_IN_A_ROW) {
                stopped = MAX_FAILURES_IN_A_ROW + " failures in a row";
                log.error("Analysis: stopped after {}, it starts again at the next round", stopped);
                break;
            }
        }
        AnalysisSummary summary = round.summary(stopped);
        log.info("Analysis finished with {}: {} to read, {} analyzed, {} reused, {} failed, {} without an answer, {} dollars",
                model.id, postingIds.size(), summary.analyzed(), summary.reused(), summary.failed(),
                summary.noAnswer(), summary.dollars());
        return summary;
    }

    private Outcome analyze(Long id, AnalysisStatus toRead, Round round, Allowance allowance) {
        JobPosting posting = jobPostingRepository.findById(id).orElseThrow();
        if (!posting.isOpen() || posting.getAnalysisStatus() != toRead) {
            // A sync closed it while this round was running, or it was read just before the app was stopped
            return posting.isOpen() && posting.getAnalysisStatus() == AnalysisStatus.DONE ? Outcome.READ : Outcome.GONE;
        }
        if (reuseFacts(id)) {
            round.reused();
            return Outcome.READ;
        }
        JobText text = JobText.of(posting);
        ClaudeClient.Answer answer;
        try {
            // Outside the transaction: Claude takes seconds, and the database must not wait for it
            answer = claudeClient.read(text, model);
        } catch (ClaudeUnavailableException e) {
            log.warn("Analysis of posting {}: Claude did not answer, the attempt does not count: {}", id, e.getMessage());
            round.noAnswer();
            return Outcome.NO_ANSWER;
        }
        allowance.paid(answer.usage());
        round.tokens = round.tokens.plus(answer.usage());

        String problem = answer.problem();
        if (problem == null) {
            try {
                saveFacts(id, AnswerChecker.check(answer.facts(), text));
                round.analyzed();
                return Outcome.READ;
            } catch (UnusableAnswerException e) {
                problem = e.getMessage();
            } catch (RuntimeException e) {
                problem = "facts not saved: " + e;
            }
        }
        log.warn("Analysis of posting {} failed: {}", id, problem);
        if (toRead == AnalysisStatus.WAITING) {
            saveFailure(id, problem);
        }
        round.failed();
        return Outcome.FAILED;
    }

    /** If this model has already read exactly the same text with the instructions of today, its facts are copied: nothing to pay. */
    private boolean reuseFacts(Long id) {
        return Boolean.TRUE.equals(transactionTemplate.execute(status -> {
            JobPosting posting = jobPostingRepository.findById(id).orElseThrow();
            return analysisRepository
                    .findFirstByAnalyzedContentHashAndModelAndInstructionsHashOrderByAnalyzedAtDesc(
                            posting.getContentHash(), model.id, Instructions.HASH)
                    .map(same -> {
                        saveFacts(id, same.facts());
                        return true;
                    })
                    .orElse(false);
        }));
    }

    private void saveFacts(Long id, Facts facts) {
        transactionTemplate.executeWithoutResult(status -> {
            JobPosting posting = jobPostingRepository.findById(id).orElseThrow();
            Analysis analysis = analysisRepository.findByJobPosting(posting).orElseGet(() -> new Analysis(posting));
            analysis.update(facts, model.id, Instant.now());
            analysisRepository.save(analysis);
            posting.analysisDone();
            if (AllowedCountries.isOutside(facts.countries())) {
                // The location filter let it in: its place can be added to the ones to drop
                log.info("Analysis: outside the allowed countries {}: location \"{}\", {} ({})", facts.countries(),
                        posting.getLocation(), posting.getTitle(), posting.getCompany().getName());
            }
        });
    }

    private void saveFailure(Long id, String problem) {
        transactionTemplate.executeWithoutResult(status ->
                jobPostingRepository.findById(id).orElseThrow().analysisFailed(problem, MAX_ATTEMPTS));
    }

    /** Counts what happens in one round. */
    private class Round {

        private int analyzed;
        private int reused;
        private int failed;
        private int noAnswer;
        private int failuresInARow;
        private TokenUsage tokens = TokenUsage.NONE;

        void analyzed() {
            analyzed++;
            failuresInARow = 0;
        }

        void reused() {
            reused++;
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
            return new AnalysisSummary(model.id, analyzed, reused, failed, noAnswer, stopped, tokens, tokens.dollars(model));
        }
    }
}
