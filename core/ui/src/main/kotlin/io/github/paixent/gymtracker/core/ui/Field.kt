package io.github.paixent.gymtracker.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.drop

/**
 * Eingabefeld. [onChange] kommt bei jedem Zeichen, damit nichts verloren geht.
 *
 * Den Text hält das Feld selbst: Käme [value] erst nach dem Speichern zurück, spränge sonst beim schnellen Tippen der
 * Cursor. Änderungen von außen übernimmt es nur, solange man nicht darin schreibt.
 */
@Composable
fun GymField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    maxLength: Int = 80,
    lines: Int = 1,
    showLabel: Boolean = true,
    onSheet: Boolean = false,
    keyboard: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (lines == 1) ImeAction.Done else ImeAction.Default),
    leading: (@Composable RowScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = Gym.colors
    val state = rememberTextFieldState(value)
    var focused by remember { mutableStateOf(false) }
    val change by rememberUpdatedState(onChange)
    LaunchedEffect(state) { snapshotFlow { state.text.toString() }.drop(1).collect { change(it) } }
    LaunchedEffect(value) { if ((!focused || value.isEmpty()) && value != state.text.toString()) state.setTextAndPlaceCursorAtEnd(value) }
    val focus = LocalFocusManager.current

    Column(modifier) {
        if (showLabel) Muted(label, Modifier.padding(bottom = 6.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .frame(if (onSheet) colors.onSheet else colors.surface, if (focused) colors.accentLine else colors.edgeStrong, width = if (focused) 2.dp else 1.dp)
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = if (lines == 1) Alignment.CenterVertically else Alignment.Top,
        ) {
            leading?.invoke(this)
            BasicTextField(
                state = state,
                modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label }
                    .heightIn(min = if (lines == 1) 46.dp else (24 * lines + 24).dp),
                inputTransformation = InputTransformation.maxLengthTrim(maxLength),
                textStyle = Gym.type.body.copy(color = colors.text),
                keyboardOptions = keyboard,
                onKeyboardAction = if (lines == 1) ({ focus.clearFocus() }) else null,
                lineLimits = if (lines == 1) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(maxHeightInLines = lines + 2),
                cursorBrush = SolidColor(colors.accentLine),
                decorator = { field ->
                    Box(Modifier.padding(vertical = if (lines == 1) 0.dp else 12.dp), contentAlignment = if (lines == 1) Alignment.CenterStart else Alignment.TopStart) {
                        if (state.text.isEmpty() && placeholder.isNotEmpty()) Muted(placeholder, style = Gym.type.body, maxLines = lines)
                        field()
                    }
                },
            )
            trailing?.invoke(this)
        }
    }
}
