package com.example.model

data class LanguageOption(
    val code: String,
    val bcp47: String,
    val englishName: String,
    val nativeName: String,
    val badge: String
)

object SupportedLanguages {
    val AutoDetect = LanguageOption(
        code = "auto",
        bcp47 = "auto",
        englishName = "Auto-Detect",
        nativeName = "Detect Language",
        badge = "AUTO"
    )

    val all: List<LanguageOption> = listOf(
        LanguageOption("en", "en-US", "English", "English", "EN"),
        LanguageOption("es", "es-ES", "Spanish", "Español", "ES"),
        LanguageOption("fr", "fr-FR", "French", "Français", "FR"),
        LanguageOption("de", "de-DE", "German", "Deutsch", "DE"),
        LanguageOption("ja", "ja-JP", "Japanese", "日本語", "JA"),
        LanguageOption("ko", "ko-KR", "Korean", "한국어", "KO"),
        LanguageOption("zh", "zh-CN", "Mandarin Chinese", "中文", "ZH"),
        LanguageOption("hi", "hi-IN", "Hindi", "हिन्दी", "HI"),
        LanguageOption("pt", "pt-BR", "Portuguese", "Português", "PT"),
        LanguageOption("it", "it-IT", "Italian", "Italiano", "IT"),
        LanguageOption("ar", "ar-SA", "Arabic", "العربية", "AR"),
        LanguageOption("tr", "tr-TR", "Turkish", "Türkçe", "TR"),
        LanguageOption("id", "id-ID", "Indonesian", "Bahasa Indonesia", "ID"),
        LanguageOption("vi", "vi-VN", "Vietnamese", "Tiếng Việt", "VI"),
        LanguageOption("th", "th-TH", "Thai", "ไทย", "TH"),
        LanguageOption("ru", "ru-RU", "Russian", "Русский", "RU"),
        LanguageOption("pl", "pl-PL", "Polish", "Polski", "PL"),
        LanguageOption("nl", "nl-NL", "Dutch", "Nederlands", "NL"),
        LanguageOption("sv", "sv-SE", "Swedish", "Svenska", "SV"),
        LanguageOption("uk", "uk-UA", "Ukrainian", "Українська", "UK")
    )

    fun findByCode(code: String): LanguageOption {
        if (code.equals("auto", ignoreCase = true)) return AutoDetect
        return all.firstOrNull {
            it.code.equals(code, ignoreCase = true) ||
                it.englishName.equals(code, ignoreCase = true)
        } ?: all.first()
    }
}
