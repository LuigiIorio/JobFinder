package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;

import io.github.luigiiorio.jobfinder.city.CityFinder.Answer;
import io.github.luigiiorio.jobfinder.city.PlainName;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.sync.LocationFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The cities that our list does not have. The job is in the list of the site anyway, but nobody finds it by its city: we want to know it.
 * An ERROR sends the email of the alarm, so there is one for each city and not for each ad.
 */
@Component
public class UnknownCities {

    private static final Logger log = LoggerFactory.getLogger(UnknownCities.class);

    private final JdbcClient database;

    UnknownCities(JdbcClient database) {
        this.database = database;
    }

    public void lookIn(Analysis analysis) {
        List<String> countries = analysis.getCountries();
        // With another country in the ad the city can be there
        if (!Boolean.TRUE.equals(analysis.getSoftwareDeveloper()) || !countries.stream().allMatch(AllowedCountries::isAllowed)) {
            return;
        }
        analysis.getCities().stream().filter(city -> !LocationFilter.namesOutsidePlace(city) && !PlainName.of(city).isEmpty())
                .filter(city -> AdCities.find(city, countries, null).answer() == Answer.UNKNOWN && isNew(city))
                .forEach(city -> log.error("City not in our list: \"{}\" ({}). Its jobs are shown, but the search by city does not find them",
                        city, String.join(", ", countries)));
    }

    private boolean isNew(String city) {
        return database.sql("INSERT INTO unknown_city (name) VALUES (?) ON CONFLICT DO NOTHING").param(PlainName.of(city)).update() == 1;
    }
}
