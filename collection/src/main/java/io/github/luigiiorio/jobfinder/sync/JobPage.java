package io.github.luigiiorio.jobfinder.sync;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.springframework.web.util.HtmlUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The page of one job. Many sites describe the job there also for programs, all in the same way: https://schema.org/JobPosting.
 * It is made for Google, so it is the whole ad and not a summary.
 */
final class JobPage {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    /** Only these exact words: "Hybrid Cloud" can be the name of a department. */
    private static final Pattern HYBRID = Pattern.compile("hybrid|hybride|hybridarbete|hybridi|híbrido|ibrido|hybrydow[ay]|delvis hjemmekontor", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private final Document page;
    private final JsonNode job;

    private JobPage(Document page, JsonNode job) {
        this.page = page;
        this.job = job;
    }

    /** Empty if the page does not describe a job for programs, or asks the search engines not to show it ("noindex"): so we do not either. */
    static Optional<JobPage> of(String html) {
        Document page = Jsoup.parse(html);
        if (asksNotToBeShown(page)) {
            return Optional.empty();
        }
        for (Element script : page.select("script[type=application/ld+json]")) {
            try {
                Optional<JsonNode> job = findJob(JSON.readTree(script.data()));
                if (job.isPresent()) {
                    return Optional.of(new JobPage(page, job.get()));
                }
            } catch (JacksonException e) {
                // A page can have several of them, and another one can be good
            }
        }
        return Optional.empty();
    }

    static boolean asksNotToBeShown(String html) {
        return asksNotToBeShown(Jsoup.parse(html));
    }

    private static boolean asksNotToBeShown(Document page) {
        return page.select("meta[name=robots]").stream().anyMatch(meta -> meta.attr("content").toLowerCase(Locale.ROOT).contains("noindex"));
    }

    /** It can be alone, in a list, or inside "@graph". */
    private static Optional<JsonNode> findJob(JsonNode node) {
        if (node.isArray()) {
            return node.valueStream().map(JobPage::findJob).flatMap(Optional::stream).findFirst();
        }
        if (all(node.path("@type")).stream().anyMatch(type -> type.asString("").equals("JobPosting"))) {
            return Optional.of(node);
        }
        return node.has("@graph") ? findJob(node.path("@graph")) : Optional.empty();
    }

    /** The last day to apply is over: the page is still there, but the job is not. */
    boolean isOver(Instant now) {
        Instant lastMoment = moment(text(job, "validThrough"), 1);
        return lastMoment != null && lastMoment.isBefore(now);
    }

    FetchedPosting posting(String externalId, String url) {
        List<JsonNode> addresses = all(job.path("jobLocation")).stream().flatMap(place -> all(place.path("address")).stream()).toList();
        String title = text(job, "title");
        return new FetchedPosting(
                externalId,
                title == null ? null : Parser.unescapeEntities(title, false).strip(),
                location(addresses),
                addresses.isEmpty() ? null : countryCode(addresses.getFirst()),
                fullText(),
                url,
                moment(text(job, "datePosted"), 0),
                workMode());
    }

    private boolean isRemote() {
        return all(job.path("jobLocationType")).stream().anyMatch(type -> type.asString("").equals("TELECOMMUTE"));
    }

    /** Null if the page does not say it. */
    private WorkMode workMode() {
        if (isRemote()) {
            return WorkMode.REMOTE;
        }
        return facts().values().stream().anyMatch(value -> HYBRID.matcher(value).matches()) ? WorkMode.HYBRID : null;
    }

    /** All the places: "Paris, France; Lyon, France". Null if there is none. */
    private String location(List<JsonNode> addresses) {
        Set<String> places = addresses.stream().map(JobPage::place).filter(place -> !place.isEmpty()).collect(Collectors.toCollection(LinkedHashSet::new));
        if (places.isEmpty() && isRemote()) {
            // The countries where one can live. Not used next to a place: there Teamtailor writes the country of the company
            places = all(job.path("applicantLocationRequirements")).stream().map(country -> text(country, "name")).filter(name -> name != null)
                    .map(name -> "Remote, " + countryName(name)).collect(Collectors.toCollection(LinkedHashSet::new));
            return places.isEmpty() ? "Remote" : String.join("; ", places);
        }
        return places.isEmpty() ? null : String.join("; ", places);
    }

    private static String place(JsonNode address) {
        if (address.isString()) {
            return address.asString().strip();
        }
        String city = text(address, "addressLocality");
        String country = country(address);
        return Stream.of(city == null ? text(address, "addressRegion") : city, country == null ? null : countryName(country))
                .filter(part -> part != null).distinct().collect(Collectors.joining(", "));
    }

    private static String country(JsonNode address) {
        JsonNode country = address.path("addressCountry");
        return country.isObject() ? text(country, "name") : text(address, "addressCountry");
    }

    private static String countryCode(JsonNode address) {
        String country = address.isObject() ? country(address) : null;
        return country != null && country.matches("[A-Za-z]{2}") ? country.toUpperCase(Locale.ROOT) : null;
    }

    /** "DE" -> "Germany". What is not a code stays as it is. */
    private static String countryName(String country) {
        return country.matches("[A-Za-z]{2}") ? Locale.of("", country).getDisplayCountry(Locale.ENGLISH) : country;
    }

    /**
     * The text, and then the short facts that the page shows next to it ("Remote status: Hybrid", "Salary: 50,000 €").
     * Not "employmentType" of the description for programs: where the page says "CDI", a permanent job, it said "contractor"
     * (Teamtailor, 29 December 2026). Only what a person can read on the page is right for sure.
     */
    private String fullText() {
        String description = text(job, "description");
        if (description == null) {
            return null;
        }
        StringBuilder html = new StringBuilder(description);
        facts().forEach((label, value) -> html.append("\n<p>").append(HtmlUtils.htmlEscape(label, "UTF-8")).append(": ")
                .append(HtmlUtils.htmlEscape(value, "UTF-8")).append("</p>"));
        return html.toString();
    }

    private Map<String, String> facts() {
        Map<String, String> facts = new LinkedHashMap<>();
        for (Element label : page.select("dl > dt")) {
            Element value = label.nextElementSibling();
            // "LinkedIn Company Name" is a field for another site, and it says nothing about the job
            boolean aboutTheJob = !label.text().toLowerCase(Locale.ROOT).contains("linkedin");
            if (aboutTheJob && value != null && value.nameIs("dd") && !label.text().isBlank() && !value.text().isBlank()) {
                facts.putIfAbsent(label.text(), value.text());
            }
        }
        return facts;
    }

    /** @param laterDays for a day without the time: 0 is its start, 1 its end. Null if it is not a date */
    private static Instant moment(String date, int laterDays) {
        if (date == null) {
            return null;
        }
        try {
            return date.length() <= 10 ? LocalDate.parse(date).plusDays(laterDays).atStartOfDay(ZoneOffset.UTC).toInstant()
                    : OffsetDateTime.parse(date).toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** One value, or a list of them: both are allowed everywhere. */
    private static List<JsonNode> all(JsonNode node) {
        List<JsonNode> all = new ArrayList<>();
        if (node.isArray()) {
            node.forEach(all::add);
        } else if (!node.isMissingNode() && !node.isNull()) {
            all.add(node);
        }
        return all;
    }

    private static String text(JsonNode node, String field) {
        String text = node.path(field).asString("");
        return text.isBlank() ? null : text.strip();
    }
}
