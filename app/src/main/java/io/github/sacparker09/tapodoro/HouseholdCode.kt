package io.github.sacparker09.tapodoro

/**
 * What a Tapodoro QR code holds: a household [key] and optional [settings] (the same ones an
 * NFC tag can carry). A phone accepts a code only when it trusts the key: its own, or one it
 * joined from another phone. The key is random and never public, so a code can't be made
 * up from the source the way the old shared code could.
 *
 * Text form: `TAPODORO:<key>` or `TAPODORO:<key>?<settings>`, with settings as in
 * [TagSettings.encode]. Codes printed before households existed (`TAPBLOK:<key>`) read as a
 * household code with no settings, so they keep working on the phone that made them.
 */
data class HouseholdCode(val key: String, val settings: TagSettings = TagSettings()) {

    fun encode(): String =
        PREFIX + key + if (settings.isEmpty) "" else "?" + settings.encode()

    companion object {
        private const val PREFIX = "TAPODORO:"
        private const val OLD_PREFIX = "TAPBLOK:"
        private val KEY = Regex("[0-9a-f]{32}")

        /** The code in [text], or null when it isn't a Tapodoro code. */
        fun parse(text: String?): HouseholdCode? {
            val body = when {
                text == null -> return null
                text.startsWith(PREFIX) -> text.removePrefix(PREFIX)
                text.startsWith(OLD_PREFIX) -> text.removePrefix(OLD_PREFIX)
                else -> return null
            }
            val key = body.substringBefore('?')
            if (!KEY.matches(key)) return null
            val settings = body.substringAfter('?', "")
                .takeIf { it.isNotEmpty() }
                ?.let { TagSettings.decode(it) }
                ?: TagSettings()
            return HouseholdCode(key, settings)
        }

        fun isKey(text: String): Boolean = KEY.matches(text)
    }
}
