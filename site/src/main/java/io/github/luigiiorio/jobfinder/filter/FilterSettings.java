package io.github.luigiiorio.jobfinder.filter;

import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.analysis.AdCities;
import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.Moving;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.posting.WorkMode;

/**
 * What a visitor is looking for: as they choose it on the page, and as their browser or their account keeps it (VisitorFilters).
 * Both can be changed by hand, so what is not among the choices of the page is left out.
 * One rule for all: who chooses something sees only the jobs that say it. The page says how many others do not say it. The reasons are in docs/02-requirements.md.
 *
 * @param where      only the list it names is kept, so countries and cities are never mixed
 * @param cities     as ChosenCity writes them
 * @param levels     empty for all, like the others below
 * @param languages  the ones the visitor speaks
 * @param relocation OPEN_TO_RELOCATION for the button "Relocation welcome", or empty
 */
public record FilterSettings(Where where, List<String> countries, List<String> cities, List<Seniority> levels, List<String> languages,
                             List<WorkMode> workModes, List<Relocation> relocation) {

    /** Without choices: every job. */
    public static final FilterSettings NONE = new FilterSettings(null, null, null, null, null, null, null);

    /** An object, so it can stand next to null in a choice of three answers. */
    private static final Boolean YES = true;
    /** More of them would not fit in what a browser keeps. */
    private static final int MOST_CITIES = 200;

    public enum Where {
        EVERYWHERE, COUNTRIES, CITIES
    }

    /** What an ad can leave without an answer, in the words of the page. */
    public enum Question {
        CITY("the city"), LEVEL("the level"), LANGUAGES("the languages"), WORK_MODE("the work mode"), RELOCATION("if you can relocate");

        private final String words;

        Question(String words) {
            this.words = words;
        }

        /** "the level, the languages or the work mode". */
        public static String inWords(Set<Question> questions) {
            List<String> all = questions.stream().sorted().map(question -> question.words).toList();
            return all.size() < 2 ? String.join("", all) : String.join(", ", all.subList(0, all.size() - 1)) + " or " + all.getLast();
        }
    }

    public enum Relocation {

        /**
         * Until 30 December 2026 it hid the jobs for people who already live there. Now it means nothing, and it is here because the links
         * and the filters of that time still have it: a browser keeps its filters for a year.
         */
        NOT_ONLY_RESIDENTS,
        OPEN_TO_RELOCATION
    }

    public FilterSettings {
        where = where == null ? Where.EVERYWHERE : where;
        countries = where == Where.COUNTRIES ? among(AllowedCountries.CODES, countries) : List.of();
        cities = where == Where.CITIES ? readable(cities) : List.of();
        levels = once(levels);
        languages = among(Set.copyOf(FilterChoices.LANGUAGES), languages);
        workModes = once(workModes);
        relocation = once(relocation).stream().filter(Relocation.OPEN_TO_RELOCATION::equals).toList();
    }

    /**
     * What the visitor asked for and the ad does not say. Empty if the job is for them.
     * No answer at all (Optional.empty) if the ad says something else. The place of the job must be known.
     *
     * If the ad contradicts itself, one of its answers is enough: the job is in the list of who looks for hybrid and of who looks for
     * remote, and says there that it is not clear.
     *
     * @param places         the cities of the ad
     * @param possibleModes  not always the ones of the facts: when the text does not say it, the job board can. Empty if nobody says it
     * @param possibleLevels not always the ones of the facts: the same job in many places has one answer
     * @param moving         null if the ad does not say it, or is not clear
     */
    public Optional<Set<Question>> unanswered(Analysis facts, AdCities places, List<WorkMode> possibleModes, List<Seniority> possibleLevels,
                                              Moving moving) {
        Map<Question, Boolean> answers = new EnumMap<>(Question.class);
        answers.put(Question.CITY, placeMatches(facts, places, possibleModes));
        answers.put(Question.LEVEL, oneIsAmong(levels, possibleLevels));
        answers.put(Question.LANGUAGES, languages.isEmpty() ? YES : languagesMatch(facts));
        answers.put(Question.WORK_MODE, oneIsAmong(workModes, possibleModes));
        answers.put(Question.RELOCATION, relocation.isEmpty() ? YES : moving == null ? null : (Boolean) (moving == Moving.WELCOME));
        if (answers.containsValue(false)) {
            return Optional.empty();
        }
        return Optional.of(answers.keySet().stream().filter(question -> answers.get(question) == null)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Question.class))));
    }

    /** Null if the ad does not say it, like the ones below. */
    private static <T> Boolean oneIsAmong(List<T> chosen, List<T> possible) {
        return chosen.isEmpty() ? YES : possible.isEmpty() ? null : (Boolean) possible.stream().anyMatch(chosen::contains);
    }

    private Boolean placeMatches(Analysis facts, AdCities places, List<WorkMode> possibleModes) {
        boolean anywhere = facts.getCountries().contains(AllowedCountries.ANYWHERE);
        if (!countries.isEmpty()) {
            return anywhere || countries.stream().anyMatch(facts.getCountries()::contains);
        }
        if (cities.isEmpty() || namesAChosenCity(places)) {
            return true;
        }
        if (!anywhere && cities.stream().map(ChosenCity::countryOf).noneMatch(facts.getCountries()::contains)) {
            return false;
        }
        // A remote job can be done living in that city. Another one can still be there, if the ad names only the country, a city that we do
        // not know, or only a city outside: "San Francisco or Europe" does not say where in Europe
        return possibleModes.contains(WorkMode.REMOTE) ? YES : places.inDoubt() || places.cities().isEmpty() ? null : (Boolean) false;
    }

    /** Also for the remote jobs. */
    public boolean namesAChosenCity(AdCities places) {
        return places.cities().stream().map(ChosenCity::keyOf).anyMatch(cities::contains);
    }

    /**
     * Somebody goes to work in one of the chosen cities. False for the remote jobs, also when the ad names the city: like in the lists
     * with an address of their own (/jobs/berlin), they are the ones to do from there.
     */
    public boolean isInAChosenCity(AdCities places, List<WorkMode> possibleModes) {
        return namesAChosenCity(places) && !possibleModes.equals(List.of(WorkMode.REMOTE));
    }

    /** All the languages of the ad are needed, but only one where the ad gives a choice. */
    private Boolean languagesMatch(Analysis facts) {
        List<Analysis.Languages> possible = facts.possibleLanguages();
        return possible.isEmpty() ? null : (Boolean) possible.stream().anyMatch(all -> areEnough(all.required(), all.choice()));
    }

    private boolean areEnough(List<String> required, List<String> choice) {
        return required.stream().allMatch(language -> languages.contains(language) || choice.contains(language))
                && (choice.isEmpty() || choice.stream().anyMatch(languages::contains));
    }

    public boolean inUse() {
        return !(countries.isEmpty() && cities.isEmpty() && levels.isEmpty() && languages.isEmpty() && workModes.isEmpty() && relocation.isEmpty());
    }

    /** "Germany, France", "Berlin +3", "All countries". */
    public String placesInWords() {
        return cities.isEmpty() ? inWords(countries.stream().map(AllowedCountries::nameOf).toList(), "All countries") : inWords(cities.stream().map(ChosenCity::nameOf).toList(), null);
    }

    /** The chosen cities with their country, as the search writes them: "Milan, Italy". */
    public Map<String, String> citiesInFull() {
        Map<String, String> names = new LinkedHashMap<>();
        cities.forEach(city -> names.put(city, ChosenCity.inFull(city)));
        return names;
    }

    /** The same search in all the country of the chosen cities, for when they have no jobs. */
    public FilterSettings inTheWholeCountry() {
        return new FilterSettings(Where.COUNTRIES, cities.stream().map(ChosenCity::countryOf).toList(), null, levels, languages, workModes, relocation);
    }

    public String languagesInWords() {
        return inWords(languages, "Any");
    }

    /** Short enough for a button. */
    private static String inWords(List<String> chosen, String none) {
        return switch (chosen.size()) {
            case 0 -> none;
            case 1, 2 -> String.join(", ", chosen);
            default -> chosen.getFirst() + " +" + (chosen.size() - 1);
        };
    }

    FilterSettings withLevels(List<Seniority> others) {
        return new FilterSettings(where, countries, cities, others, languages, workModes, relocation);
    }

    FilterSettings withLanguages(List<String> others) {
        return new FilterSettings(where, countries, cities, levels, others, workModes, relocation);
    }

    FilterSettings withRelocation(List<Relocation> others) {
        return new FilterSettings(where, countries, cities, levels, languages, workModes, others);
    }

    private static List<String> among(Set<String> choices, List<String> chosen) {
        return once(chosen).stream().filter(choices::contains).toList();
    }

    private static List<String> readable(List<String> cities) {
        return once(once(cities).stream().map(ChosenCity::readable).toList()).stream().limit(MOST_CITIES).toList();
    }

    /** An empty value, written by hand, arrives as a null. */
    private static <T> List<T> once(Collection<T> chosen) {
        return chosen == null ? List.of() : chosen.stream().filter(Objects::nonNull).distinct().toList();
    }

    /** As they are written in an address: "where" is always there, so no filters is different from not saying them. */
    public Map<String, String> asParameters() {
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("where", where.name());
        Map<String, List<?>> chosen = new LinkedHashMap<>();
        chosen.put("countries", countries);
        chosen.put("cities", cities);
        chosen.put("levels", levels);
        chosen.put("languages", languages);
        chosen.put("workModes", workModes);
        chosen.put("relocation", relocation);
        chosen.forEach((name, values) -> {
            if (!values.isEmpty()) {
                parameters.put(name, values.stream().map(Object::toString).collect(Collectors.joining(",")));
            }
        });
        return parameters;
    }
}
