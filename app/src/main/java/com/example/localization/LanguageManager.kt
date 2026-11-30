package com.example.localization

import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import android.text.TextUtils
import android.view.View
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

enum class LanguageRegion {
    INDIAN,
    INTERNATIONAL
}

data class AppLanguage(
    val languageTag: String,
    val englishName: String,
    val nativeName: String,
    val flagEmoji: String,
    val region: LanguageRegion,
    val isRtl: Boolean = false,
    val isTranslationAvailable: Boolean = true
)

sealed interface UiText {
    data class StringResource(
        @StringRes val resId: Int,
        val args: List<Any> = emptyList()
    ) : UiText {
        constructor(@StringRes resId: Int, vararg args: Any) : this(resId, args.toList())
    }

    data class DynamicString(val value: String) : UiText

    fun asString(context: Context): String = when (this) {
        is DynamicString -> value
        is StringResource -> if (args.isEmpty()) {
            context.getString(resId)
        } else {
            context.getString(resId, *args.toTypedArray())
        }
    }

    @Composable
    fun asString(): String = asString(LocalContext.current)
}

/**
 * Offline Multi-Language engine for ICF Music v1.3.0.
 *
 * - Supports 50 bundled offline languages (24 Indian + 26 International) + System Default.
 * - Extensible architecture: add new entries to [allRegisteredLanguages] once their
 *   res/values-<qualifier>/strings.xml pack is bundled; only entries with
 *   [AppLanguage.isTranslationAvailable] == true are surfaced to users.
 * - Zero internet required. Instant in-place Compose locale switching without
 *   interrupting Media3 ExoPlayer audio playback.
 */
object LanguageManager {

    const val SYSTEM_DEFAULT_TAG: String = ""
    private const val BOOTSTRAP_PREFS_NAME = "icf_language_bootstrap"
    private const val BOOTSTRAP_KEY_TAG = "app_language_tag"

    private val rtlLanguageCodes = setOf("ar", "ur", "fa", "he", "iw", "ks", "sd")

    /**
     * Master registry of languages. Only languages whose bundled translations are
     * verified available ([AppLanguage.isTranslationAvailable] == true) are exposed
     * in [supportedLanguages].
     */
    private val allRegisteredLanguages: List<AppLanguage> = listOf(
        // 24 Indian Languages
        AppLanguage("en", "English", "English", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("hi", "Hindi", "हिन्दी", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("bn", "Bengali", "বাংলা", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("bho", "Bhojpuri", "भोजपुरी", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("pa", "Punjabi", "ਪੰਜਾਬੀ", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("gu", "Gujarati", "ગુજરાતી", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("mr", "Marathi", "मराठी", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("ta", "Tamil", "தமிழ்", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("te", "Telugu", "తెలుగు", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("kn", "Kannada", "ಕನ್ನಡ", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("ml", "Malayalam", "മലയാളം", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("or", "Odia", "ଓଡ଼ିଆ", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("as", "Assamese", "অসমীয়া", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("ur", "Urdu", "اردو", "🇮🇳", LanguageRegion.INDIAN, isRtl = true),
        AppLanguage("sa", "Sanskrit", "संस्कृतम्", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("ne", "Nepali", "नेपाली", "🇳🇵", LanguageRegion.INDIAN),
        AppLanguage("kok", "Konkani", "कोंकणी", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("ks", "Kashmiri", "کٲشُر", "🇮🇳", LanguageRegion.INDIAN, isRtl = true),
        AppLanguage("sd", "Sindhi", "سنڌي", "🇮🇳", LanguageRegion.INDIAN, isRtl = true),
        AppLanguage("mni", "Manipuri", "মৈতৈলোন্", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("brx", "Bodo", "बड़ो", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("doi", "Dogri", "डोगरी", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("sat", "Santali", "ᱥᱟᱱᱛᱟᱲᱤ", "🇮🇳", LanguageRegion.INDIAN),
        AppLanguage("mai", "Maithili", "मैथिली", "🇮🇳", LanguageRegion.INDIAN),

        // 26 International Languages
        AppLanguage("es", "Spanish", "Español", "🇪🇸", LanguageRegion.INTERNATIONAL),
        AppLanguage("fr", "French", "Français", "🇫🇷", LanguageRegion.INTERNATIONAL),
        AppLanguage("de", "German", "Deutsch", "🇩🇪", LanguageRegion.INTERNATIONAL),
        AppLanguage("pt", "Portuguese", "Português", "🇧🇷", LanguageRegion.INTERNATIONAL),
        AppLanguage("it", "Italian", "Italiano", "🇮🇹", LanguageRegion.INTERNATIONAL),
        AppLanguage("ru", "Russian", "Русский", "🇷🇺", LanguageRegion.INTERNATIONAL),
        AppLanguage("ar", "Arabic", "العربية", "🇸🇦", LanguageRegion.INTERNATIONAL, isRtl = true),
        AppLanguage("zh-CN", "Chinese (Simplified)", "简体中文", "🇨🇳", LanguageRegion.INTERNATIONAL),
        AppLanguage("zh-TW", "Chinese (Traditional)", "繁體中文", "🇹🇼", LanguageRegion.INTERNATIONAL),
        AppLanguage("ja", "Japanese", "日本語", "🇯🇵", LanguageRegion.INTERNATIONAL),
        AppLanguage("ko", "Korean", "한국어", "🇰🇷", LanguageRegion.INTERNATIONAL),
        AppLanguage("id", "Indonesian", "Bahasa Indonesia", "🇮🇩", LanguageRegion.INTERNATIONAL),
        AppLanguage("ms", "Malay", "Bahasa Melayu", "🇲🇾", LanguageRegion.INTERNATIONAL),
        AppLanguage("th", "Thai", "ไทย", "🇹🇭", LanguageRegion.INTERNATIONAL),
        AppLanguage("vi", "Vietnamese", "Tiếng Việt", "🇻🇳", LanguageRegion.INTERNATIONAL),
        AppLanguage("tr", "Turkish", "Türkçe", "🇹🇷", LanguageRegion.INTERNATIONAL),
        AppLanguage("fa", "Persian", "فارسی", "🇮🇷", LanguageRegion.INTERNATIONAL, isRtl = true),
        AppLanguage("nl", "Dutch", "Nederlands", "🇳🇱", LanguageRegion.INTERNATIONAL),
        AppLanguage("pl", "Polish", "Polski", "🇵🇱", LanguageRegion.INTERNATIONAL),
        AppLanguage("uk", "Ukrainian", "Українська", "🇺🇦", LanguageRegion.INTERNATIONAL),
        AppLanguage("el", "Greek", "Ελληνικά", "🇬🇷", LanguageRegion.INTERNATIONAL),
        AppLanguage("he", "Hebrew", "עברית", "🇮🇱", LanguageRegion.INTERNATIONAL, isRtl = true),
        AppLanguage("sw", "Swahili", "Kiswahili", "🇰🇪", LanguageRegion.INTERNATIONAL),
        AppLanguage("fil", "Filipino", "Filipino", "🇵🇭", LanguageRegion.INTERNATIONAL),
        AppLanguage("my", "Burmese", "မြန်မာဘာသာ", "🇲🇲", LanguageRegion.INTERNATIONAL),
        AppLanguage("si", "Sinhala", "සිංහල", "🇱🇰", LanguageRegion.INTERNATIONAL)
    )

    val supportedLanguages: List<AppLanguage> =
        allRegisteredLanguages.filter { it.isTranslationAvailable }

    val indianLanguages: List<AppLanguage> =
        supportedLanguages.filter { it.region == LanguageRegion.INDIAN }

    val internationalLanguages: List<AppLanguage> =
        supportedLanguages.filter { it.region == LanguageRegion.INTERNATIONAL }

    private val byTagMap: Map<String, AppLanguage> =
        supportedLanguages.associateBy { normalizeTagKey(it.languageTag) }

    fun normalizeLanguageTag(tag: String?): String {
        val trimmed = tag?.trim().orEmpty()
        if (trimmed.isEmpty()) return SYSTEM_DEFAULT_TAG
        val direct = byTagMap[normalizeTagKey(trimmed)]
        if (direct != null) return direct.languageTag
        // Handle legacy ISO codes or language+region fallbacks
        val lower = normalizeTagKey(trimmed)
        return when {
            lower == "in" || lower.startsWith("in-") -> "id"
            lower == "iw" || lower.startsWith("iw-") -> "he"
            lower.startsWith("zh-hant") || lower == "zh-hk" || lower == "zh-mo" -> "zh-TW"
            lower.startsWith("zh") -> "zh-CN"
            else -> {
                val baseLang = lower.substringBefore('-')
                byTagMap[baseLang]?.languageTag ?: SYSTEM_DEFAULT_TAG
            }
        }
    }

    private fun normalizeTagKey(tag: String): String =
        tag.trim().replace('_', '-').lowercase(Locale.US)

    fun findLanguage(tag: String?): AppLanguage? {
        val normalized = normalizeLanguageTag(tag)
        if (normalized.isEmpty()) return null
        return byTagMap[normalizeTagKey(normalized)]
    }

    fun filterLanguages(query: String, region: LanguageRegion? = null): List<AppLanguage> {
        val source = when (region) {
            LanguageRegion.INDIAN -> indianLanguages
            LanguageRegion.INTERNATIONAL -> internationalLanguages
            null -> supportedLanguages
        }
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return source
        return source.filter { lang ->
            lang.englishName.contains(trimmed, ignoreCase = true) ||
                lang.nativeName.contains(trimmed, ignoreCase = true) ||
                lang.languageTag.contains(trimmed, ignoreCase = true)
        }
    }

    fun getSystemDefaultLocale(): Locale {
        return LocaleList.getDefault().takeIf { !it.isEmpty }?.get(0) ?: Locale.getDefault()
    }

    fun resolveSystemDefaultDisplayName(): String {
        val systemLocale = getSystemDefaultLocale()
        val matched = findLanguage(systemLocale.toLanguageTag())
            ?: findLanguage(systemLocale.language)
        if (matched != null) {
            return "${matched.nativeName} (${matched.englishName})"
        }
        val display = systemLocale.getDisplayLanguage(systemLocale)
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(systemLocale) else it.toString() }
        return display.ifBlank { "English" }
    }

    fun resolveEffectiveLocale(languageTag: String?): Locale {
        val normalized = normalizeLanguageTag(languageTag)
        if (normalized.isEmpty()) {
            val systemLocale = getSystemDefaultLocale()
            val matchedSystem = findLanguage(systemLocale.toLanguageTag())
                ?: findLanguage(systemLocale.language)
            return if (matchedSystem != null) {
                toAndroidLocale(matchedSystem.languageTag)
            } else {
                // English fallback for unsupported device locales
                Locale.ENGLISH
            }
        }
        return toAndroidLocale(normalized)
    }

    fun toAndroidLocale(languageTag: String): Locale {
        val normalized = normalizeTagKey(languageTag)
        return when (normalized) {
            "zh-cn" -> Locale.SIMPLIFIED_CHINESE
            "zh-tw" -> Locale.TRADITIONAL_CHINESE
            "id" -> Locale("in")
            "he" -> Locale("iw")
            else -> Locale.forLanguageTag(languageTag)
        }
    }

    fun isRtlLanguage(languageTag: String?): Boolean {
        val normalized = normalizeLanguageTag(languageTag)
        if (normalized.isNotEmpty()) {
            findLanguage(normalized)?.let { return it.isRtl }
        }
        val effective = resolveEffectiveLocale(languageTag)
        val langCode = effective.language.lowercase(Locale.US)
        if (langCode in rtlLanguageCodes) return true
        return TextUtils.getLayoutDirectionFromLocale(effective) == View.LAYOUT_DIRECTION_RTL
    }

    private class LocalizedResourcesContextWrapper(
        base: Context,
        private val localizedConfigContext: Context
    ) : ContextWrapper(base) {
        override fun getResources(): Resources = localizedConfigContext.resources
        override fun getAssets(): AssetManager = localizedConfigContext.assets
        override fun getApplicationContext(): Context = baseContext.applicationContext ?: this
    }

    private fun createConfigContextInternal(base: Context, languageTag: String?): Context {
        val targetLocale = resolveEffectiveLocale(languageTag)
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(targetLocale))
        config.setLayoutDirection(targetLocale)
        return base.createConfigurationContext(config)
    }

    fun createLocalizedContext(base: Context, languageTag: String?): Context {
        return runCatching {
            val configContext = createConfigContextInternal(base, languageTag)
            LocalizedResourcesContextWrapper(base, configContext)
        }.getOrDefault(base)
    }

    fun saveBootstrapLanguageTag(context: Context, languageTag: String) {
        val normalized = normalizeLanguageTag(languageTag)
        runCatching {
            (context.applicationContext ?: context)
                .getSharedPreferences(BOOTSTRAP_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(BOOTSTRAP_KEY_TAG, normalized)
                .apply()
        }
    }

    fun readBootstrapLanguageTag(context: Context): String {
        return runCatching {
            val prefs = context.getSharedPreferences(BOOTSTRAP_PREFS_NAME, Context.MODE_PRIVATE)
            normalizeLanguageTag(prefs.getString(BOOTSTRAP_KEY_TAG, SYSTEM_DEFAULT_TAG))
        }.getOrDefault(SYSTEM_DEFAULT_TAG)
    }

    fun wrapContext(base: Context): Context {
        val savedTag = readBootstrapLanguageTag(base)
        if (savedTag.isEmpty()) return base
        return runCatching {
            createConfigContextInternal(base, savedTag)
        }.getOrDefault(base)
    }

    fun syncPlatformLocaleManager(context: Context, languageTag: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val localeManager = context.getSystemService(LocaleManager::class.java) ?: return
                val normalized = normalizeLanguageTag(languageTag)
                localeManager.applicationLocales = if (normalized.isEmpty()) {
                    LocaleList.getEmptyLocaleList()
                } else {
                    LocaleList.forLanguageTags(normalized)
                }
            }
        }
    }
}
