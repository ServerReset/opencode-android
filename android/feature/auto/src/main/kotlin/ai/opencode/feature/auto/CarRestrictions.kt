package ai.opencode.feature.auto

import ai.opencode.core.log.AppLog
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
 * The car's UX restrictions. [from] returns a live probe on Automotive OS and an [unavailable]
 * one everywhere else (or when the platform classes can't be reached).
 */
interface CarRestrictions : AutoCloseable {
    /** Whether this device has a UX restrictions manager at all (false on phones). */
    val isAvailable: Boolean

    fun restriction(): CarRestriction

    override fun close() {}

    companion object {
        fun unavailable(): CarRestrictions = preview(CarRestriction.Unknown)

        /** A fixed state, for the car UI's QA preview (`CarHomeActivity`'s `preview` extra). */
        fun preview(value: CarRestriction): CarRestrictions = object : CarRestrictions {
            override val isAvailable = value != CarRestriction.Unknown
            override fun restriction() = value
        }

        fun from(context: Context): CarRestrictions = AndroidCarRestrictions.from(context) ?: unavailable()
    }
}

/**
 * Reads `android.car.Car` and `CarUxRestrictionsManager` by reflection: they exist on Automotive
 * OS but are not in the standard SDK this app builds against.
 */
private class AndroidCarRestrictions(
    private val read: () -> Boolean?,
    private val release: () -> Unit,
) : CarRestrictions {
    override val isAvailable = true

    override fun restriction(): CarRestriction = carRestriction(read())

    override fun close() = release()

    companion object {
        private const val CAR_CLASS = "android.car.Car"
        private const val UX_MANAGER_CLASS = "android.car.drivingstate.CarUxRestrictionsManager"

        /** The manager's getCarManager name has changed across releases; the class lookup is tried first. */
        private val UX_SERVICE_NAMES = listOf("car_ux_restriction", "car_ux_restrictions", "car_uxrestriction", "uxrestriction", "ux_restriction")

        fun from(context: Context): AndroidCarRestrictions? = try {
            val carClass = Class.forName(CAR_CLASS)
            val car = carClass.getMethod("createCar", Context::class.java).invoke(null, context)
            // createCar may already have connected it; connecting again throws.
            runCatching { carClass.getMethod("connect").invoke(car) }
            val managerClass = runCatching { Class.forName(UX_MANAGER_CLASS) }.getOrNull()
            val manager = managerClass?.let { type ->
                runCatching { carClass.getMethod("getCarManager", Class::class.java).invoke(car, type) }.getOrNull()
            } ?: UX_SERVICE_NAMES.firstNotNullOfOrNull { name ->
                runCatching { carClass.getMethod("getCarManager", String::class.java).invoke(car, name) }.getOrNull()
            }
            val current = manager?.javaClass?.getMethod("getCurrentCarUxRestrictions")
            if (manager == null || current == null) {
                AppLog.app.notice { "Car restrictions unavailable: no UX manager" }
                return null
            }
            var reported = false
            var reportedAnswer = false
            var lastAnswer: Boolean? = null
            AndroidCarRestrictions(
                read = {
                    val answer = runCatching {
                        val restrictions = current.invoke(manager)
                        restrictions?.javaClass
                            ?.getMethod("isRequiresDistractionOptimization")
                            ?.invoke(restrictions) as? Boolean
                    }.onFailure { failure ->
                        if (!reported) {
                            reported = true
                            AppLog.app.notice { "Car restriction read failed: ${failure::class.java.simpleName}" }
                        }
                    }.getOrNull()
                    if (!reportedAnswer || answer != lastAnswer) {
                        reportedAnswer = true
                        lastAnswer = answer
                        AppLog.app.notice { "Car restriction answer=$answer" }
                    }
                    answer
                },
                release = { runCatching { carClass.getMethod("disconnect").invoke(car) } },
            )
        } catch (failure: Throwable) {
            val cause = (failure as? java.lang.reflect.InvocationTargetException)?.targetException ?: failure
            AppLog.app.notice { "Car restrictions unavailable: ${cause::class.java.simpleName} ${cause.message}" }
            null
        }
    }
}
