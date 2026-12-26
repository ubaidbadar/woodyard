package app.woodyard.data

import app.woodyard.data.model.Entry

/** Rupees that came in with these entries. Callers leave out cancelled entries first. */
fun List<Entry>.moneyIn(): Long = sumOf { it.money.coerceAtLeast(0) }

/** Rupees that went out, as a positive number. */
fun List<Entry>.moneyOut(): Long = sumOf { (-it.money).coerceAtLeast(0) }
