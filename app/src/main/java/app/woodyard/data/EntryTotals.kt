package app.woodyard.data

import app.woodyard.data.model.Entry

/** Rupees that came in with these entries. Callers leave out cancelled entries first. */
fun List<Entry>.moneyIn(): Long = filter { it.amount > 0 }.sumOf { it.amount }

/** Rupees that went out, as a positive number. */
fun List<Entry>.moneyOut(): Long = filter { it.amount < 0 }.sumOf { -it.amount }
