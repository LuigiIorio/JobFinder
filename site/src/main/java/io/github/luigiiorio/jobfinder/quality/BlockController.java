package io.github.luigiiorio.jobfinder.quality;

import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.analysis.Block;
import io.github.luigiiorio.jobfinder.analysis.BlockCheck;
import io.github.luigiiorio.jobfinder.analysis.BlockReader;
import io.github.luigiiorio.jobfinder.analysis.BlockRefused;
import io.github.luigiiorio.jobfinder.analysis.ReadAgain;
import io.swagger.v3.oas.annotations.Hidden;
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
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * The commands to read the old postings in blocks. I use them with infra/read-old-ads.ps1. They all ask for the password.
 * Not in the API docs: they are needed only once, and when the old postings are read they go away.
 */
@Hidden
@RestController
@RequestMapping("/analysis/blocks")
class BlockController {

    private final BlockReader blockReader;
    private final BlockCheck blockCheck;
    private final ReadAgain readAgain;

    BlockController(BlockReader blockReader, BlockCheck blockCheck, ReadAgain readAgain) {
        this.blockReader = blockReader;
        this.blockCheck = blockCheck;
        this.readAgain = readAgain;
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
        String site = ServletUriComponentsBuilder.fromCurrentContextPath().toUriString();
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

    @ExceptionHandler
    ResponseEntity<Map<String, String>> notNow(BlockRefused e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("problem", e.getMessage()));
    }
}
