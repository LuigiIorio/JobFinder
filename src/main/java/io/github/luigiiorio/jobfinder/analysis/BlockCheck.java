package io.github.luigiiorio.jobfinder.analysis;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Another model reads some postings of a block again, without seeing what the app says about them. It is not called from
 * here and costs nothing on the API: it is a session of Claude Code that reads files and writes files.
 */
@Service
public class BlockCheck {

    private static final PostingAnswer.Contract NO_CONTRACT =
            new PostingAnswer.Contract(PostingAnswer.AnswerSource.NOT_STATED, "", Optional.empty());

    private final BlockReader blockReader;
    private final ReadingBlockPostingRepository blockPostingRepository;
    private final AnalysisRepository analysisRepository;
    private final JobPostingRepository jobPostingRepository;
    private final String model;
    private final int sampleSize;
    private final JsonMapper json = new JsonMapper();

    BlockCheck(BlockReader blockReader, ReadingBlockPostingRepository blockPostingRepository, AnalysisRepository analysisRepository,
               JobPostingRepository jobPostingRepository, @Value("${jobfinder.analysis.model}") String model,
               @Value("${jobfinder.analysis.blocks.sample}") int sampleSize) {
        this.blockReader = blockReader;
        this.blockPostingRepository = blockPostingRepository;
        this.analysisRepository = analysisRepository;
        this.jobPostingRepository = jobPostingRepository;
        this.model = model;
        this.sampleSize = sampleSize;
    }

    /**
     * What the other model gets.
     *
     * @param task what to do, the form of the answer and the rules
     */
    public record Sample(int block, String task, List<Ad> ads) {
    }

    /** Only what the app gave to Claude. Not one word about the answers. */
    public record Ad(Long id, String title, String location, String text) {
    }

    /**
     * One posting with the two answers.
     *
     * @param other   null if it cannot be compared
     * @param problem why the answer of the other model is missing or cannot be used, null if it can
     * @param changed the company changed the text in the meantime: the two did not read the same ad
     */
    public record Compared(Long id, String title, String company, Facts app, Facts other, String problem, boolean changed) {
    }

    /** The postings are chosen at random the first time. After that they are always the same ones. */
    @Transactional
    public Sample sample(int block) {
        blockReader.finishedBlock(block);
        List<ReadingBlockPosting> postings = blockPostingRepository.findByBlockNumberOrderById(block);
        if (postings.stream().allMatch(posting -> posting.getSampleHash() == null)) {
            choose(postings);
        }
        List<Ad> ads = postings.stream().filter(posting -> posting.getSampleHash() != null)
                .map(posting -> new Object() {
                    final String hash = posting.getSampleHash();
                    final JobPosting ad = jobPostingRepository.findById(posting.getJobPostingId()).orElseThrow();
                })
                .filter(chosen -> chosen.ad.getContentHash().equals(chosen.hash))
                .map(chosen -> {
                    JobText text = JobText.of(chosen.ad);
                    return new Ad(chosen.ad.getId(), text.title(), text.location(), text.description());
                }).toList();
        if (ads.isEmpty()) {
            throw new BlockRefused("Block " + block + " has no ad to check");
        }
        return new Sample(block, task(), ads);
    }

    private void choose(List<ReadingBlockPosting> postings) {
        List<ReadingBlockPosting> shuffled = new ArrayList<>(postings);
        Collections.shuffle(shuffled);
        int chosen = 0;
        for (ReadingBlockPosting posting : shuffled) {
            if (chosen == sampleSize) {
                return;
            }
            if (posting.getOutcome() == Allowance.Outcome.READ) {
                JobPosting ad = jobPostingRepository.findById(posting.getJobPostingId()).orElseThrow();
                if (hasFactsAbout(ad, ad.getContentHash())) {
                    posting.inTheSample(ad.getContentHash());
                    chosen++;
                }
            }
        }
    }

    /**
     * The two answers about every posting of the sample.
     *
     * @param otherModel who answered: it must not be the model of the app, which would make the same mistakes
     * @param answers    the text of every answer, by id of the posting
     */
    @Transactional(readOnly = true)
    public List<Compared> compare(int block, String otherModel, Map<Long, String> answers) {
        blockReader.finishedBlock(block);
        if (otherModel.isBlank() || otherModel.strip().equals(model)) {
            throw new BlockRefused("The check needs a model different from " + model + ", the one of the app");
        }
        List<Compared> compared = blockPostingRepository.findByBlockNumberOrderById(block).stream()
                .filter(posting -> posting.getSampleHash() != null)
                .map(posting -> compare(posting, answers.get(posting.getJobPostingId()))).toList();
        if (compared.isEmpty()) {
            throw new BlockRefused("Block " + block + " has no sample yet: prepare it first");
        }
        return compared;
    }

    /** Every posting of the sample has its two answers: now the block can be approved. */
    public void done(int block) {
        blockReader.checked(block);
    }

    private Compared compare(ReadingBlockPosting posting, String answer) {
        JobPosting ad = jobPostingRepository.findById(posting.getJobPostingId()).orElseThrow();
        Facts app = analysisRepository.findByJobPosting(ad).map(Analysis::facts).orElse(null);
        Facts other = null;
        String problem = null;
        boolean changed = app == null || !hasFactsAbout(ad, posting.getSampleHash());
        if (!changed && answer == null) {
            problem = "no answer";
        } else if (!changed) {
            try {
                // The same checks as for the answers of the app: also here a sentence must really be in the ad
                other = AnswerChecker.check(parse(answer), JobText.of(ad));
            } catch (UnusableAnswerException e) {
                problem = e.getMessage();
            } catch (RuntimeException e) {
                problem = "not in the right form: " + e.getMessage();
            }
        }
        return new Compared(ad.getId(), ad.getTitle(), ad.getCompany().getName(), app, other, problem, changed);
    }

    private PostingAnswer parse(String answer) {
        PostingAnswer read = json.readValue(answer, PostingAnswer.class);
        return new PostingAnswer(read.softwareDeveloper(), read.place(), read.minYears(), read.seniority(), read.requiredLanguages(),
                read.residenceRequired(), read.workMode(), NO_CONTRACT, List.of());
    }

    /** Is this still the text of the ad, and the one the app read? */
    private boolean hasFactsAbout(JobPosting ad, String contentHash) {
        return ad.getContentHash().equals(contentHash) && analysisRepository.findByJobPosting(ad)
                .filter(analysis -> analysis.getAnalyzedContentHash().equals(contentHash)).isPresent();
    }

    static String task() {
        try {
            return new ClassPathResource("block-check.md").getContentAsString(StandardCharsets.UTF_8).replace("\r\n", "\n") + Instructions.TEXT;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
