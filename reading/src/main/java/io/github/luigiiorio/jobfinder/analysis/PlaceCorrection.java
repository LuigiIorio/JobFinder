package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Compares the ads already read with their location field, as it happens for the new ones since LocationField exists. Claude is not
 * asked again, so it is free. Only by command, and first it can be only looked at.
 */
@Service
public class PlaceCorrection {

    private final ReadingRepository readingRepository;
    private final ReadingOutbox readingOutbox;
    private final TransactionTemplate transactionTemplate;

    PlaceCorrection(ReadingRepository readingRepository, ReadingOutbox readingOutbox, TransactionTemplate transactionTemplate) {
        this.readingRepository = readingRepository;
        this.readingOutbox = readingOutbox;
        this.transactionTemplate = transactionTemplate;
    }

    /** What changes in one ad. */
    public record Change(Long postingId, String company, String title, String location, List<String> countries, List<String> cities,
                         List<String> newCountries, List<String> newCities) {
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
            Facts corrected = LocationField.correct(old, reading.getLocation());
            if (corrected == old) {
                return Optional.empty();
            }
            if (save) {
                reading.corrected(corrected);
            }
            return Optional.of(new Change(postingId, reading.getCompany(), reading.getTitle(), reading.getLocation(), old.countries(),
                    old.cities(), corrected.countries(), corrected.cities()));
        });
    }
}
