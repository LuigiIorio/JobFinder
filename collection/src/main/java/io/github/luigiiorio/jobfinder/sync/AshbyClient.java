package io.github.luigiiorio.jobfinder.sync;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.company.AtsType;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

/** https://developers.ashbyhq.com/docs/public-job-posting-api */
@Component
public class AshbyClient implements JobBoard {

    private final RestClient restClient;

    public AshbyClient() {
        this(JobBoardHttp.clientBuilder());
    }

    AshbyClient(RestClient.Builder builder) {
        this.restClient = builder.baseUrl("https://api.ashbyhq.com/posting-api/job-board").build();
    }

    @Override
    public AtsType type() {
        return AtsType.ASHBY;
    }

    @Override
    public List<FetchedPosting> fetchPostings(String board) {
        Response response = restClient.get()
                .uri("/{board}?includeCompensation=true", board)
                .retrieve()
                .body(Response.class);

        if (response == null || response.jobs() == null) {
            throw new IllegalStateException("Ashby returned no job list for board " + board);
        }
        return response.jobs().stream()
                // The company does not show these on its page: only who has the link can open them
                .filter(job -> !Boolean.FALSE.equals(job.isListed()))
                .map(AshbyClient::toFetchedPosting).toList();
    }

    private static FetchedPosting toFetchedPosting(AshbyJob job) {
        return new FetchedPosting(
                job.id(),
                job.title(),
                location(job),
                null, // the country is already in the text of the location, when it is needed
                fullText(job),
                job.jobUrl(),
                job.publishedAt() == null ? null : job.publishedAt().toInstant(),
                workMode(job.workplaceType()));
    }

    /** Null if the company did not choose it, or for a value never seen before. */
    private static WorkMode workMode(String workplaceType) {
        return switch (workplaceType) {
            case "Remote" -> WorkMode.REMOTE;
            case "Hybrid" -> WorkMode.HYBRID;
            case "OnSite" -> WorkMode.ONSITE;
            case null, default -> null;
        };
    }

    /** All the places of the posting, not only the main one: "Paris; Lyon". Null if there is none. */
    private static String location(AshbyJob job) {
        List<Place> places = new ArrayList<>();
        places.add(new Place(job.location(), job.address()));
        if (job.secondaryLocations() != null) {
            places.addAll(job.secondaryLocations());
        }
        String all = places.stream().map(AshbyClient::nameOf).filter(Objects::nonNull).distinct().collect(Collectors.joining("; "));
        return all.isEmpty() ? null : all;
    }

    /**
     * The name is the one on the page of the job. Companies choose it freely ("Headquarter", "Remote", a small town), and the
     * address says where it is: "Headquarter (Eindhoven, Netherlands)". It is added only when the name does not tell.
     */
    private static String nameOf(Place place) {
        String name = trimmed(place.location());
        PostalAddress address = place.address() == null ? null : place.address().postalAddress();
        if (name == null || address == null || LocationFilter.saysWhere(name)) {
            return name;
        }
        // For a remote job the city is only the office of the company
        String city = isRemote(name) ? null : trimmed(address.addressLocality());
        String where = Stream.of(city, trimmed(address.addressCountry()))
                .filter(part -> part != null && !name.toLowerCase(Locale.ROOT).contains(part.toLowerCase(Locale.ROOT)))
                .distinct().collect(Collectors.joining(", "));
        return where.isEmpty() ? name : name + " (" + where + ")";
    }

    private static boolean isRemote(String name) {
        return name.toLowerCase(Locale.ROOT).contains("remote");
    }

    /** The page of the job also shows the kind of employment and the pay, next to the text: here they are at the end of it. */
    private static String fullText(AshbyJob job) {
        String description = trimmed(job.descriptionHtml());
        if (description == null) {
            return null;
        }
        StringBuilder html = new StringBuilder(description);
        appendLine(html, "Employment type", employmentType(job.employmentType()));
        // Some companies fill in the pay without showing it: then it is not ours to show
        if (Boolean.TRUE.equals(job.shouldDisplayCompensationOnJobPostings()) && job.compensation() != null) {
            appendLine(html, "Compensation", trimmed(job.compensation().compensationTierSummary()));
        }
        return html.toString();
    }

    private static void appendLine(StringBuilder html, String label, String value) {
        if (value != null) {
            html.append("\n<p>").append(label).append(": ").append(HtmlUtils.htmlEscape(value, "UTF-8")).append("</p>");
        }
    }

    /** In the words of the page. */
    private static String employmentType(String employmentType) {
        return switch (employmentType) {
            case "FullTime" -> "Full time";
            case "PartTime" -> "Part time";
            case "Intern" -> "Internship";
            case null -> null;
            default -> trimmed(employmentType); // Contract, Temporary
        };
    }

    private static String trimmed(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    // Shape of the Ashby JSON: only the fields we need
    record Response(List<AshbyJob> jobs) {
    }

    record AshbyJob(String id, String title, String location, Address address, List<Place> secondaryLocations, String descriptionHtml,
                    String jobUrl, OffsetDateTime publishedAt, Boolean isListed, String workplaceType, String employmentType,
                    Boolean shouldDisplayCompensationOnJobPostings, Compensation compensation) {
    }

    record Place(String location, Address address) {
    }

    record Address(PostalAddress postalAddress) {
    }

    record PostalAddress(String addressLocality, String addressCountry) {
    }

    record Compensation(String compensationTierSummary) {
    }
}
