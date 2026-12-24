package app.woodyard.data

import app.woodyard.data.model.Business

/** The first screen after a login. It is known only once the login's businesses are loaded. */
enum class Landing {
    /** One business: it is already open. */
    Home,
    /** Several: the person chooses, from a list that is already loaded. */
    ChooseBusiness,
    /** None yet: set up the first one. */
    SetUp;

    companion object {
        fun of(businesses: List<Business>) = when (businesses.size) {
            0 -> SetUp
            1 -> Home
            else -> ChooseBusiness
        }
    }
}
