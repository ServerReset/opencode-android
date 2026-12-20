package ai.opencode.feature.drawer.motion

import ai.opencode.core.strings.localized
import ai.opencode.feature.drawer.R
import ai.opencode.core.ui.appFormattingLocale
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

/**
 * A session's last activity as the drawer's time reveal shows it: the time today, then Yesterday,
 * the weekday within the week, and a short numeric date. Formats are java.time's localized short
 * styles. Pass [hour24] (`DateFormat.is24HourFormat`) so the time follows the device's 24-hour
 * setting.
 */
object DrawerTimestamp {
    private val cache = ConcurrentHashMap<String, String>()

    fun text(
        date: Instant,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = appFormattingLocale(),
        hour24: Boolean? = null,
    ): String = Day(now, zone, locale, hour24).text(date)

    /** Today, worked out once for a list of times (`DrawerListModel.build`). */
    class Day(
        now: Instant,
        private val zone: ZoneId = ZoneId.systemDefault(),
        private val locale: Locale = appFormattingLocale(),
        private val hour24: Boolean? = null,
    ) {
        private val today = now.atZone(zone).truncatedTo(ChronoUnit.DAYS)
        private val todayDate = today.toLocalDate()
        private val tag = locale.toLanguageTag()

        fun text(date: Instant): String {
            val zoned = date.atZone(zone)
            val days = ChronoUnit.DAYS.between(zoned.toLocalDate(), todayDate).toInt()
            // One entry per minute, day bucket, locale and zone.
            val key = "${date.epochSecond / 60}|$days|$tag|${zone.id}|$hour24"
            cache[key]?.let { return it }
            val formatted = uncachedText(zoned, today, days, locale, hour24)
            if (cache.size > 2_000) cache.clear()
            cache[key] = formatted
            return formatted
        }
    }

    private fun uncachedText(date: ZonedDateTime, today: ZonedDateTime, days: Int, locale: Locale, hour24: Boolean?): String {
        val time = if (hour24 == null) {
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
        } else {
            DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, if (hour24) "Hm" else "hm"), locale)
        }
        // Java.time's short style has two digits.
        val numericPattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern(FormatStyle.SHORT, null, IsoChronology.INSTANCE, locale)
        val numeric = DateTimeFormatter.ofPattern(numericPattern.replace(Regex("y+"), "y"), locale)
        if (days == 0 && !date.isBefore(today)) return date.format(time)
        if (!date.isBefore(today)) return date.format(numeric)
        if (!date.isBefore(today.minusDays(1))) return localized(R.string.drawer_date_yesterday)
        if (!date.isBefore(today.minusDays(6))) return date.format(DateTimeFormatter.ofPattern("EEEE", locale))
        return date.format(numeric)
    }
}


/**
 * Whether a keyboard overlaps the screen, so the drawer can put its footer backdrop at its bottom
 * while any keyboard is on screen. The drawer container owns one and [rememberDrawerKeyboardHold]
 * feeds it.
 */
@Stable
class DrawerKeyboardMonitor {
    /** The IME overlaps the window (`WindowInsets.ime` bottom > 0). */
    var isImeVisible: Boolean by mutableStateOf(false)
    /** The drawer holds the composer's keyboard ([DrawerKeyboardHold]). */
    var isHoldingKeyboard: Boolean by mutableStateOf(false)
    val isKeyboardOnScreen: Boolean get() = isImeVisible || isHoldingKeyboard
}
