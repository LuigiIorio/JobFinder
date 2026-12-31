package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CorrectionsTest {

    private static final JobText TEXT = new JobText("Backend Developer", "Poland", "We build payments.");

    /** Real reasons of 29 December 2026: remote in one country does not mean that one must already be there. */
    @ParameterizedTest
    @ValueSource(strings = {
            "The remote work is limited to people located in Spain, and the ad offers no relocation help.",
            "The role is remote but based in Poland, and the salary range applies to residents of the specified country only.",
            "The job is done from the Warsaw office or remotely only within Poland, and the ad offers no relocation help."})
    void remoteInOneCountryDoesNotMeanAlreadyLivingThere(String reason) {
        Facts corrected = Corrections.correct(residence(true, Origin.Source.INFERRED, reason), TEXT);

        assertThat(corrected.residenceRequired()).isNull();
        assertThat(corrected.origins()).containsOnlyKeys(Fact.PLACE);
        assertThat(corrected.countries()).containsExactly("PL");
    }

    @Test
    void whatTheAdSaysStays() {
        for (Facts facts : List.of(
                residence(true, Origin.Source.STATED, "Remote: you must already live in Poland"),
                residence(false, Origin.Source.INFERRED, "The job is remote-first and open to all of Europe."))) {
            assertThat(Corrections.correct(facts, TEXT)).isSameAs(facts);
        }
    }

    /** Perk, Mistral and Pinterest, 30 December 2026: help for who moves, but perhaps not for this job. */
    @ParameterizedTest
    @ValueSource(strings = {
            "For certain roles, we can help with relocation from anywhere in the world",
            "Benefits vary by country and may include healthcare coverage, parental leave, retirement plans, relocation support",
            "This position may be eligible for relocation assistance."})
    void helpThatPerhapsIsNotForThisJobIsNotOpenToRelocation(String sentence) {
        JobText text = new JobText("Backend Developer", "Poland", "We build payments.\n" + sentence);

        assertThat(Corrections.correct(residence(false, Origin.Source.STATED, sentence), text).residenceRequired()).isNull();
        assertThat(Corrections.correct(residence(false, Origin.Source.INFERRED, "The ad lists relocation support."), text).residenceRequired()).isNull();
    }

    /** 29 December 2026: 5 ads of 100. That a job is open in a few countries does not say that one can move there. */
    @ParameterizedTest
    @ValueSource(strings = {
            "We build payments.",
            "Please note that we are unable to sponsor visas.",
            "We don't offer relocation support.",
            "Visa sponsorship is not available for this role",
            "Work from anywhere in Europe for up to 30 days a year"})
    void aFewCountriesAreNotOpenToRelocation(String description) {
        Facts facts = openToRelocation(Origin.Source.INFERRED, "The job can be done from two countries.", "PL", "DE");

        Facts corrected = Corrections.correct(facts, new JobText("Backend Developer", "Remote", description));

        assertThat(corrected.residenceRequired()).isNull();
        assertThat(corrected.origins()).containsOnlyKeys(Fact.PLACE);
        assertThat(corrected.countries()).containsExactly("PL", "DE");
    }

    /** Tigera, Tripledot, voize and Xebia, 30 December 2026: the "not" and the "may be" are about something else, or the job is anywhere in the EU. */
    @ParameterizedTest
    @ValueSource(strings = {
            "If you're not in the [Vancouver] area today, we'll cover reasonable relocation expenses",
            "Reasonable relocation support is available and remote work may be considered",
            "Work when and from where you work best, anywhere in the EU/EEA",
            "Work from the European Union region and a work permit are required"})
    void aRealOfferStays(String sentence) {
        JobText text = new JobText("Backend Developer", "Remote", "We build payments.\n" + sentence);
        Facts guessed = openToRelocation(Origin.Source.INFERRED, "The job can be done from two countries.", "PL", "DE");
        Facts stated = openToRelocation(Origin.Source.STATED, sentence, "PL");

        assertThat(Corrections.correct(guessed, text)).isSameAs(guessed);
        assertThat(Corrections.correct(stated, text)).isSameAs(stated);
    }

    @Test
    void whoReallyWelcomesWhoMovesStaysOpenToRelocation() {
        JobText help = new JobText("Backend Developer", "Remote", "We build payments.\nVisa sponsorship and relocation support for who joins us");
        JobText bothSentences = new JobText("Backend Developer", "Remote", "Benefits may include relocation support.\nWe help you to relocate to Warsaw.");
        Facts guessed = openToRelocation(Origin.Source.INFERRED, "The job can be done from two countries.", "PL", "DE");
        Facts anywhere = openToRelocation(Origin.Source.INFERRED, "The job can be done from anywhere in Europe.", "PL", "EU");
        Facts stated = openToRelocation(Origin.Source.STATED, "We offer visa sponsorship", "PL", "DE");

        assertThat(Corrections.correct(guessed, help)).isSameAs(guessed);
        assertThat(Corrections.correct(guessed, bothSentences)).isSameAs(guessed);
        assertThat(Corrections.correct(anywhere, TEXT)).isSameAs(anywhere);
        assertThat(Corrections.correct(stated, TEXT)).isSameAs(stated);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Full business-level fluency in Norwegian and/or English | English         | English,Norwegian
            Fluent in German or English                             | German          | German,English
            B2+ Ukrainian/Russian, and good English                 | English,Russian | English,Russian,Ukrainian
            """)
    void theOtherLanguageOfAChoiceIsAdded(String sentence, String required, String expected) {
        assertThat(Corrections.correct(languages(sentence, Origin.Source.STATED, required), TEXT).requiredLanguages())
                .containsExactly(expected.split(","));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Full fluency in Norwegian and/or English               | STATED   | Norwegian,English
            Fluent in English and German                           | STATED   | English
            Fluent English; Dutch or French                        | STATED   | English
            Fluent English, Dutch or French                        | STATED   | English
            English (German or English is a plus)                  | STATED   | English
            German or English skills are von Vorteil               | STATED   | English
            Dutch/English speaking environment                     | STATED   | English
            We work in German/English teams, fluent English needed | STATED   | English
            Bilingual French/English                               | STATED   | English
            The ad is in English and names German or English teams | INFERRED | English
            """)
    void whenInDoubtTheLanguagesStay(String sentence, Origin.Source source, String required) {
        Facts facts = languages(sentence, source, required);

        assertThat(Corrections.correct(facts, TEXT)).isSameAs(facts);
    }

    private static final String IN_FRENCH = "Nous cherchons une personne pour notre équipe. Vous travaillez avec les équipes métier et vous êtes dans une équipe de dix personnes. ";
    private static final String IN_GERMAN = "Wir suchen eine Person für das Team. Du arbeitest mit der IT und dem Vertrieb, und du bist für die Plattform verantwortlich. ";
    private static final String IN_SPANISH = "Buscamos una persona para nuestro equipo. Trabajarás con los equipos de negocio y las herramientas del cliente, para que todo funcione. ";
    private static final String IN_ENGLISH = "We are looking for a person for our team. You work with the business and you are the owner of the platform. ";

    /** 30 December 2026: 8 ads of 2,459, and 1 of 20 on Teamtailor and Personio. Who writes so takes the language of the ad for granted. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            FRENCH  | Anglais courant obligatoire (écrit et oral)      | French
            FRENCH  | Leader français du conseil. Anglais courant      | French
            GERMAN  | Sehr gute Englischkenntnisse in Wort und Schrift | German
            SPANISH | Inglés: nivel B2 funcional en reuniones          | Spanish
            """)
    void theLanguageOfTheAdIsNeededToo(String language, String sentence, String expected) {
        JobText text = new JobText("Backend Developer", "Remote", inLanguage(language) + "\n" + sentence);
        Facts facts = languages(sentence, Origin.Source.STATED, "English");

        Facts corrected = Corrections.correct(facts, text);

        assertThat(corrected.requiredLanguages()).containsExactly(expected, "English");
        assertThat(corrected.origins().get(Fact.LANGUAGES))
                .isEqualTo(new Origin(Origin.Source.INFERRED, "The ad asks for English and is written in " + expected + "."));
        assertThat(Corrections.correct(corrected, text)).isSameAs(corrected);
    }

    /** Neura Robotics, InnoGames and Decathlon: the ad speaks of its own language, or of the one of the company, or is also in English. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            GERMAN  | Sehr gute Englischkenntnisse, Deutsch ist ein Plus | English
            GERMAN  | Englisch fließend, Deutschkenntnisse von Vorteil   | English
            GERMAN  | Unsere Unternehmenssprache ist Englisch            | English
            FRENCH  | Anglais courant, le français est un atout          | English
            SPANISH | Inglés C1, español no necesario                    | English
            BOTH    | Fluent English                                     | English
            ENGLISH | Fluent in Dutch                                    | Dutch
            FRENCH  | Néerlandais courant                                | Dutch
            FRENCH  | Anglais courant, la langue française est un plus   | English
            FRENCH  | L'anglais est notre langue de travail              | English
            SPANISH | El idioma de trabajo es el inglés                  | English
            """)
    void theLanguageOfTheAdIsNotAddedWhenInDoubt(String language, String sentence, String required) {
        Facts facts = languages(sentence, Origin.Source.STATED, required);

        assertThat(Corrections.correct(facts, new JobText("Backend Developer", "Remote", inLanguage(language) + "\n" + sentence))).isSameAs(facts);
    }

    /** They share small words with French and Spanish: "du" and "et" are Danish too, "que" and "para" Portuguese. */
    @ParameterizedTest
    @ValueSource(strings = {
            "Vi søger en udvikler til et team i København. Du skal udvikle et system, som du får ansvar for, og du taler flydende engelsk.",
            "Vi ser etter en utvikler til et team i Oslo. Du skal utvikle et system som du får ansvar for, og du snakker flytende engelsk.",
            "Vi söker en utvecklare till ett team i Stockholm. Du ska utveckla ett system som du får ansvar för, och du talar flytande engelska.",
            "Cerchiamo una persona per il nostro team, che lavora con una piattaforma per i pagamenti. Inglese fluente, per parlare con i clienti.",
            "Procuramos uma pessoa para a equipa, que trabalha com uma plataforma para pagamentos. Inglês fluente, para falar com os clientes.",
            "Busquem una persona per al nostre equip, que treballa amb una plataforma per als pagaments. Anglès fluid, per parlar amb els clients.",
            "Wij zoeken een ontwikkelaar voor ons team. Je werkt met een platform voor betalingen en je spreekt vloeiend Engels."})
    void anAdInAnotherLanguageStays(String description) {
        Facts facts = languages("English", Origin.Source.STATED, "English");

        assertThat(Corrections.correct(facts, new JobText("Backend Developer", "Remote", description))).isSameAs(facts);
    }

    /** "Tu" is Spanish and Italian too. */
    @Test
    void aShortAdInFrenchIsNotSpanish() {
        JobText text = new JobText("Développeur", "Remote", "Tu développes des API, tu testes ton code, tu aimes la qualité. À l'aise en anglais.");

        assertThat(Corrections.correct(languages("anglais", Origin.Source.STATED, "English"), text).requiredLanguages()).doesNotContain("Spanish");
    }

    /** Then nobody asked for English, and "The ad asks for English" would be false. */
    @Test
    void theLanguageOfTheAdIsNotAddedIfEnglishIsOnlyEstimated() {
        Facts facts = languages("The team is international.", Origin.Source.INFERRED, "English");

        assertThat(Corrections.correct(facts, new JobText("Backend Developer", "Remote", IN_FRENCH))).isSameAs(facts);
    }

    /** Decathlon: the job in French, and some lines on the company in English. */
    @Test
    void someLinesInEnglishDoNotChangeTheLanguageOfTheAd() {
        JobText text = new JobText("Backend Developer", "Lille", IN_FRENCH.repeat(3) + "\nAnglais courant\n" + IN_ENGLISH);

        assertThat(Corrections.correct(languages("Anglais courant", Origin.Source.STATED, "English"), text).requiredLanguages())
                .containsExactly("French", "English");
    }

    private static String inLanguage(String language) {
        return switch (language) {
            case "FRENCH" -> IN_FRENCH;
            case "GERMAN" -> IN_GERMAN;
            case "SPANISH" -> IN_SPANISH;
            case "BOTH" -> IN_FRENCH + "\n" + IN_ENGLISH;
            default -> IN_ENGLISH;
        };
    }

    /** Sensor Tower, Strivacity, Xebia, SumUp and Nord Security, 30 December 2026: the company looks for both. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Mid/Senior Backend Engineer - Ruby       | MID    | SENIOR
            [Medior/Senior] Software engineer (Java) | MID    | SENIOR
            Middle/ Senior Angular Developer         | MID    | SENIOR
            (Senior/Mid) Software Engineer, Golang   | SENIOR | MID
            Software Engineer, Mid- Senior, Python   | SENIOR | MID
            DevOps Engineer, Junior - Mid            | JUNIOR | MID
            """)
    void bothLevelsOfTheTitleCount(String title, Seniority level, Seniority other) {
        Facts corrected = Corrections.correct(level(level, null), title(title));

        assertThat(corrected.seniority()).isEqualTo(level);
        assertThat(corrected.otherSeniority()).isEqualTo(other);
        assertThat(Corrections.correct(corrected, title(title))).isSameAs(corrected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Senior Software Engineer-International Mid-Market | SENIOR
            Senior/Mid-Market Software Engineer               | SENIOR
            Software Engineer, Senior - Mid Market            | SENIOR
            Senior/Staff Software Engineer                    | SENIOR
            (Senior) Backend Engineer                         | MID
            Mid/Senior Backend Engineer                       | JUNIOR
            Mid/Senior Backend Engineer                       |
            """)
    void otherwiseTheLevelStays(String title, Seniority level) {
        Facts facts = level(level, null);

        assertThat(Corrections.correct(facts, title(title))).isSameAs(facts);
    }

    private static JobText title(String title) {
        return new JobText(title, "Poland", "We build payments.");
    }

    private static Facts level(Seniority level, Seniority other) {
        return new Facts(true, List.of("PL"), List.of(), null, level, List.of(), null, null, null, List.of(), Map.of()).withDoubts(other, Map.of());
    }

    private static Facts residence(boolean value, Origin.Source source, String evidence) {
        return new Facts(true, List.of("PL"), List.of(), null, null, List.of(), value, null, null, List.of(),
                Map.of(Fact.RESIDENCE, new Origin(source, evidence), Fact.PLACE, new Origin(Origin.Source.STATED, "Poland")));
    }

    private static Facts openToRelocation(Origin.Source source, String evidence, String... countries) {
        return new Facts(true, List.of(countries), List.of(), null, null, List.of(), false, null, null, List.of(),
                Map.of(Fact.RESIDENCE, new Origin(source, evidence), Fact.PLACE, new Origin(Origin.Source.STATED, "Remote")));
    }

    private static Facts languages(String evidence, Origin.Source source, String required) {
        return new Facts(true, List.of("PL"), List.of(), null, null, Arrays.asList(required.split(",")), null, null, null, List.of(),
                Map.of(Fact.LANGUAGES, new Origin(source, evidence)));
    }
}
