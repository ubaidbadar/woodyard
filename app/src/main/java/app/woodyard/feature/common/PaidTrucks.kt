package app.woodyard.feature.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.woodyard.app.useRepo
import app.woodyard.data.model.Truck
import app.woodyard.data.paid
import app.woodyard.data.useLive

/** Every truck, newest first, and how much of each the buyers have paid. */
internal class PaidTrucks(val trucks: List<Truck>, val paid: Map<String, Long>)

/** Null while it loads. */
@Composable
internal fun usePaidTrucks(): PaidTrucks? {
    val repo = useRepo()
    val trucks = useLive { repo.trucks() }.data
    val people = useLive { repo.people() }.data
    return remember(trucks, people) { if (trucks == null || people == null) null else PaidTrucks(trucks, trucks.paid(people)) }
}
