package io.github.luigiiorio.jobfinder.visit;

import java.io.IOException;
import java.util.Properties;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.stereotype.Component;

/** The country of a time zone. It costs nothing and does not need the address of the computer, but a traveller can be somewhere else. */
@Component
class Countries {

    private final Properties countries;

    Countries() throws IOException {
        countries = PropertiesLoaderUtils.loadProperties(new ClassPathResource("time-zone-countries.properties"));
    }

    /** @return two letters, null if it is not known */
    String of(String zone) {
        return zone == null ? null : countries.getProperty(zone);
    }
}
