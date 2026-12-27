package io.github.luigiiorio.jobfinder.posting;

import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

/** An ad is HTML written by somebody else: only its formatting is kept, no scripts, images, styles or forms. */
public final class SafeHtml {

    private static final Safelist ONLY_FORMATTING = Safelist.basic().addTags("div", "h1", "h2", "h3", "h4", "h5", "h6");

    private SafeHtml() {
    }

    public static String of(String html) {
        return Jsoup.clean(html, ONLY_FORMATTING);
    }
}
