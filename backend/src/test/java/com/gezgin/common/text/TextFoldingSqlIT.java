package com.gezgin.common.text;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.IntegrationTestBase;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * BR-19.1, BR-19.3: the SQL function {@code gezgin_fold} (V12) is the twin of {@link TextFolding#fold}; names stored in the
 * database are matched with it, the query text is folded in Java, so both must give the same answer for every input.
 */
class TextFoldingSqlIT extends IntegrationTestBase {

    private static final List<String> SAMPLES = List.of(
            "", " ", "ayse", "AYSE", "Ayşe Yılmaz", "AYŞE YILMAZ", "İstanbul", "ISTANBUL", "ıspanak", "Iğdır", "IĞDIR",
            "İĞDİR", "Şanlıurfa", "ŞANLIURFA", "Çanakkale", "Muğla", "Gümüşhane", "Ödemiş", "Üsküdar", "çğıöşü", "ÇĞIÖŞÜ",
            "İiIı", "  many   inner \t spaces  ", "tab\tseparated", "Café Müller", "Zoë", "façade", "Straße", "Ørsted",
            "Đurđevac", "Łódź", "Åre", "naïve", "São Paulo", "München", "Bavaria", "a_b", "100%", "x'y");

    @Test
    void theSqlFunctionAgreesWithTheJavaFoldingOnTurkishAndOtherLatinText() {
        for (String sample : SAMPLES) {
            String sql = jdbc.queryForObject("SELECT gezgin_fold(?)", String.class, sample);
            assertThat(sql).as("gezgin_fold(%s)", sample).isEqualTo(TextFolding.fold(sample));
        }
    }

    @Test
    void theFourTurkishFormsOfTheLetterIFoldToOne() {
        for (String form : new String[] {"i", "I", "İ", "ı"}) {
            assertThat(jdbc.queryForObject("SELECT gezgin_fold(?)", String.class, "k" + form + "z")).isEqualTo("kiz");
        }
    }
}
