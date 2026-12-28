package io.github.luigiiorio.jobfinder.results;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** The page that says who made the app and how to reach them (R15). */
@Controller
class ContactController {

    @GetMapping("/contact")
    String contact() {
        return "contact";
    }
}
