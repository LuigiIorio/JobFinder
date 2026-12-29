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

/**
 * What the private page shows.
 *
 * @param since    the first day with a visit, null if there is none yet
 * @param days     the last 30, from the first day that was counted: the days before it are not zero, they are not known
 * @param accounts the ones that exist now: a deleted account leaves nothing behind
 */
public record VisitReport(LocalDate since, List<Period> periods, List<Day> days, List<Row> sites, List<Row> countries, long accounts) {

    private static final int MOST_ROWS = 20;

    public record Numbers(int visitors, int pages, int adsOpened, int applyClicks) {

        static final Numbers NONE = new Numbers(0, 0, 0, 0);

        Numbers plus(Numbers other) {
            return new Numbers(visitors + other.visitors, pages + other.pages, adsOpened + other.adsOpened, applyClicks + other.applyClicks);
        }
    }

    public record Day(LocalDate date, Numbers numbers) {
    }

    public record Period(String name, Numbers numbers) {
    }

    record Origin(LocalDate date, boolean country, String name, int visitors) {
    }

    /** @param visitors one number for each period */
    public record Row(String name, List<Integer> visitors) {
    }

    /** @param days all of them, the oldest first */
    static VisitReport of(LocalDate today, List<Day> days, List<Origin> origins, long accounts) {
        Map<String, Predicate<LocalDate>> dates = new LinkedHashMap<>();
        dates.put("Oggi", today::equals);
        dates.put("Ultimi 7 giorni", day -> day.isAfter(today.minusDays(7)));
        dates.put("Ultimi 30 giorni", day -> day.isAfter(today.minusDays(30)));
        dates.put("Totale", day -> true);

        List<Period> periods = dates.entrySet().stream().map(period -> new Period(period.getKey(), days.stream()
                .filter(day -> period.getValue().test(day.date())).map(Day::numbers).reduce(Numbers.NONE, Numbers::plus))).toList();
        LocalDate since = days.isEmpty() ? null : days.getFirst().date();
        return new VisitReport(since, periods, everyDay(since, today, days),
                rows(origins.stream().filter(origin -> !origin.country()).toList(), periods, dates, "Diretto o non detto dal browser"),
                rows(origins.stream().filter(Origin::country).toList(), periods, dates, "Non si sa"), accounts);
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

    /** The biggest first. The last rows make the sum right: the names left out, and the visitors without a name. */
    private static List<Row> rows(List<Origin> origins, List<Period> periods, Map<String, Predicate<LocalDate>> dates, String unknown) {
        List<Row> named = origins.stream().collect(Collectors.groupingBy(Origin::name)).values().stream()
                .map(same -> new Row(same.getFirst().country() ? Locale.of("", same.getFirst().name()).getDisplayCountry(Locale.ITALIAN)
                        : same.getFirst().name(), dates.values().stream()
                        .map(period -> same.stream().filter(origin -> period.test(origin.date())).mapToInt(Origin::visitors).sum()).toList()))
                .sorted(Comparator.comparing((Row row) -> row.visitors().getLast()).reversed().thenComparing(Row::name)).toList();
        List<Row> rows = new ArrayList<>(named.stream().limit(MOST_ROWS).toList());
        if (named.size() > MOST_ROWS) {
            rows.add(sum("Altri", named.subList(MOST_ROWS, named.size()), periods.size()));
        }
        Row all = sum("", named, periods.size());
        List<Integer> missing = new ArrayList<>();
        for (int i = 0; i < periods.size(); i++) {
            missing.add(periods.get(i).numbers().visitors() - all.visitors().get(i));
        }
        if (missing.getLast() > 0) {
            rows.add(new Row(unknown, missing));
        }
        return rows;
    }

    private static Row sum(String name, List<Row> rows, int periods) {
        List<Integer> sums = new ArrayList<>();
        for (int i = 0; i < periods; i++) {
            int period = i;
            sums.add(rows.stream().mapToInt(row -> row.visitors().get(period)).sum());
        }
        return new Row(name, sums);
    }
}
