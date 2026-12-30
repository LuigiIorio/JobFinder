package io.github.luigiiorio.jobfinder.browser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.impl.driver.Driver;

/** A Chromium without a window that can only open pages of this computer: a test can never reach a real site. */
class LocalBrowser implements AutoCloseable {

    private static final String NOTHING_OUTSIDE = "--host-resolver-rules=MAP * ~NOTFOUND , EXCLUDE localhost";

    private final Playwright playwright;
    private final Browser browser;

    LocalBrowser() throws IOException, InterruptedException {
        download();
        playwright = Playwright.create();
        browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setArgs(List.of(NOTHING_OUTSIDE)));
    }

    Browser browser() {
        return browser;
    }

    /** Only the first time on a computer. Playwright alone would download three browsers, and here one is enough. */
    private static void download() throws IOException, InterruptedException {
        String said = "";
        for (int attempt = 1; attempt <= 3; attempt++) { // a download can fail, and it must not look like a mistake of the site
            ProcessBuilder install = Driver.ensureDriverInstalled(Map.of(), false).createProcessBuilder();
            install.command().addAll(List.of("install", "--only-shell", "chromium"));
            Process process = install.redirectErrorStream(true).start();
            said = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (process.waitFor() == 0) {
                return;
            }
        }
        throw new IllegalStateException("The browser for the tests could not be downloaded: " + said);
    }

    @Override
    public void close() {
        playwright.close(); // and the browser with it
    }
}
