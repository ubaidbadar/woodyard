package app.woodyard.data

import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType

/** A city summary uses the displayed, city-authorized workshops, not global business totals. */
data class WorkshopCitySummary(
    val id: String,
    val name: String,
    val count: Int,
    val advanceLeft: Long,
    val owed: Long,
)

fun workshopCitySummaries(workshops: List<Person>): List<WorkshopCitySummary> =
    workshops.filter { it.type == PersonType.Workshop }
        .groupBy { it.cityId }
        .values.map { people ->
            WorkshopCitySummary(
                people.first().cityId,
                people.first().city,
                people.size,
                people.sumOf { it.balance.coerceAtLeast(0L) },
                people.sumOf { (-it.balance).coerceAtLeast(0L) },
            )
        }.sortedWith(compareByDescending<WorkshopCitySummary> { it.count }.thenBy { it.name.lowercase() })
