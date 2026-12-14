package ai.opencode.feature.auto

import android.content.Context

/** What the car says about driving restrictions. */
enum class CarRestriction { Unknown, Parked, Driving }

/**
 * `CarUxRestrictions.isRequiresDistractionOptimization()` as parking: false means the car is
 * parked (or otherwise unrestricted), true means it is moving, and null (no answer) keeps the
 * manual toggle.
 */
fun carRestriction(requiresDistractionOptimization: Boolean?): CarRestriction = when (requiresDistractionOptimization) {
    null -> CarRestriction.Unknown
    false -> CarRestriction.Parked
    true -> CarRestriction.Driving
}

/** The parked state to show: a manual choice wins, then the car, then driving (voice-only). */
fun carParked(auto: Boolean?, manual: Boolean?): Boolean = manual ?: auto ?: false

/**
 * A best-effort read of the car's UX restrictions. Automotive OS has
 * `android.car.Car` and `CarUxRestrictionsManager`, but they are not in the standard SDK this
 * app builds against, so they are reached by reflection; on a phone, or if anything is missing,
 * the probe answers Unknown and the UI keeps its manual Parked toggle.
 */
class CarRestrictions private constructor(
    private val read: () -> Boolean?,
    private val release: () -> Unit = {},
) : AutoCloseable {
    fun restriction(): CarRestriction = carRestriction(read())

    override fun close() = release()

    companion object {
        private const val CAR_CLASS = "android.car.Car"
        private const val UX_RESTRICTIONS_SERVICE = "car_ux_restrictions"

        fun unavailable(): CarRestrictions = CarRestrictions({ null })

        fun from(context: Context): CarRestrictions = try {
            val carClass = Class.forName(CAR_CLASS)
            val car = carClass.getMethod("createCar", Context::class.java).invoke(null, context)
            carClass.getMethod("connect").invoke(car)
            val manager = carClass.getMethod("getCarManager", String::class.java).invoke(car, UX_RESTRICTIONS_SERVICE)
            val current = manager?.javaClass?.getMethod("getCurrentCarUxRestrictions")
            CarRestrictions(
                read = {
                    runCatching {
                        val restrictions = current?.invoke(manager)
                        restrictions?.javaClass
                            ?.getMethod("isRequiresDistractionOptimization")
                            ?.invoke(restrictions) as? Boolean
                    }.getOrNull()
                },
                release = { runCatching { carClass.getMethod("disconnect").invoke(car) } },
            )
        } catch (_: Throwable) {
            unavailable()
        }
    }
}
