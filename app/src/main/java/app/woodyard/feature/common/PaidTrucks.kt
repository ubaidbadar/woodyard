package app.woodyard.feature.common

import app.woodyard.app.usePeople
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.woodyard.app.useRepo
import app.woodyard.data.model.Truck
import app.woodyard.data.paidDrops
import app.woodyard.data.useLive

/** Every truck, newest first, and how much of each the buyers have paid. */
internal class PaidTrucks(val trucks: List<Truck>, val drops: Map<String, List<Long>>) {
    val paid = drops.mapValues { it.value.sum() }
}

/** Null while it loads. */
@Composable
internal fun usePaidTrucks(): PaidTrucks? {
    val repo = useRepo()
    val trucks = useLive { repo.trucks() }.data
    val people = usePeople()
    return remember(trucks, people) { if (trucks == null || people == null) null else PaidTrucks(trucks, trucks.paidDrops(people)) }
}
