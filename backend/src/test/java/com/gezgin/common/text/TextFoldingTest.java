package com.gezgin.common.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Case and accent insensitive matching including the Turkish letters (P3-02 requirement 5). */
class TextFoldingTest {

    @ParameterizedTest(name = "{0} folds to {1}")
    @CsvSource({
            "İstanbul, istanbul",
            "ISPARTA, isparta",
            "ısparta, isparta",
            "Ayasofya, ayasofya",
            "AYASOFYA, ayasofya",
            "Kız Kulesi, kiz kulesi",
            "Şanlıurfa, sanliurfa",
            "ŞANLIURFA, sanliurfa",
            "Muğla, mugla",
            "Göbekli Tepe, gobekli tepe",
            "Dolmabahçe, dolmabahce",
            "Üsküdar, uskudar",
            "ÖĞÜŞÇİ, ogusci",
            "Café Élève, cafe eleve",
            "Mevlâna, mevlana"
    })
    void foldsCaseAccentsAndTurkishLetters(String input, String expected) {
        assertThat(TextFolding.fold(input)).isEqualTo(expected);
    }

    @Test
    void turkishCapitalAndLowercaseIAreOneLetter() {
        assertThat(TextFolding.fold("İIıi")).isEqualTo("iiii");
    }

    @Test
    void trimsAndCollapsesWhitespace() {
        assertThat(TextFolding.fold("  Blue \t Mosque \n")).isEqualTo("blue mosque");
        assertThat(TextFolding.fold("   ")).isEmpty();
        assertThat(TextFolding.fold(null)).isEmpty();
    }

    @Test
    void escapesLikeWildcards() {
        assertThat(TextFolding.escapeLike("50%_off\\")).isEqualTo("50\\%\\_off\\\\");
    }
}
