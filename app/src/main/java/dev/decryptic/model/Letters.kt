package dev.decryptic.model

/** Rules for what goes into a grid cell. */
object Letters {
    /** Hebrew crosswords write every letter in its regular form, also at the end of a word. */
    private val FINAL_TO_REGULAR = mapOf('ך' to 'כ', 'ם' to 'מ', 'ן' to 'נ', 'ף' to 'פ', 'ץ' to 'צ')

    /** The letter as it is written in the grid: final Hebrew forms (ך ם ן ף ץ) become כ מ נ פ צ. */
    fun normalize(letter: String): String =
        if (letter.none { it in FINAL_TO_REGULAR }) letter else letter.map { FINAL_TO_REGULAR[it] ?: it }.joinToString("")
}
