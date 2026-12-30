package io.github.edwardlucas.gwamanager.data

import android.net.Uri

data class SharedWebAppDraft(
    val url: String,
    val suggestedName: String
)

object SharedLinkParser {
    private val URL_PATTERN = Regex("""https?://[^\s<>"'()]+""", RegexOption.IGNORE_CASE)
    private val TRAILING_PUNCTUATION = charArrayOf('.', ',', ';', ':', '!', '?', ')', ']')

    fun parse(sharedText: String?, sharedSubject: String? = null): SharedWebAppDraft? {
        val text = sharedText?.trim().orEmpty()
        if (text.isEmpty()) {
            return null
        }

        val extractedUrl = extractFirstUrl(text) ?: return null
        val validatedUrl = WebAppUrlValidator.validate(extractedUrl) ?: return null

        val subject = sharedSubject?.trim().orEmpty()
        val textWithoutUrl = text.replace(extractedUrl, "").trim().trim('-', '|', ':', ' ')
        val suggestedName = when {
            subject.isNotEmpty() && !subject.startsWith("http", ignoreCase = true) -> subject
            textWithoutUrl.isNotEmpty() && textWithoutUrl.length <= MAX_NAME_LENGTH -> textWithoutUrl
            else -> suggestNameFromUrl(validatedUrl)
        }.take(MAX_NAME_LENGTH)

        return SharedWebAppDraft(
            url = validatedUrl,
            suggestedName = suggestedName
        )
    }

    private fun extractFirstUrl(text: String): String? {
        val match = URL_PATTERN.find(text) ?: return null
        return match.value.trimEnd(*TRAILING_PUNCTUATION)
    }

    fun suggestNameFromUrl(url: String): String {
        val host = Uri.parse(url).host.orEmpty()
            .removePrefix("www.")
            .removePrefix("m.")
        return host.ifBlank { "WebApp" }
    }

    private const val MAX_NAME_LENGTH = 80
}
