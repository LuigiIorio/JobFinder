package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AlternativeLanguagesTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Fluency in French or Spanish Required                  | French,Spanish         | French,Spanish
            You speak fluent English or fluent German              | English,German         | English,German
            English and/or German                                  | English,German         | English,German
            Fluent in English, German or French                    | English,German,French  | English,German,French
            English is a must, and you speak French or Spanish     | English,French,Spanish | French,Spanish
            Fluent Ukrainian/Russian                               | Ukrainian,Russian      | Ukrainian,Russian
            English, and Ukrainian / Russian for the team          | English,Ukrainian,Russian | Ukrainian,Russian
            English/German/French at a good level                  | English,German,French  | English,German,French
            English, Ukrainian/Russian                             | English,Ukrainian,Russian | Ukrainian,Russian
            Languages: English, German/French                      | English,German,French  | German,French
            English or German/French                               | English,German,French  | English,German,French
            Fluent German/English, both written and spoken         | German,English         | German,English
            Bilingual French/English                               | French,English         | ''
            German/English bilingual                               | German,English         | ''
            German/English, both fluent                            | English,German         | ''
            Fluent in English and German                           | English,German         | ''
            Greek and English, at a proficient level               | Greek,English          | ''
            English is required; German or French is an advantage  | English                | ''
            English for work, or a B2 level, and German            | English,German         | ''
            """)
    void theChoiceIsReadInTheSentenceOfTheAd(String sentence, String required, String expected) {
        assertThat(AlternativeLanguages.of(List.of(required.split(",")), new Origin(Origin.Source.STATED, sentence)))
                .isEqualTo(Arrays.stream(expected.split(",")).filter(language -> !language.isEmpty()).toList());
    }
}
