package io.github.luigiiorio.jobfinder.analysis;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.city.CityFinder;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import io.github.luigiiorio.jobfinder.sync.LocationFilter;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
import jakarta.persistence.OneToOne;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** The facts Claude found in a posting. Null or an empty list means UNKNOWN: the posting does not say it. */
@Entity
public class Analysis {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_posting_id")
    private JobPosting jobPosting;

    private String analyzedContentHash;
    private Instant analyzedAt;
    private String model;
    private String instructionsHash;

    private Boolean isSoftwareDeveloper;
    private List<String> countries;
    private List<String> cities;
    private Integer minYears;
    @Enumerated(EnumType.STRING)
    private Seniority seniority;
    @Enumerated(EnumType.STRING)
    private Seniority otherSeniority;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<Fact, List<Side>> unclear = Map.of();
    private List<String> requiredLanguages;
    private List<String> alternativeLanguages;
    private Boolean residenceRequired;
    @Enumerated(EnumType.STRING)
    private WorkMode workMode;
    @Enumerated(EnumType.STRING)
    private ContractType contractType;
    private List<String> techStack;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<ProgrammingLanguage> programmingLanguages = List.of();

    @ElementCollection
    @CollectionTable(name = "analysis_origin", joinColumns = @JoinColumn(name = "analysis_id"))
    @MapKeyColumn(name = "fact")
    @MapKeyEnumerated(EnumType.STRING)
    private Map<Fact, Origin> origins = new EnumMap<>(Fact.class);

    protected Analysis() {
        // for JPA
    }

    public Analysis(JobPosting jobPosting) {
        this.jobPosting = jobPosting;
    }

    /** Only for the tests: in the app the facts come with a message. */
    public void update(Facts facts, String model, Instant now) {
        update(facts, jobPosting.getContentHash(), model, null, now);
    }

    /** What Claude found, in place of the facts of an older text. */
    public void update(ReadingMessage reading) {
        update(reading.facts(), reading.readHash(), reading.model(), reading.instructionsHash(), reading.readAt());
    }

    private void update(Facts facts, String readHash, String model, String instructionsHash, Instant readAt) {
        analyzedContentHash = readHash;
        analyzedAt = readAt;
        this.model = model;
        this.instructionsHash = instructionsHash;
        isSoftwareDeveloper = facts.softwareDeveloper();
        countries = facts.countries();
        cities = facts.cities();
        minYears = facts.minYears();
        seniority = facts.seniority();
        otherSeniority = facts.otherSeniority();
        unclear = facts.unclear();
        requiredLanguages = facts.requiredLanguages();
        alternativeLanguages = AlternativeLanguages.of(requiredLanguages, facts.origins().get(Fact.LANGUAGES));
        residenceRequired = facts.residenceRequired();
        workMode = facts.workMode();
        contractType = facts.contractType();
        techStack = facts.techStack();
        programmingLanguages = facts.programmingLanguages();
        origins.clear();
        origins.putAll(facts.origins());
    }

    public Facts facts() {
        return new Facts(isSoftwareDeveloper, countries, cities, minYears, seniority, requiredLanguages,
                residenceRequired, workMode, contractType, techStack, programmingLanguages, Map.copyOf(origins), otherSeniority, unclear);
    }

    public JobPosting getJobPosting() {
        return jobPosting;
    }

    public String getAnalyzedContentHash() {
        return analyzedContentHash;
    }

    public Instant getAnalyzedAt() {
        return analyzedAt;
    }

    public String getModel() {
        return model;
    }

    public Boolean getSoftwareDeveloper() {
        return isSoftwareDeveloper;
    }

    public List<String> getCountries() {
        return countries;
    }

    public List<String> getCities() {
        return cities;
    }

    /**
     * Without the cities where a visa is needed, for the page and for the filters. Claude gives the cities without their country. If one of
     * the countries is not allowed, a city that we do not know could be there: it is left out, and its country is shown anyway.
     */
    public List<String> citiesWithoutVisa() {
        boolean allAllowed = countries.stream().allMatch(AllowedCountries::isAllowed);
        return cities.stream().filter(city -> !LocationFilter.namesOutsidePlace(city)
                && (allAllowed || LocationFilter.isSurelyAllowed(city) || CityFinder.find(city, countries, null).answer() == CityFinder.Answer.FOUND)).toList();
    }

    public Integer getMinYears() {
        return minYears;
    }

    /** The possible levels, the lower first: one, two next to each other when the ad leaves a real doubt, or none. */
    public List<Seniority> getLevels() {
        return Stream.of(seniority, otherSeniority).filter(Objects::nonNull).sorted().toList();
    }

    /** What the ad says on each side, if it contradicts itself about this fact. Otherwise empty. */
    public List<Side> sidesOf(Fact fact) {
        return unclear.getOrDefault(fact, List.of());
    }

    /** Every list of languages that can be the right one, each with the ones of which one is enough. Empty if the ad does not say it. */
    public List<Languages> possibleLanguages() {
        List<Side> sides = sidesOf(Fact.LANGUAGES);
        if (!sides.isEmpty()) {
            return sides.stream().map(side -> new Languages(side.says(),
                    AlternativeLanguages.of(side.says(), new Origin(Origin.Source.STATED, side.evidence())))).toList();
        }
        return requiredLanguages.isEmpty() ? List.of() : List.of(new Languages(requiredLanguages, alternativeLanguages));
    }

    /** @param choice the required ones of which one is enough. Empty: all of them are needed */
    public record Languages(List<String> required, List<String> choice) {
    }

    public List<String> getRequiredLanguages() {
        return requiredLanguages;
    }

    /** The required languages of which one is enough. Empty: all of them are needed. */
    public List<String> getAlternativeLanguages() {
        return alternativeLanguages;
    }

    public Boolean getResidenceRequired() {
        return residenceRequired;
    }

    /** Only what the text says: AnalyzedPosting also knows what the job board says. */
    public WorkMode getWorkMode() {
        return workMode;
    }

    public ContractType getContractType() {
        return contractType;
    }

    public List<String> getTechStack() {
        return techStack;
    }

    /** The ones the candidate must know. Only to show: no filter uses them. */
    public List<ProgrammingLanguage> getProgrammingLanguages() {
        return programmingLanguages;
    }
}
