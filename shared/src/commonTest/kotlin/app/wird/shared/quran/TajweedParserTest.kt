package app.wird.shared.quran

import kotlin.test.Test
import kotlin.test.assertEquals

class TajweedParserTest {

    @Test
    fun plainTextReturnsSingleNoneSpan() {
        val text = "بِسْمِ ٱللَّهِ"
        val spans = TajweedParser.parse(text)
        assertEquals(listOf(TajweedSpan(text, TajweedRule.NONE)), spans)
    }

    @Test
    fun parsesBismillahTajweedMarkupAndReconstructsExactText() {
        val markup =
            "بِسْمِ <tajweed class=ham_wasl>ٱ</tajweed>للَّهِ " +
                "<tajweed class=ham_wasl>ٱ</tajweed><tajweed class=laam_shamsiyah>ل</tajweed>رَّحْمَ" +
                "<tajweed class=madda_normal>ـٰ</tajweed>نِ " +
                "<tajweed class=ham_wasl>ٱ</tajweed><tajweed class=laam_shamsiyah>ل</tajweed>رَّح" +
                "<tajweed class=madda_permissible>ِي</tajweed>مِ <span class=end>١</span>"

        val spans = TajweedParser.parse(markup)
        // Adjacent ham_wasl + laam_shamsiyah both map to SILENT and coalesce cleanly.
        assertEquals(
            "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ ",
            spans.joinToString(separator = "") { it.text },
        )
        assertEquals(TajweedRule.SILENT, spans[1].rule)
        assertEquals("ٱ", spans[1].text)
        assertEquals("ٱل", spans[3].text)
        assertEquals(TajweedRule.SILENT, spans[3].rule)
        assertEquals(TajweedRule.MADDAH_NORMAL, spans[5].rule)
        assertEquals(TajweedRule.MADDAH_NORMAL, spans[9].rule)
    }

    @Test
    fun mapsAllKnownClasses() {
        assertEquals(TajweedRule.SILENT, TajweedParser.ruleForClass("ham_wasl"))
        assertEquals(TajweedRule.SILENT, TajweedParser.ruleForClass("slnt"))
        assertEquals(TajweedRule.SILENT, TajweedParser.ruleForClass("laam_shamsiyah"))
        assertEquals(TajweedRule.GHUNNAH, TajweedParser.ruleForClass("ghunnah"))
        assertEquals(TajweedRule.GHUNNAH, TajweedParser.ruleForClass("idgham_ghunnah"))
        assertEquals(TajweedRule.GHUNNAH, TajweedParser.ruleForClass("idgham_shafawi"))
        assertEquals(TajweedRule.GHUNNAH, TajweedParser.ruleForClass("ikhafa"))
        assertEquals(TajweedRule.GHUNNAH, TajweedParser.ruleForClass("ikhafa_shafawi"))
        assertEquals(TajweedRule.IDGHAM_NO_GHUNNAH, TajweedParser.ruleForClass("idgham_wo_ghunnah"))
        assertEquals(TajweedRule.IDGHAM_NO_GHUNNAH, TajweedParser.ruleForClass("idgham_mutajanisayn"))
        assertEquals(TajweedRule.IDGHAM_NO_GHUNNAH, TajweedParser.ruleForClass("idgham_mutaqaribayn"))
        assertEquals(TajweedRule.IQLAB, TajweedParser.ruleForClass("iqlab"))
        assertEquals(TajweedRule.QALQALAH, TajweedParser.ruleForClass("qalaqah"))
        assertEquals(TajweedRule.MADDAH_NORMAL, TajweedParser.ruleForClass("madda_normal"))
        assertEquals(TajweedRule.MADDAH_NORMAL, TajweedParser.ruleForClass("madda_permissible"))
        assertEquals(TajweedRule.MADDAH_STRONG, TajweedParser.ruleForClass("madda_obligatory"))
        assertEquals(TajweedRule.MADDAH_STRONG, TajweedParser.ruleForClass("madda_necessary"))
        assertEquals(TajweedRule.NONE, TajweedParser.ruleForClass("unknown"))
    }
}
