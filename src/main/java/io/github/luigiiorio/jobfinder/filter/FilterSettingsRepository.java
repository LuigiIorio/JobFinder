package io.github.luigiiorio.jobfinder.filter;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FilterSettingsRepository extends JpaRepository<FilterSettings, Integer> {

    /** The filters of the only user. The row is created by Flyway. */
    default FilterSettings current() {
        return findById(FilterSettings.ONLY_ROW).orElseThrow();
    }
}
