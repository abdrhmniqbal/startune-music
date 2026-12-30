package com.startune.music.utils

import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.log2
import kotlin.math.roundToInt

/**
 * Playback pitch arithmetic, mirroring [PlaybackSpeedUtils]: integer hundredths so stored and
 * displayed values never drift. Pitch is a multiplier on the original key, so 1 is unchanged,
 * 2 is an octave up and 0.5 is an octave down, independent of the playback speed.
 */
object PlaybackPitchUtils {
    const val MIN_HUNDREDTHS = 50
    const val MAX_HUNDREDTHS = 200
    const val DEFAULT_HUNDREDTHS = 100
    const val FINE_STEP_HUNDREDTHS = 5

    const val MIN_PITCH = MIN_HUNDREDTHS / 100f
    const val MAX_PITCH = MAX_HUNDREDTHS / 100f
    const val DEFAULT_PITCH = DEFAULT_HUNDREDTHS / 100f

    /** Material Slider `steps` (interior stops) for one stop every 0.05× across the range. */
    const val SLIDER_STEPS = (MAX_HUNDREDTHS - MIN_HUNDREDTHS) / FINE_STEP_HUNDREDTHS - 1

    /**
     * Semitone presets rounded to hundredths: -12, -6, -3, 0, +3, +6 and +12 semitones.
     * The exact factors are 2^(n/12); storing the rounded hundredths keeps the same
     * no-drift guarantee as every other value here.
     */
    val PRESETS: List<Float> = listOf(0.5f, 0.71f, 0.84f, 1f, 1.19f, 1.41f, 2f)

    /** Longest text the exact-pitch field accepts: two digits, a separator and two decimals. */
    const val MAX_INPUT_LENGTH = 5

    private const val ARABIC_DECIMAL_SEPARATOR = '٫'
    private val INPUT_PATTERN = Regex("""^\d{0,2}([.,]\d{0,2})?$""")

    /**
     * Pitch in hundredths, clamped to the supported range. Non-finite input falls back to the
     * default; clamping happens before scaling so roundToInt never sees NaN or overflows.
     */
    fun toHundredths(pitch: Float): Int {
        if (!pitch.isFinite()) return DEFAULT_HUNDREDTHS
        return (pitch.coerceIn(MIN_PITCH, MAX_PITCH) * 100f).roundToInt()
            .coerceIn(MIN_HUNDREDTHS, MAX_HUNDREDTHS)
    }

    /** Canonical stored form: clamped and rounded to 0.01 (1.1899999f becomes 1.19f). */
    fun normalize(pitch: Float): Float = toHundredths(pitch) / 100f

    /** Nearest 0.05 stop, for slider values that come back as 1.1499999f and similar. */
    fun snapToFineStep(pitch: Float): Float {
        if (!pitch.isFinite()) return DEFAULT_PITCH
        val stepsPerUnit = 100f / FINE_STEP_HUNDREDTHS
        val ticks = (pitch.coerceIn(MIN_PITCH, MAX_PITCH) * stepsPerUnit).roundToInt()
        return (ticks * FINE_STEP_HUNDREDTHS).coerceIn(MIN_HUNDREDTHS, MAX_HUNDREDTHS) / 100f
    }

    /**
     * Moves to the next 0.05 stop in [direction] (positive is higher). An off-grid value such
     * as 1.19 goes to 1.20 or 1.15 rather than to 1.24 or 1.14.
     */
    fun stepBy(pitch: Float, direction: Int): Float {
        val hundredths = toHundredths(pitch)
        val step = FINE_STEP_HUNDREDTHS
        val next = if (direction > 0) {
            (hundredths / step + 1) * step
        } else {
            ((hundredths + step - 1) / step - 1) * step
        }
        return next.coerceIn(MIN_HUNDREDTHS, MAX_HUNDREDTHS) / 100f
    }

    fun canStep(pitch: Float, direction: Int): Boolean {
        val hundredths = toHundredths(pitch)
        return if (direction > 0) hundredths < MAX_HUNDREDTHS else hundredths > MIN_HUNDREDTHS
    }

    /** Compares by hundredths, so 1.1899999f matches 1.19f. */
    fun matches(a: Float, b: Float): Boolean = toHundredths(a) == toHundredths(b)

    fun isNormal(pitch: Float): Boolean = toHundredths(pitch) == DEFAULT_HUNDREDTHS

    /** Semitones above the original key: 0 at 1×, +12 at 2×, -12 at 0.5×. */
    fun semitones(pitch: Float): Float = 12f * log2(normalize(pitch))

    /**
     * Signed semitones to the nearest half semitone, trailing ".0" dropped: "+3", "-1.5", "0".
     * Half-semitone rounding keeps the hundredth-rounded presets honest on their chips:
     * 0.71× is -5.93 semitones exactly, but the preset means -6. The unit itself comes from
     * a string resource at the call site.
     */
    fun formatSemitones(pitch: Float, locale: Locale = Locale.getDefault()): String {
        val halfSteps = (semitones(pitch) * 2f).roundToInt()
        if (halfSteps == 0) return "0"
        val sign = if (halfSteps > 0) "+" else "-"
        val absolute = kotlin.math.abs(halfSteps)
        val whole = absolute / 2
        return if (absolute % 2 == 0) {
            "$sign$whole"
        } else {
            "$sign$whole${decimalSeparator(locale)}5"
        }
    }

    /**
     * Parses a typed pitch such as "1.19", "1,19", " 1.19× ", "1.19x", ".75" or "2". Returns
     * null for blank text, NaN, Infinity, exponents, more than two decimals and values outside
     * the supported range. Non-ASCII digits and the Arabic decimal separator are accepted, so
     * any keyboard and the locale-formatted label both parse.
     */
    fun parse(input: String): Float? {
        val cleaned = input.trim().trimEnd('×', 'x', 'X').trim()
            .map { char ->
                when {
                    char == ARABIC_DECIMAL_SEPARATOR -> '.'
                    char.isDigit() -> '0' + char.digitToInt()
                    else -> char
                }
            }
            .joinToString("")
        if (cleaned.none { it in '0'..'9' } || !INPUT_PATTERN.matches(cleaned)) return null
        val hundredths = cleaned.replace(',', '.')
            .toBigDecimal()
            .setScale(2, RoundingMode.UNNECESSARY)
            .movePointRight(2)
            .intValueExact()
        return if (hundredths in MIN_HUNDREDTHS..MAX_HUNDREDTHS) hundredths / 100f else null
    }

    /**
     * Whether [text] can stand in the exact-pitch field while it is being typed: at most
     * [MAX_INPUT_LENGTH] characters, digits and a single decimal separator. Range checks are
     * left to [parse] so the user can clear the field and type a new value.
     */
    fun isEditableInput(text: String): Boolean {
        if (text.length > MAX_INPUT_LENGTH) return false
        var separators = 0
        for (char in text) {
            when {
                char.isDigit() -> Unit
                char == '.' || char == ',' || char == ARABIC_DECIMAL_SEPARATOR -> separators++
                else -> return false
            }
        }
        return separators <= 1
    }

    /** Shortest form: "1", "1.5", "1.19", in ASCII digits with a decimal comma or dot. */
    fun formatCompact(pitch: Float, locale: Locale = Locale.getDefault()): String {
        val hundredths = toHundredths(pitch)
        val whole = hundredths / 100
        val fraction = hundredths % 100
        val separator = decimalSeparator(locale)
        return when {
            fraction == 0 -> "$whole"
            fraction % 10 == 0 -> "$whole$separator${fraction / 10}"
            else -> "$whole$separator${fraction.toString().padStart(2, '0')}"
        }
    }

    /** Always two decimals: "1.00", or "1,19" in locales that use a decimal comma. */
    fun formatFixed(pitch: Float, locale: Locale = Locale.getDefault()): String {
        val hundredths = toHundredths(pitch)
        val separator = decimalSeparator(locale)
        return "${hundredths / 100}$separator${(hundredths % 100).toString().padStart(2, '0')}"
    }

    /**
     * The locale's decimal comma, or a dot. Separators such as the Arabic one would sit oddly
     * next to the ASCII digits these labels use.
     */
    private fun decimalSeparator(locale: Locale): Char {
        val separator = DecimalFormatSymbols.getInstance(locale).decimalSeparator
        return if (separator == ',') ',' else '.'
    }
}
