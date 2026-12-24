package app.woodyard.data

/**
 * What each person searched for, newest first. Kept on this phone only, one list per login and business,
 * so two people sharing a phone never see each other's (see `PrefsRecentSearches`).
 */
interface RecentSearches {
    fun read(userId: String, businessId: String): List<String>
    fun write(userId: String, businessId: String, searches: List<String>)
    /** Removes every list of a deleted login. */
    fun forget(userId: String)
}

/** For previews, sample data and tests. */
class MemoryRecentSearches : RecentSearches {
    private val lists = mutableMapOf<Pair<String, String>, List<String>>()
    override fun read(userId: String, businessId: String) = lists[userId to businessId].orEmpty()
    override fun write(userId: String, businessId: String, searches: List<String>) { lists[userId to businessId] = searches }
    override fun forget(userId: String) { lists.keys.removeAll { it.first == userId } }
}

private const val KEPT = 8

/**
 * Puts [search] first. The same words are not listed twice, and "Bas" makes way when it was only
 * a stop on the way to "Bashir". One letter is not a search.
 */
fun List<String>.withSearch(search: String): List<String> {
    val text = search.trim()
    if (text.length < 2) return this
    val others = filterIndexed { i, old -> !old.equals(text, true) && !(i == 0 && text.startsWith(old, true)) }
    return (listOf(text) + others).take(KEPT)
}
