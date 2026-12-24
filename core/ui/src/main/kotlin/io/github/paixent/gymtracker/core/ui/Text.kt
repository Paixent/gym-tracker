package io.github.paixent.gymtracker.core.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Gym.type.body,
    color: Color = Color.Unspecified,
    align: TextAlign = TextAlign.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
) {
    val ink = color.takeOrElse { LocalInk.current }
    BasicText(
        text = text,
        modifier = modifier,
        style = if (align == TextAlign.Unspecified) style else style.merge(textAlign = align),
        color = { ink },
        maxLines = maxLines,
        overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
    )
}

@Composable
fun Text(text: AnnotatedString, modifier: Modifier = Modifier, style: TextStyle = Gym.type.body, color: Color = Color.Unspecified) {
    val ink = color.takeOrElse { LocalInk.current }
    BasicText(text = text, modifier = modifier, style = style, color = { ink })
}

/** Eine Zeile, die kleiner wird, bis sie in die Breite passt. Für Zahlen, die nie abgeschnitten werden dürfen. */
@Composable
fun FittedText(text: String, modifier: Modifier = Modifier, style: TextStyle = Gym.type.number, color: Color = Color.Unspecified, align: TextAlign = TextAlign.Unspecified) {
    val ink = color.takeOrElse { LocalInk.current }
    BasicText(
        text = text,
        modifier = modifier,
        style = if (align == TextAlign.Unspecified) style else style.merge(textAlign = align),
        color = { ink },
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = style.fontSize, stepSize = 1.sp),
    )
}

/** Leiser Text in Grau, meist unter einem Titel. */
@Composable
fun Muted(text: String, modifier: Modifier = Modifier, style: TextStyle = Gym.type.small, align: TextAlign = TextAlign.Unspecified, maxLines: Int = Int.MAX_VALUE) =
    Text(text, modifier, style, Gym.colors.muted, align, maxLines)

/** Überschrift eines Abschnitts. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, Gym.type.section)
