package app.openrt.nativeapp.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import app.openrt.nativeapp.R

@OptIn(ExperimentalTextApi::class)
private fun lora(res: Int, weight: FontWeight, style: FontStyle = FontStyle.Normal) =
    Font(res, weight, style, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

/** Serifada usada em títulos e respostas; o restante da interface usa a fonte do sistema. */
internal val Serif = FontFamily(
    lora(R.font.lora, FontWeight.Normal),
    lora(R.font.lora, FontWeight.Medium),
    lora(R.font.lora, FontWeight.SemiBold),
    lora(R.font.lora, FontWeight.Bold),
    lora(R.font.lora_italic, FontWeight.Normal, FontStyle.Italic),
    lora(R.font.lora_italic, FontWeight.Bold, FontStyle.Italic)
)

private val Base = Typography()

internal val AppTypography = Base.copy(
    headlineLarge = Base.headlineLarge.copy(fontFamily = Serif),
    headlineMedium = Base.headlineMedium.copy(fontFamily = Serif),
    headlineSmall = Base.headlineSmall.copy(fontFamily = Serif),
    titleLarge = Base.titleLarge.copy(fontFamily = Serif)
)
