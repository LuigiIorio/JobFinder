package io.github.luigiiorio.jobfinder.visit;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.TimeUnit;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Counts the visits in numbers for each day. The rules, with their reasons, are in docs/04-domain-model.md.
 * All the copies of the site add to the same rows, so they never have to know about each other.
 */
@Service
public class VisitService {

    /** More than a person does in a day: a program is trying to make the numbers grow. */
    static final int MOST_IN_A_DAY = 1000;

    private final JdbcClient database;
    private final ZoneId zone;
    private final SecureRandom random = new SecureRandom();

    VisitService(JdbcClient database, @Value("${jobfinder.sync.zone}") ZoneId zone) {
        this.database = database;
        this.zone = zone;
    }

    @Transactional
    public void count(Visit visit, Instant now) {
        LocalDate day = day(now);
        byte[] code = code(visit, secret(day));
        int events = database.sql("""
                insert into visitor_today (day, code, events) values (?, ?, 1)
                on conflict (day, code) do update set events = visitor_today.events + 1
                returning events""").params(day, code).query(Integer.class).single();
        if (events > MOST_IN_A_DAY) {
            return;
        }
        boolean first = events == 1;
        boolean firstApply = visit.apply()
                && database.sql("update visitor_today set applied = true where day = ? and code = ? and not applied").params(day, code).update() == 1;
        Search search = visit.search();
        database.sql("""
                insert into visit_day (day, visitors, pages, ads_opened, apply_clicks, apply_visitors, searches, searches_without_jobs)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                on conflict (day) do update set visitors = visit_day.visitors + excluded.visitors, pages = visit_day.pages + excluded.pages,
                    ads_opened = visit_day.ads_opened + excluded.ads_opened, apply_clicks = visit_day.apply_clicks + excluded.apply_clicks,
                    apply_visitors = visit_day.apply_visitors + excluded.apply_visitors, searches = visit_day.searches + excluded.searches,
                    searches_without_jobs = visit_day.searches_without_jobs + excluded.searches_without_jobs""")
                .params(day, one(first), one(visit.page()), one(visit.adOpened()), one(visit.apply()), one(firstApply), one(search != null),
                        one(search != null && search.nothing())).update();
        if (search != null) {
            search.filters().forEach(filter -> addFilter(day, filter, search.chosen().contains(filter), search.nothing()));
        }
        // Only with the first page of the day: after a login the site before this one is Google or GitHub
        if (first) {
            addOrigin(day, "SITE", visit.site());
            addOrigin(day, "COUNTRY", visit.country());
        }
    }

    private void addOrigin(LocalDate day, String kind, String name) {
        if (name != null) {
            database.sql("""
                    insert into visit_origin (day, kind, name, visitors) values (?, ?, ?, 1)
                    on conflict (day, kind, name) do update set visitors = visit_origin.visitors + 1""").params(day, kind, name).update();
        }
    }

    private void addFilter(LocalDate day, Search.Filter filter, boolean chosen, boolean nothing) {
        if (chosen || nothing) {
            database.sql("""
                    insert into visit_filter (day, kind, value, chosen, without_jobs) values (?, ?, ?, ?, ?)
                    on conflict (day, kind, value) do update set chosen = visit_filter.chosen + excluded.chosen,
                        without_jobs = visit_filter.without_jobs + excluded.without_jobs""")
                    .params(day, filter.kind(), filter.value(), one(chosen), one(nothing)).update();
        }
    }

    /** The first visit of the day makes it. If two copies of the site try together, both use the one that was saved. */
    private byte[] secret(LocalDate day) {
        byte[] secret = new byte[32];
        random.nextBytes(secret);
        database.sql("insert into visit_secret (day, secret) values (?, ?) on conflict (day) do nothing").params(day, secret).update();
        return database.sql("select secret from visit_secret where day = ?").param(day).query(byte[].class).single();
    }

    private static byte[] code(Visit visit, byte[] secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal((visit.address() + "\n" + visit.browser()).getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int one(boolean happened) {
        return happened ? 1 : 0;
    }

    /** After this nobody, not even me, can say if a visitor of yesterday is the same as one of today. */
    @Scheduled(fixedDelay = 10, timeUnit = TimeUnit.MINUTES)
    @Transactional
    public void forgetTheDaysBefore() {
        forgetTheDaysBefore(Instant.now());
    }

    @Transactional
    public void forgetTheDaysBefore(Instant now) {
        database.sql("delete from visitor_today where day < ?").param(day(now)).update();
        database.sql("delete from visit_secret where day < ?").param(day(now)).update();
    }

    @Transactional(readOnly = true)
    public VisitReport report(Instant now) {
        List<VisitReport.Day> days = database.sql("select * from visit_day order by day")
                .query((row, number) -> new VisitReport.Day(row.getObject("day", LocalDate.class),
                        new VisitReport.Numbers(row.getInt("visitors"), row.getInt("pages"), row.getInt("ads_opened"), row.getInt("apply_clicks"),
                                row.getInt("apply_visitors"), row.getInt("searches"), row.getInt("searches_without_jobs"))))
                .list();
        List<VisitReport.Origin> origins = database.sql("select day, kind, name, visitors from visit_origin")
                .query((row, number) -> new VisitReport.Origin(row.getObject("day", LocalDate.class),
                        VisitReport.Kind.valueOf(row.getString("kind")), row.getString("name"), row.getInt("visitors")))
                .list();
        List<VisitReport.FilterDay> filters = database.sql("select day, kind, value, chosen, without_jobs from visit_filter")
                .query((row, number) -> new VisitReport.FilterDay(row.getObject("day", LocalDate.class),
                        new Search.Filter(row.getString("kind"), row.getString("value")), row.getInt("chosen"), row.getInt("without_jobs")))
                .list();
        // The day of the last visit moves only a day after the one before (Account), so these are the ones that came back on another day
        VisitReport.Accounts accounts = database.sql("select count(*) as all_of_them, count(*) filter (where last_seen_at > created_at) as back from account")
                .query((row, number) -> new VisitReport.Accounts(row.getLong("all_of_them"), row.getLong("back"))).single();
        return VisitReport.of(day(now), days, origins, filters, accounts);
    }

    private LocalDate day(Instant now) {
        return LocalDate.ofInstant(now, zone);
    }
}
