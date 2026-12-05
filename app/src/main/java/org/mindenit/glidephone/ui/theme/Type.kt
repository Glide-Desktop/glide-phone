package org.mindenit.glidephone.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import org.mindenit.glidephone.R
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

// Bundled variable fonts (OFL, licenses in assets/licenses). Each weight the UI uses is an
// instance of the wght axis; before Android 8 the regular instance stands in for all of them.
// The short Font(res, weight) overload sets no axes, so the weight is passed explicitly.
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun instance(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

private val usedWeights = listOf(400, 500, 540, 560, 600, 630, 640, 650, 680, 700)

/** Inter, the Meridian UI face. */
val InterFamily = FontFamily(usedWeights.map { instance(R.font.inter, it) })

/** JetBrains Mono for codes, numbers and keys. */
val MonoFamily = FontFamily(listOf(400, 500, 600).map { instance(R.font.jetbrains_mono, it) })

// Meridian phone scale (phone.css).
private fun style(size: Double, line: Double, weight: Int, tracking: Double = -0.006) = TextStyle(
    fontFamily = InterFamily, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), letterSpacing = tracking.em
)

val Typography = Typography(
    displaySmall = style(34.0, 40.0, 680, -0.03),       // t-display
    headlineLarge = style(26.0, 33.0, 650, -0.024),     // T1: screen titles
    headlineMedium = style(26.0, 33.0, 650, -0.024),
    headlineSmall = style(19.0, 26.0, 630, -0.017),     // T2
    titleLarge = style(19.0, 26.0, 630, -0.017),
    titleMedium = style(15.0, 22.0, 560, -0.006),       // row title
    titleSmall = style(15.0, 22.0, 630, -0.006),        // section header
    bodyLarge = style(15.0, 22.0, 400),                 // lead / body
    bodyMedium = style(13.0, 18.0, 400, 0.0),           // row subtitle
    bodySmall = style(12.5, 17.0, 400, 0.0),            // cap
    labelLarge = style(15.0, 20.0, 560),                // buttons
    labelMedium = style(12.0, 16.0, 540, 0.0),          // navigation labels
    labelSmall = style(11.0, 14.0, 640, 0.075),         // MICRO group labels
)
