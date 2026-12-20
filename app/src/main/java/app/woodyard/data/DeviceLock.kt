package app.woodyard.data

/**
 * The PIN that locks only this phone. It never goes to the database; only a salted hash is kept
 * on the phone (see `PrefsDeviceLock`).
 */
interface DeviceLock {
    val pinOn: Boolean
    /** Sets a new 4 digit PIN, or turns the lock off with null. */
    fun setPin(pin: String?)
    fun check(pin: String): Boolean
}

/** For previews and sample data. */
class MemoryDeviceLock : DeviceLock {
    private var pin: String? = null
    override val pinOn get() = pin != null
    override fun setPin(pin: String?) { this.pin = pin }
    override fun check(pin: String) = pin == this.pin
}
