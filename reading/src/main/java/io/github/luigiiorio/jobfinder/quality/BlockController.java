package io.github.luigiiorio.jobfinder.quality;

import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.analysis.Block;
import io.github.luigiiorio.jobfinder.analysis.BlockCheck;
import io.github.luigiiorio.jobfinder.analysis.BlockReader;
import io.github.luigiiorio.jobfinder.analysis.BlockRefused;
import io.github.luigiiorio.jobfinder.analysis.PlaceCorrection;
import io.github.luigiiorio.jobfinder.analysis.ReadAgain;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The commands to read in blocks many postings that arrive together. I use them with infra/read-old-ads.ps1. They all ask for the password.
 * They stay after the old postings: every time the title filter gets wider, the new ones are read in the same way.
 */
@RestController
@RequestMapping("/analysis/blocks")
class BlockController {

    private final BlockReader blockReader;
    private final BlockCheck blockCheck;
    private final ReadAgain readAgain;
    private final PlaceCorrection placeCorrection;
    private final String site;

    BlockController(BlockReader blockReader, BlockCheck blockCheck, ReadAgain readAgain, PlaceCorrection placeCorrection,
                    @Value("${jobfinder.site.address}") String site) {
        this.site = site;
        this.blockReader = blockReader;
        this.blockCheck = blockCheck;
        this.readAgain = readAgain;
        this.placeCorrection = placeCorrection;
    }

    /** @param same how many ads have the same answers, out of the ones that can be compared */
    record Comparison(boolean complete, int same, int ads, String report) {
    }

    @GetMapping
    List<Block> blocks() {
        return blockReader.blocks();
    }

    /** Spends real money, up to the maximum of the block. */
    @PostMapping
    Block start() {
        return blockReader.start();
    }

    @PostMapping("/{number}/sample")
    BlockCheck.Sample sample(@PathVariable int number) {
        return blockCheck.sample(number);
    }

    /** @param answers the text of every answer, by id of the posting */
    @PostMapping("/{number}/comparison")
    Comparison compare(@PathVariable int number, @RequestParam String model, @RequestBody Map<Long, String> answers) {
        BlockReport report = new BlockReport(number, model.strip(), site, blockCheck.compare(number, model, answers));
        if (report.complete()) {
            blockCheck.done(number);
        }
        return new Comparison(report.complete(), report.same(), report.ads(), report.write());
    }

    @PostMapping("/{number}/approval")
    Block approve(@PathVariable int number) {
        return blockReader.approve(number);
    }

    /** The ads read with older instructions. */
    @GetMapping("/again")
    ReadAgain.Status toReadAgain() {
        return readAgain.status();
    }

    /** Spends real money, up to jobfinder.analysis.again.max-dollars. */
    @PostMapping("/again")
    ReadAgain.Status readAgain() {
        return readAgain.start();
    }

    /** The ads that the app stopped trying to read, with the reason. */
    @GetMapping("/failed")
    List<ReadAgain.Failed> failed() {
        return readAgain.failed();
    }

    /** One more try for them. Spends real money, up to jobfinder.analysis.again.failed-max-dollars. */
    @PostMapping("/failed")
    ReadAgain.Status readFailed() {
        return readAgain.startFailed();
    }

    /** The ads already read whose place does not agree with their location field. Changes nothing. */
    @GetMapping("/places")
    List<PlaceCorrection.Change> placesToCorrect() {
        return placeCorrection.preview();
    }

    /** Corrects them, also on the site. Claude is not asked: it is free. */
    @PostMapping("/places")
    List<PlaceCorrection.Change> correctPlaces() {
        return placeCorrection.save();
    }

    @ExceptionHandler
    ResponseEntity<Map<String, String>> notNow(BlockRefused e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("problem", e.getMessage()));
    }
}
