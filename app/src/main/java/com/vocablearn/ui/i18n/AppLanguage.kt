package com.vocablearn.ui.i18n

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

/** Per-app UI languages supported by Vocab Quest. */
enum class AppLanguage(
    val languageTag: String,
    /** Native-script label so users can find their language in any locale. */
    val nativeLabel: String,
) {
    ENGLISH("en", "English"),
    SIMPLIFIED_CHINESE("zh-CN", "简体中文"),
    ;

    companion object {
        fun current(): AppLanguage {
            val tags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
            val resolved = tags.ifBlank {
                Locale.getDefault().toLanguageTag()
            }
            return fromTag(resolved)
        }

        fun fromTag(tag: String): AppLanguage =
            if (tag.startsWith("zh", ignoreCase = true)) SIMPLIFIED_CHINESE else ENGLISH

        fun apply(language: AppLanguage) {
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(language.languageTag),
            )
        }
    }
}
