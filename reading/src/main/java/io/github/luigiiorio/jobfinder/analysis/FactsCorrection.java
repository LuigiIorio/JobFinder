package io.github.luigiiorio.jobfinder.analysis;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Corrects the known mistakes of Claude in the ads already read, as it happens for the new ones (Corrections). Claude is not
 * asked again, so it is free. Only by command, and first it can be only looked at.
 */
@Service
public class FactsCorrection {

    private final ReadingRepository readingRepository;
    private final ReadingOutbox readingOutbox;
    private final TransactionTemplate transactionTemplate;

    FactsCorrection(ReadingRepository readingRepository, ReadingOutbox readingOutbox, TransactionTemplate transactionTemplate) {
        this.readingRepository = readingRepository;
        this.readingOutbox = readingOutbox;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * What changes in one ad.
     *
     * @param changes one line for each fact: "place: DE / Berlin -> DE, IE / Berlin, Dublin"
     */
    public record Change(Long postingId, String company, String title, String location, List<String> changes) {

        private static List<String> between(Facts old, Facts corrected) {
            List<String> changes = new ArrayList<>();
            add(changes, "place", place(old), place(corrected));
            add(changes, "languages", String.join(", ", old.requiredLanguages()), String.join(", ", corrected.requiredLanguages()));
            add(changes, "level", level(old), level(corrected));
            add(changes, "must already live there", residence(old), residence(corrected));
            return changes;
        }

        private static void add(List<String> changes, String fact, String old, String corrected) {
            if (!old.equals(corrected)) {
                changes.add(fact + ": " + old + " -> " + corrected);
            }
        }

        private static String place(Facts facts) {
            return String.join(", ", facts.countries()) + " / " + String.join(", ", facts.cities());
        }

        private static String level(Facts facts) {
            return facts.otherSeniority() == null ? String.valueOf(facts.seniority()) : facts.seniority() + " or " + facts.otherSeniority();
        }

        private static String residence(Facts facts) {
            return facts.residenceRequired() == null ? "not stated" : facts.residenceRequired() ? "yes" : "no";
        }
    }

    /** Changes nothing. */
    public List<Change> preview() {
        return readingRepository.findOpenAndRead().stream().map(id -> correct(id, false)).flatMap(Optional::stream).toList();
    }

    /** Saves the corrections and sends them to the site. A second time it finds nothing to do. */
    public List<Change> save() {
        List<Change> changes = readingRepository.findOpenAndRead().stream().map(id -> correct(id, true)).flatMap(Optional::stream).toList();
        readingOutbox.sendNew();
        return changes;
    }

    private Optional<Change> correct(Long postingId, boolean save) {
        return transactionTemplate.execute(status -> {
            Reading reading = readingRepository.findToChange(postingId).orElseThrow();
            if (!reading.isReadAsItIsNow()) {
                return Optional.empty(); // the facts are about an older text, and the new one is about to be read
            }
            Facts old = reading.getFacts();
            Facts corrected = Corrections.correct(old, JobText.of(reading));
            if (corrected == old) {
                return Optional.empty();
            }
            if (save) {
                reading.corrected(corrected);
            }
            return Optional.of(new Change(postingId, reading.getCompany(), reading.getTitle(), reading.getLocation(),
                    Change.between(old, corrected)));
        });
    }
}
