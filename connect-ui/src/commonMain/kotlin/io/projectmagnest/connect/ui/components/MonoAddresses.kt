package io.projectmagnest.connect.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** [text] with every one of [addresses] monospaced, as addresses are everywhere in Magnest. */
@Composable
internal fun withMonoAddresses(text: String, addresses: List<String>): AnnotatedString {
    val mono = SpanStyle(fontFamily = MagnestTheme.typography.mono.fontFamily)
    return AnnotatedString(
        text,
        addresses.filter { it.isNotEmpty() && it in text }.map { address ->
            val start = text.indexOf(address)
            AnnotatedString.Range(mono, start, start + address.length)
        },
    )
}
