package io.github.barreltong.iris.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

internal data class TagColors(val container: Color, val content: Color)

/** Gender namespaces keep their identity in cards, details, and search capsules. */
@Composable
internal fun tagColors(label: String): TagColors {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    return when (label.trim().removePrefix("-").substringBefore(':', missingDelimiterValue = "tag").lowercase()) {
        "female" -> if (dark) TagColors(Color(0xFF3C2432), Color(0xFFFFB1CD))
            else TagColors(Color(0xFFFCE4ED), Color(0xFF8F284C))
        "male" -> if (dark) TagColors(Color(0xFF203149), Color(0xFFA4CAFF))
            else TagColors(Color(0xFFE3EEFF), Color(0xFF245495))
        else -> TagColors(scheme.surfaceContainerHigh, scheme.onSurface)
    }
}
