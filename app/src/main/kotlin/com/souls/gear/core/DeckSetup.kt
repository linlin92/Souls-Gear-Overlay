package com.souls.gear.core

/** Boss preset name from the "Deck Setup Information" notice. */
object DeckSetup {
    /** Broad lower part of the screen holding the orange notice; tall enough for any aspect ratio. */
    val NOTICE_RECT = NRect(0.03f, 0.40f, 0.97f, 1.0f)

    private val notice = Regex("""only applied to\s+(.+?)\s+and does not affect""", RegexOption.IGNORE_CASE)

    /** Short preset name, or null when the notice isn't in [text]. Tolerates OCR line breaks. */
    fun presetName(text: String): String? {
        val flat = text.replace('’', '\'').replace(Regex("\\s+"), " ")
        val raw = notice.find(flat)?.groupValues?.get(1) ?: return null
        return shorten(raw).takeIf { it.isNotEmpty() }
    }

    fun shorten(raw: String): String {
        val n = raw.replace('’', '\'').replace(Regex("\\s+"), " ").trim(' ', '.', ',', ';', ':', '"')
        fun cap(s: String) = s.trim(' ', ',', '.').replaceFirstChar { it.uppercase() }
        val opt = RegexOption.IGNORE_CASE
        Regex("""^(?:guild\s+)?mimic\s+(.+)$""", opt).find(n)?.let { return "Mimic " + cap(it.groupValues[1]) }
        Regex("""^cave\s+of\s+(?:the\s+)?abyss\s*[,:]?\s*(.+)$""", opt).find(n)?.let { return "Cave: " + cap(it.groupValues[1]) }
        Regex("""^primal(?:\s+(?:golem|beast))?\s*[,:]?\s*(.+)$""", opt).find(n)?.let { return "Primal: " + cap(it.groupValues[1].substringBefore(',')) }
        Regex("""^ancient\s+beast'?s?\s+lair\s*[,:]?\s*(.+)$""", opt).find(n)?.let { return "AB: " + cap(it.groupValues[1].substringBefore(',')) }
        return n
    }
}
