package dev.markdownbar

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * What the reading bar controls. Also the persisted form and the wire form
 * between the IDE and the preview page, so every entry point goes through
 * [normalized] — the page and the settings file are both untrusted input.
 */
data class ReadingState(
    var widthMode: String = DEFAULT_WIDTH_MODE,
    var customChars: Int = DEFAULT_CHARS,
    /** Pixels; 0 = the preview's own size. */
    var fontSize: Int = 0,
    /** "" = the preview's own font. */
    var fontFamily: String = "",
) {
    fun normalized(): ReadingState = ReadingState(
        widthMode = if (widthMode in WIDTH_MODES) widthMode else DEFAULT_WIDTH_MODE,
        customChars = customChars.coerceIn(MIN_CHARS, MAX_CHARS),
        fontSize = if (fontSize <= 0) 0 else fontSize.coerceIn(MIN_FONT, MAX_FONT),
        fontFamily = fontFamily.trim().takeIf(::isSafeFamily).orEmpty(),
    )

    /** CSS `max-width` for the text column, or null for no cap. */
    fun maxWidthCss(): String? = when (widthMode) {
        "a4" -> "160mm" // A4 with 25 mm margins
        "narrow" -> "66ch"
        "medium" -> "80ch"
        "wide" -> "100ch"
        "custom" -> "${customChars.coerceIn(MIN_CHARS, MAX_CHARS)}ch"
        else -> null
    }

    /** The message the page receives: the state, its resolved width, and the fonts to offer. */
    fun toJson(fonts: List<String>): String {
        val json = JsonObject()
        json.addProperty("widthMode", widthMode)
        json.addProperty("customChars", customChars)
        json.addProperty("fontSize", fontSize)
        json.addProperty("fontFamily", fontFamily)
        json.add("maxWidth", maxWidthCss()?.let { com.google.gson.JsonPrimitive(it) } ?: JsonNull.INSTANCE)
        json.add("fonts", JsonArray().also { array -> fonts.forEach(array::add) })
        return json.toString()
    }

    companion object {
        const val MIN_CHARS = 40
        const val MAX_CHARS = 200
        const val MIN_FONT = 8
        const val MAX_FONT = 32
        const val DEFAULT_WIDTH_MODE = "medium"
        const val DEFAULT_CHARS = 80
        private const val MAX_FAMILY_LENGTH = 100

        val WIDTH_MODES: List<String> = listOf("a4", "narrow", "medium", "wide", "full", "custom")

        /**
         * Null unless [json] is a JSON object. Missing or mistyped fields keep the
         * value from [base], so a partial message never wipes the other choices.
         */
        fun fromJson(json: String, base: ReadingState = ReadingState()): ReadingState? {
            val obj = try {
                JsonParser.parseString(json)
            } catch (_: Exception) {
                return null
            }
            if (obj == null || !obj.isJsonObject) return null
            val o = obj.asJsonObject
            return ReadingState(
                widthMode = o["widthMode"].string() ?: base.widthMode,
                customChars = o["customChars"].int(MIN_CHARS, MAX_CHARS) ?: base.customChars,
                fontSize = o["fontSize"].int(0, MAX_FONT) ?: base.fontSize,
                fontFamily = o["fontFamily"].string() ?: base.fontFamily,
            ).normalized()
        }

        // A family name ends up inside a CSS value; anything that could close a
        // string or a declaration is refused rather than escaped.
        private fun isSafeFamily(name: String): Boolean =
            name.length <= MAX_FAMILY_LENGTH && name.all { it.isLetterOrDigit() || it in " -_.,()+&" }

        private fun JsonElement?.string(): String? =
            if (this != null && isJsonPrimitive && asJsonPrimitive.isString) asString else null

        // Read as double and clamp before narrowing: 1e9 must not wrap around.
        private fun JsonElement?.int(min: Int, max: Int): Int? {
            if (this == null || !isJsonPrimitive || !asJsonPrimitive.isNumber) return null
            val value = asDouble
            if (value.isNaN()) return null
            return value.coerceIn(min.toDouble(), max.toDouble()).toInt()
        }
    }
}
