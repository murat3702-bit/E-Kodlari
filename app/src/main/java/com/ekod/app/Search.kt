package com.ekod.app

/* "kanser... değil / yok / bulunmuyor" kalıpları; aynı cümlecik içinde aranır. */
private val NO_CANCER = Regex("kanser[^.;]*?\\b(degil\\w*|yok\\w*|bulunmu\\w*|bulunma\\w*|one cikmaz)")
private val CODE_QUERY = Regex("e?\\d{3,4}[a-z]{0,4}|e\\d{1,4}")

fun searchCodes(query: String, codes: List<ECodeEntity>, blocks: List<BlockEntity>): List<ECodeEntity> {
    val folded = fold(query).trim()
    if (folded.filter { it.isLetterOrDigit() }.matches(CODE_QUERY)) {
        val n = codeNorm(query)
        return codes.filter { c -> c.aliases().any { it.startsWith(n) } }
            .sortedByDescending { n in it.aliases() }
    }
    val cancer = "kanser" in folded
    val words = folded.split(Regex("\\s+")).filter { it.isNotEmpty() }
        .map { if (it.startsWith("kanser")) "kanser" else it }
    val notes = blocks.associate { it.id to fold(it.note) }
    return codes.mapNotNull { c ->
        val risk = listOf(c.kisaVade, c.uzunVade, c.alerji, c.mevzuat).map(::fold)
        val note = notes[c.blockId].orEmpty()
        if (cancer && (risk + note).any { NO_CANCER.containsMatchIn(it) }) return@mapNotNull null
        // Öncelik: kod > ad > risk > not > kaynak
        val fields = listOf(
            5 to "${fold(c.kod)} ${c.codeNorm}", 4 to fold(c.ad), 3 to risk.joinToString(" "),
            2 to note, 1 to fold("${c.kaynak} ${c.islev}"))
        val scores = words.map { w -> fields.firstOrNull { w in it.second }?.first ?: 0 }
        if (scores.any { it == 0 }) null else c to scores.sum()
    }.sortedByDescending { it.second }.map { it.first }
}
