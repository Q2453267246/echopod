package com.echopod.core.designsystem.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.DelegatableNode

/**
 * Quiet Paper theme. Dynamic color is intentionally not supported: the brand
 * accent (Mist Teal) is fixed and cover art is the main source of color.
 *
 * Ripples are disabled app-wide: `LocalIndication` covers `Modifier.clickable`
 * / `selectable` / `toggleable`, and `LocalRippleConfiguration = null` covers
 * Material 3 components (Button, IconButton, NavigationBarItem, Card…), which
 * create their ripple directly instead of reading `LocalIndication`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EchoPodTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) EchoPodDarkColors else EchoPodLightColors
    val typography = DefaultEchoPodTypography
    val materialColors = remember(colors) { colors.toMaterialColorScheme() }
    val materialTypography = remember(typography) { typography.toMaterialTypography() }
    CompositionLocalProvider(
        LocalEchoPodColors provides colors,
        LocalEchoPodTypography provides typography,
    ) {
        MaterialTheme(
            colorScheme = materialColors,
            typography = materialTypography,
            shapes = EchoPodShapes,
        ) {
            // Must be provided inside MaterialTheme, which sets LocalIndication to ripple().
            CompositionLocalProvider(
                LocalIndication provides NoIndication,
                LocalRippleConfiguration provides null,
                content = content,
            )
        }
    }
}

/** Indication that draws nothing: clicks keep working, with no visual feedback. */
private object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        object : Modifier.Node() {}

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = System.identityHashCode(this)
}

/** Access point for Quiet Paper tokens: `EchoPodTheme.colors.brand`, `EchoPodTheme.typography.bodyMedium`. */
object EchoPodTheme {
    val colors: EchoPodColors
        @Composable
        @ReadOnlyComposable
        get() = LocalEchoPodColors.current

    val typography: EchoPodTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalEchoPodTypography.current
}
