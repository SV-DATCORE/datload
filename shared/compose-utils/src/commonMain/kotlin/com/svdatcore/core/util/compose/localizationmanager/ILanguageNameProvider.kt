package com.svdatcore.core.util.compose.localizationmanager

import java.util.Locale

interface ILanguageNameProvider {
    fun getNativeName(myLocale: MyLocale): String
}

object LanguageNameProvider : ILanguageNameProvider {
    private val list = mapOf(
        "af" to "Afrikaans",
        "ak" to "Akan",
        "am" to "አማርኛ",
        "ar" to "العربية",
        "as" to "অসমীয়া",
        "az" to "Azərbaycanca",
        "be" to "Беларуская",
        "bg" to "Български",
        "bm" to "Bamanankan",
        "bn" to "বাংলা",
        "bo" to "བོད་སྐད་",
        "bqi" to "لۊری بختیاری",
        "br" to "Brezhoneg",
        "bs" to "Bosanski",
        "ca" to "Català",
        "ckb" to "کوردیی سۆرانی",
        "cs" to "Čeština",
        "cy" to "Cymraeg",
        "da" to "Dansk",
        "de" to "Deutsch",
        "de_AT" to "Österreichisches Deutsch",
        "de_CH" to "Schweizer Hochdeutsch",
        "dz" to "རྫོང་ཁ",
        "ee" to "Eʋegbe",
        "el" to "Ελληνικά",
        "en" to "English",
        "eo" to "Esperanto",
        "es" to "Español",
        "et" to "Eesti",
        "eu" to "Euskara",
        "fa" to "فارسی",
        "ff" to "Pulaar",
        "fi" to "Suomi",
        "fo" to "Føroyskt",
        "fr" to "Français",
        "fr_CA" to "Français canadien",
        "fr_CH" to "Français suisse",
        "fy" to "Frysk",
        "ga" to "Gaeilge",
        "gd" to "Gàidhlig",
        "gl" to "Galego",
        "gu" to "ગુજરાતી",
        "gv" to "Gaelg",
        "ha" to "Hausa",
        "he" to "עברית",
        "hi" to "हिन्दी",
        "hr" to "Hrvatski",
        "hu" to "Magyar",
        "hy" to "Հայերեն",
        "id" to "Bahasa Indonesia",
        "ig" to "Igbo",
        "ii" to "ꆈꌠꉙ",
        "is" to "Íslenska",
        "it" to "Italiano",
        "ja" to "日本語",
        "ka" to "ქართული",
        "ki" to "Gikuyu",
        "kk" to "Қазақ тілі",
        "kl" to "Kalaallisut",
        "km" to "ខ្មែរ",
        "kn" to "ಕನ್ನಡ",
        "ko" to "한국어",
        "ks" to "کٲشُر",
        "kw" to "Kernewek",
        "ky" to "Кыргызча",
        "lb" to "Lëtzebuergesch",
        "lg" to "Luganda",
        "ln" to "Lingála",
        "lo" to "ລາວ",
        "lt" to "Lietuvių",
        "lu" to "Tshiluba",
        "lv" to "Latviešu",
        "mg" to "Malagasy",
        "mk" to "Македонски",
        "ml" to "മലയാളം",
        "mn" to "Монгол",
        "mr" to "मराठी",
        "ms" to "Bahasa Melayu",
        "mt" to "Malti",
        "my" to "ဗမာ",
        "nb" to "Norsk Bokmål",
        "nd" to "IsiNdebele",
        "ne" to "नेपाली",
        "nl" to "Nederlands",
        "nl_BE" to "Vlaams",
        "nn" to "Nynorsk",
        "no" to "Norsk",
        "om" to "Oromoo",
        "or" to "ଓଡ଼ିଆ",
        "os" to "Ирон",
        "pa" to "ਪੰਜਾਬੀ",
        "pl" to "Polski",
        "ps" to "پښتو",
        "pt" to "Português",
        "pt_BR" to "Português do Brasil",
        "qu" to "Runasimi",
        "rm" to "Rumantsch",
        "rn" to "Ikirundi",
        "ro" to "Română",
        "ro_MD" to "moldovenească",
        "ru" to "Русский",
        "rw" to "Kinyarwanda",
        "se" to "Davvisámegiella",
        "sg" to "Sängö",
        "sh" to "Srpskohrvatski",
        "si" to "සිංහල",
        "sk" to "Slovenčina",
        "sl" to "Slovenščina",
        "sn" to "chiShona",
        "so" to "Soomaali",
        "sq" to "Shqip",
        "sr" to "Српски",
        "sv" to "Svenska",
        "sw" to "Kiswahili",
        "ta" to "தமிழ்",
        "te" to "తెలుగు",
        "th" to "ไทย",
        "ti" to "ትግርኛ",
        "tl" to "Tagalog",
        "to" to "lea fakatonga",
        "tr" to "Türkçe",
        "ug" to "ئۇيغۇرچە",
        "uk" to "Українська",
        "ur" to "اردو",
        "uz" to "Oʻzbekcha",
        "vi" to "Tiếng Việt",
        "yi" to "ייִדיש",
        "yo" to "Èdè Yorùbá",
        "zh" to "中文",
        "zh_CN" to "简体中文",
        "zh_TW" to "正體中文",
        "zu" to "isiZulu"
    )

    override fun getNativeName(myLocale: MyLocale): String {
        val languageCode = myLocale.languageCode
        val countryCode = myLocale.countryCode
        if (countryCode != null) {
            list["${languageCode}_${countryCode}"]?.let {
                return it
            }
        }
        list[languageCode]?.let {
            return it
        }
        return default(myLocale)
    }

    private fun default(myLocale: MyLocale): String {
        return myLocale
            .toLocale()
            .let { it.getDisplayName(it) }
    }
}

private fun MyLocale.toLocale(): Locale {
    val language = languageCode
    val country = countryCode
    return if (country == null) {
        Locale(language)
    } else {
        Locale(language, country)
    }
}
