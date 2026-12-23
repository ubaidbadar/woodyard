package app.woodyard.util

private fun Char.isUrdu() = this in '\u0600'..'\u06FF' || this in '\u0750'..'\u077F' || this in '\uFB50'..'\uFDFF' || this in '\uFE70'..'\uFEFF'

/** True when [text] has any Urdu letter in it. */
fun hasUrdu(text: String) = text.any { it.isUrdu() }
