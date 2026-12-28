package io.github.luigiiorio.jobfinder.quality;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.analysis.QualityReader;
import io.github.luigiiorio.jobfinder.filter.FilterChoices;
import io.github.luigiiorio.jobfinder.quality.QualityPage.Choice;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

/** The page where I judge the ads of the quality check. Only on my PC: online it does not exist. */
@Controller
@Profile("!online")
class QualityController {

    private final QualityService qualityService;
    private final QualityReader qualityReader;
    private final int dailyLimitInTheSettings;

    QualityController(QualityService qualityService, QualityReader qualityReader,
                      @Value("${jobfinder.analysis.daily-limit}") int dailyLimitInTheSettings) {
        this.qualityService = qualityService;
        this.qualityReader = qualityReader;
        this.dailyLimitInTheSettings = dailyLimitInTheSettings;
    }

    @GetMapping("/quality-check")
    String firstToJudge() {
        return "redirect:/quality-check/" + qualityService.firstToJudge();
    }

    @GetMapping("/quality-check/{number}")
    String page(@PathVariable int number, Model model) {
        model.addAttribute("page", qualityService.page(number));
        model.addAttribute("countries", Stream.of(Locale.getISOCountries())
                .map(code -> new Choice(code, QualityService.countryName(code))).toList());
        model.addAttribute("choices", FilterChoices.all());
        return "quality-check";
    }

    /** Saves the answers of one row. */
    @PostMapping("/quality-check/judgments/{number}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void judge(@PathVariable int number, @RequestBody Map<JudgedFact, List<String>> answers) {
        qualityService.judge(number, answers);
    }

    /**
     * Has Claude read the ads that are missing. It spends real money: the page and the log say how much.
     *
     * @param maxDollars the most that all the readings together can cost
     * @param dailyLimit in place of the one of the settings, for this time only
     * @param round      1 for the odd ads, 2 for the even ones, nothing for all
     */
    @PostMapping("/quality-check/readings")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@RequestParam BigDecimal maxDollars, @RequestParam(required = false) Integer dailyLimit,
              @RequestParam(required = false) Integer round) {
        if (round != null && round != 1 && round != 2) {
            throw new IllegalArgumentException("No such round: " + round); // before spending anything
        }
        qualityReader.readMissing(maxDollars, dailyLimit == null ? dailyLimitInTheSettings : dailyLimit, round);
    }

    @ExceptionHandler
    @ResponseStatus(HttpStatus.NOT_FOUND)
    void noSuchPosting(QualityService.NoSuchPosting e) {
        // 404
    }

    @ExceptionHandler
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    void notAnAnswer(IllegalArgumentException e) {
        // 400
    }
}
