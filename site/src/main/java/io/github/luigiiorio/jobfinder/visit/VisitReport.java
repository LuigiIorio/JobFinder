package io.github.luigiiorio.jobfinder.visit;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What the private page shows.
 *
 * @param since    the first day with a visit, null if there is none yet
 * @param days     the last 30, from the first day that was counted: the days before it are not zero, they are not known
 * @param chosen   how many times each filter was chosen
 * @param nothing  the filters of the searches that found no jobs
 */
public record VisitReport(LocalDate since, List<Period> periods, List<Day> days, List<Row> sites, List<Row> countries,
                          List<Row> chosen, List<Row> nothing, Accounts accounts) {

    private static final int MOST_ROWS = 20;

    /** @param applyVisitors like the visitors, the sum of the ones of each day */
    public record Numbers(int visitors, int pages, int adsOpened, int applyClicks, int applyVisitors, int searches, int searchesWithoutJobs) {

        static final Numbers NONE = new Numbers(0, 0, 0, 0, 0, 0, 0);

        Numbers plus(Numbers other) {
            return new Numbers(visitors + other.visitors, pages + other.pages, adsOpened + other.adsOpened, applyClicks + other.applyClicks,
                    applyVisitors + other.applyVisitors, searches + other.searches, searchesWithoutJobs + other.searchesWithoutJobs);
        }
    }

    public record Day(LocalDate date, Numbers numbers) {
    }

    public record Period(String name, Numbers numbers) {
    }

    enum Kind {
        SITE, COUNTRY
    }

    record Origin(LocalDate date, Kind kind, String name, int visitors) {
    }

    record FilterDay(LocalDate date, Search.Filter filter, int chosen, int withoutJobs) {
    }

    /**
     * The ones that exist now: a deleted account leaves nothing behind.
     *
     * @param back seen again at least 24 hours after they were made
     */
    public record Accounts(long all, long back) {
    }

    /** @param counts one number for each period */
    public record Row(String name, List<Integer> counts) {
    }

    /** One number of one day, with the name it has in the page. */
    private record Count(LocalDate date, String name, int number) {
    }

    /** @param days all of them, the oldest first */
    static VisitReport of(LocalDate today, List<Day> days, List<Origin> origins, List<FilterDay> filters, Accounts accounts) {
        Map<String, Predicate<LocalDate>> dates = new LinkedHashMap<>();
        dates.put("Oggi", today::equals);
        dates.put("Ultimi 7 giorni", day -> day.isAfter(today.minusDays(7)));
        dates.put("Ultimi 30 giorni", day -> day.isAfter(today.minusDays(30)));
        dates.put("Totale", day -> true);

        List<Period> periods = dates.entrySet().stream().map(period -> new Period(period.getKey(), days.stream()
                .filter(day -> period.getValue().test(day.date())).map(Day::numbers).reduce(Numbers.NONE, Numbers::plus))).toList();
        LocalDate since = days.isEmpty() ? null : days.getFirst().date();
        return new VisitReport(since, periods, everyDay(since, today, days),
                withUnknown(rows(ofKind(Kind.SITE, origins), dates), periods, "Diretto o non detto dal browser"),
                withUnknown(rows(ofKind(Kind.COUNTRY, origins), dates), periods, "Non si sa"),
                rows(filters.stream().map(day -> new Count(day.date(), name(day.filter()), day.chosen())), dates),
                rows(filters.stream().map(day -> new Count(day.date(), name(day.filter()), day.withoutJobs())), dates), accounts);
    }

    /** A day without visits has no row in the database, but the chart needs it. */
    private static List<Day> everyDay(LocalDate since, LocalDate today, List<Day> days) {
        if (since == null) {
            return List.of();
        }
        Map<LocalDate, Numbers> known = days.stream().collect(Collectors.toMap(Day::date, Day::numbers));
        LocalDate first = since.isAfter(today.minusDays(29)) ? since : today.minusDays(29);
        return first.datesUntil(today.plusDays(1)).map(date -> new Day(date, known.getOrDefault(date, Numbers.NONE))).toList();
    }

    private static Stream<Count> ofKind(Kind kind, List<Origin> origins) {
        return origins.stream().filter(origin -> origin.kind() == kind)
                .map(origin -> new Count(origin.date(), kind == Kind.COUNTRY ? country(origin.name()) : origin.name(), origin.visitors()));
    }

    private static String country(String code) {
        return Locale.of("", code).getDisplayCountry(Locale.ITALIAN);
    }

    /** A filter that the site does not have any more keeps the name it had. */
    private static String name(Search.Filter filter) {
        String value = filter.value();
        return switch (filter.kind()) {
            case "countries" -> "Paese: " + country(value);
            case "cities" -> "Città: " + value;
            case "levels" -> "Livello: " + inWords(value);
            case "languages" -> "Lingua: " + value;
            case "workModes" -> "Modalità: " + inWords(value);
            case "relocation" -> "Trasferimento: " + (value.equals("OPEN_TO_RELOCATION") ? "Relocation welcome" : inWords(value)); // as in the button
            default -> filter.kind() + ": " + value;
        };
    }

    /** "JUNIOR" is "junior". */
    private static String inWords(String constant) {
        return constant.toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    /** The biggest first. The names left out are together in the last row. */
    private static List<Row> rows(Stream<Count> counts, Map<String, Predicate<LocalDate>> dates) {
        List<Row> named = counts.filter(count -> count.number() > 0).collect(Collectors.groupingBy(Count::name)).entrySet().stream()
                .map(same -> new Row(same.getKey(), dates.values().stream()
                        .map(period -> same.getValue().stream().filter(count -> period.test(count.date())).mapToInt(Count::number).sum()).toList()))
                .sorted(Comparator.comparing((Row row) -> row.counts().getLast()).reversed().thenComparing(Row::name)).toList();
        if (named.size() <= MOST_ROWS) {
            return named;
        }
        List<Row> rows = new ArrayList<>(named.subList(0, MOST_ROWS));
        rows.add(new Row("Altri", sums(named.subList(MOST_ROWS, named.size()), dates.size())));
        return rows;
    }

    /** One more row, for the visitors without a name: so the sum is right. */
    private static List<Row> withUnknown(List<Row> rows, List<Period> periods, String unknown) {
        List<Integer> known = sums(rows, periods.size());
        List<Integer> missing = new ArrayList<>();
        for (int i = 0; i < periods.size(); i++) {
            missing.add(periods.get(i).numbers().visitors() - known.get(i));
        }
        if (missing.getLast() <= 0) {
            return rows;
        }
        List<Row> all = new ArrayList<>(rows);
        all.add(new Row(unknown, missing));
        return all;
    }

    private static List<Integer> sums(List<Row> rows, int periods) {
        List<Integer> sums = new ArrayList<>();
        for (int i = 0; i < periods; i++) {
            int period = i;
            sums.add(rows.stream().mapToInt(row -> row.counts().get(period)).sum());
        }
        return sums;
    }
}
