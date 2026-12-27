package io.github.luigiiorio.jobfinder.filter;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Saves the filters of the user. */
@Controller
class FilterController {

    private final FilterSettingsRepository repository;

    FilterController(FilterSettingsRepository repository) {
        this.repository = repository;
    }

    @PostMapping("/filters")
    String save(@ModelAttribute FilterForm form, RedirectAttributes redirect) {
        if (form.minYears() != null && form.maxYears() != null && form.minYears() > form.maxYears()) {
            redirect.addFlashAttribute("filterError",
                    "Filters not saved: the minimum years of experience are more than the maximum.");
        } else {
            FilterSettings settings = repository.current();
            form.applyTo(settings);
            repository.save(settings);
        }
        return "redirect:/";
    }
}
