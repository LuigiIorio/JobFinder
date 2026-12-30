package io.github.luigiiorio.jobfinder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** The browser keeps the scripts and the styles only when their address changes with them. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class FilesOfThePagesTest {

    private static final Pattern FILE = Pattern.compile("(?:src|href)=\"(/[^\"/]+\\.(?:js|css|svg)[^\"]*)\"");

    @Autowired
    MockMvc mockMvc;

    @Test
    void everyFileOfAPageIsKeptByTheBrowser() throws Exception {
        String home = mockMvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> files = FILE.matcher(home).results().map(found -> found.group(1)).distinct().toList();

        assertThat(files).hasSizeGreaterThanOrEqualTo(8).allMatch(file -> file.matches("/[a-z]+\\.(js|css|svg)\\?v=[0-9a-f]{8}"));
        for (String file : files) {
            mockMvc.perform(get(file)).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "max-age=31536000, private, immutable"))
                    .andExpect(header().doesNotExist("Pragma"));
        }
    }

    /** During an update the two versions of the site answer together: a page of the new one can get a script of the old one. */
    @ParameterizedTest
    @ValueSource(strings = {"/jobs.js", "/jobs.js?v=00000000", "/"})
    void anythingElseIsAskedAgain(String address) throws Exception {
        mockMvc.perform(get(address)).andExpect(status().isOk()).andExpect(header().string("Cache-Control", containsString("no-store")));
    }
}
