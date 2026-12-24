package app.wird.shared.quran

/**
 * Parses Quran.com's `text_uthmani_tajweed` markup (`<tajweed class=foo>…</tajweed>`)
 * into a flat list of styled [TajweedSpan]s for native rendering.
 */
object TajweedParser {

    private const val OPEN_PREFIX = "<tajweed class="
    private const val CLOSE_TAG = "</tajweed>"

    /** Authentic Tajweed markup for Bismillah (Al-Fatihah 1:1 from `quran.db`). */
    const val BISMILLAH_TAJWEED_MARKUP =
        "بِسْمِ <tajweed class=ham_wasl>ٱ</tajweed>للَّهِ <tajweed class=ham_wasl>ٱ</tajweed><tajweed class=laam_shamsiyah>ل</tajweed>رَّحْمَ<tajweed class=madda_normal>ـٰ</tajweed>نِ <tajweed class=ham_wasl>ٱ</tajweed><tajweed class=laam_shamsiyah>ل</tajweed>رَّح<tajweed class=madda_permissible>ِي</tajweed>مِ"

    val bismillahSpans: List<TajweedSpan> by lazy { parse(BISMILLAH_TAJWEED_MARKUP) }

    fun ruleForClass(cssClass: String): TajweedRule = when (cssClass.trim().trim('"', '\'')) {
        "ham_wasl", "slnt", "laam_shamsiyah" -> TajweedRule.SILENT
        "ghunnah", "idgham_ghunnah", "idgham_shafawi", "ikhafa", "ikhafa_shafawi" -> TajweedRule.GHUNNAH
        "idgham_wo_ghunnah", "idgham_mutajanisayn", "idgham_mutaqaribayn" -> TajweedRule.IDGHAM_NO_GHUNNAH
        "iqlab" -> TajweedRule.IQLAB
        "qalaqah" -> TajweedRule.QALQALAH
        "madda_normal", "madda_permissible" -> TajweedRule.MADDAH_NORMAL
        "madda_obligatory", "madda_necessary" -> TajweedRule.MADDAH_STRONG
        else -> TajweedRule.NONE
    }

    fun parse(markup: String): List<TajweedSpan> {
        if (markup.isEmpty()) return emptyList()
        if (!markup.contains('<')) return listOf(TajweedSpan(markup, TajweedRule.NONE))

        val spans = ArrayList<TajweedSpan>(16)
        var cursor = 0
        val len = markup.length

        while (cursor < len) {
            val tagStart = markup.indexOf('<', cursor)
            if (tagStart == -1) {
                appendSpan(spans, markup.substring(cursor), TajweedRule.NONE)
                break
            }
            if (tagStart > cursor) {
                appendSpan(spans, markup.substring(cursor, tagStart), TajweedRule.NONE)
            }
            if (markup.startsWith(OPEN_PREFIX, tagStart)) {
                val tagEnd = markup.indexOf('>', tagStart + OPEN_PREFIX.length)
                if (tagEnd == -1) {
                    appendSpan(spans, markup.substring(tagStart), TajweedRule.NONE)
                    break
                }
                val cssClass = markup.substring(tagStart + OPEN_PREFIX.length, tagEnd)
                val closeStart = markup.indexOf(CLOSE_TAG, tagEnd + 1)
                if (closeStart == -1) {
                    appendSpan(spans, markup.substring(tagEnd + 1), ruleForClass(cssClass))
                    break
                }
                val content = markup.substring(tagEnd + 1, closeStart)
                appendSpan(spans, content, ruleForClass(cssClass))
                cursor = closeStart + CLOSE_TAG.length
            } else if (markup.startsWith("<span", tagStart)) {
                // Skip full <span ...>...</span> markers (such as ayah end digits) if ever present.
                val spanClose = markup.indexOf("</span>", tagStart + 5)
                cursor = if (spanClose == -1) {
                    val tagEnd = markup.indexOf('>', tagStart + 1)
                    if (tagEnd == -1) len else tagEnd + 1
                } else {
                    spanClose + "</span>".length
                }
            } else {
                // Skip any other unrecognized HTML tag.
                val tagEnd = markup.indexOf('>', tagStart + 1)
                cursor = if (tagEnd == -1) len else tagEnd + 1
            }
        }

        return spans
    }

    private fun appendSpan(out: MutableList<TajweedSpan>, text: String, rule: TajweedRule) {
        if (text.isEmpty()) return
        val prev = out.lastOrNull()
        if (prev != null && prev.rule == rule) {
            out[out.lastIndex] = prev.copy(text = prev.text + text)
        } else {
            out.add(TajweedSpan(text, rule))
        }
    }
}
