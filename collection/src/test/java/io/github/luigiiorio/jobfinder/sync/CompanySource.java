package io.github.luigiiorio.jobfinder.sync;

import java.util.List;
import java.util.Map;

/**
 * Where the addresses of new companies come from. To add one: a class that implements this, and one line in FindCompanies.SOURCES.
 * It only says who could be there: the ads, the places and the doubts are the same work for every source.
 */
interface CompanySource {

    /** For the log and for the pull request. */
    String name();

    /** The companies and their names, or the address again if the name is not known. Throws an exception if it does not answer. */
    Map<CompanyAddress, String> companies(FileCache files);

    /** What it could not look at, when the rest worked. */
    default List<String> problems() {
        return List.of();
    }
}
