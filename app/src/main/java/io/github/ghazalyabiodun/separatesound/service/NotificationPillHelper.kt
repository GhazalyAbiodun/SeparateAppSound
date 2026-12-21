package io.github.ghazalyabiodun.separatesound.service

/** Builds the compact status-bar label used by Android Live Updates. */
internal object NotificationPillHelper {
    fun buildShortPillText(
        appLabel: String?,
        externalName: String?,
        routingActive: Boolean,
        fallbackLabel: String,
        volumeLabel: String? = null,
        volumePercent: Int? = null
    ): String {
        val app = appLabel?.trim().orEmpty()
        val ext = externalName?.trim().orEmpty()
        val raw = when {
            routingActive && !volumeLabel.isNullOrBlank() && volumePercent != null ->
                "${truncatePart(volumeLabel.trim(), 15)} ${volumePercent.coerceIn(0, 100)}%"
            routingActive && app.isNotEmpty() && ext.isNotEmpty() ->
                "${truncatePart(app, 10)} → ${truncatePart(ext, 9)}"
            app.isNotEmpty() -> truncatePart(app, 18)
            else -> truncatePart(fallbackLabel, 18)
        }
        return raw.take(22)
    }

    private fun truncatePart(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        return text.take(maxChars - 1).trimEnd() + "…"
    }
}
