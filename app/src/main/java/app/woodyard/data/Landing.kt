package app.woodyard.data

import app.woodyard.data.model.Session
import app.woodyard.data.model.Business

/** The first screen after a login. It is known only once the login's businesses are loaded. */
enum class Landing {
    /** One business: it is already open. */
    Home,
    /** Several: the person chooses, from a list that is already loaded. */
    ChooseBusiness,
    /** None yet: set up the first one. */
    SetUp,
    /** As [SetUp], but this Google account has no phone number yet: that comes first. */
    AddPhone;

    companion object {
        fun of(businesses: List<Business>, session: Session?) = when (businesses.size) {
            0 -> if (session?.needsPhone == true) AddPhone else SetUp
            1 -> Home
            else -> ChooseBusiness
        }
    }
}
