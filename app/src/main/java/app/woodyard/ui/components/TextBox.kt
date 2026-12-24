package app.woodyard.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.insert
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import app.woodyard.ui.form.LocalImeDone
import app.woodyard.ui.theme.Wy

/**
 * The one text editor under every box: [TextInput], [SearchBar] and [BigAmountInput] only draw around it.
 * Screens keep giving a plain value and [onChange]; the cursor and the keyboard's own state stay in here.
 * [input] drops letters that do not belong, [output] only changes how the text looks.
 * [secret]: null = ordinary text, true = a hidden password, false = a password being shown.
 * [next]: the keyboard's Next jumps to the next box and, after the last one, submits the form ([LocalImeDone]).
 */
@Composable
internal fun TextBox(
    value: String,
    onChange: (String) -> Unit,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    next: Boolean = true,
    source: MutableInteractionSource? = null,
    input: InputTransformation? = null,
    output: OutputTransformation? = null,
    secret: Boolean? = null,
    decoration: @Composable (text: @Composable () -> Unit) -> Unit,
) {
    if (Diag.oldText) {
        BasicTextField(
            value, onChange, modifier, textStyle = textStyle, keyboardOptions = keyboard, singleLine = true, interactionSource = source ?: remember { MutableInteractionSource() },
            visualTransformation = if (secret == true) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            cursorBrush = SolidColor(Wy.Primary), decorationBox = decoration,
        )
        return
    }
    val editor = remember { Editor(value) }
    // Runs right after drawing, on the same thread as typing, so an older value never lands over newer letters.
    SideEffect { editor.onChange = onChange; editor.show(value) }
    LaunchedEffect(editor) { snapshotFlow { editor.state.text.toString() }.collect { editor.send() } }
    val focus = LocalFocusManager.current
    val done = LocalImeDone.current
    val onKeyboard = if (!next) null else KeyboardActionHandler {
        editor.send()
        if (!focus.moveFocus(FocusDirection.Next)) {
            focus.clearFocus()
            done?.invoke()
        }
    }
    val decorator = TextFieldDecorator { decoration(it) }
    val cursor = SolidColor(Wy.Primary)
    if (secret == null) BasicTextField(
        editor.state, modifier, inputTransformation = input, textStyle = textStyle, keyboardOptions = keyboard, onKeyboardAction = onKeyboard,
        lineLimits = TextFieldLineLimits.SingleLine, interactionSource = source, cursorBrush = cursor, outputTransformation = output, decorator = decorator,
    ) else BasicSecureTextField(
        editor.state, modifier, inputTransformation = input, textStyle = textStyle, keyboardOptions = keyboard, onKeyboardAction = onKeyboard,
        interactionSource = source, cursorBrush = cursor, decorator = decorator,
        textObfuscationMode = if (secret) TextObfuscationMode.Hidden else TextObfuscationMode.Visible,
    )
}

/** Keeps the editing state and the screen's value the same. [known] is the last text both of them had. */
private class Editor(private var known: String) {
    val state = TextFieldState(known)
    var onChange: (String) -> Unit = {}

    /** Typed here: tell the screen. */
    fun send() {
        val typed = state.text.toString()
        if (typed != known) { known = typed; onChange(typed) }
    }

    /** Changed by the screen (a usual rate filled in, a form cleared): show it. */
    fun show(value: String) {
        if (value != known) { known = value; state.setTextAndPlaceCursorAtEnd(value) }
    }
}

/** Keeps only the letters that [allowed] accepts, and at most [max] of them. The cursor stays where it is. */
internal class Only(private val max: Int = Int.MAX_VALUE, private val allowed: (Char) -> Boolean) : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        for (i in length - 1 downTo 0) if (!allowed(charAt(i))) delete(i, i + 1)
        if (length > max) delete(max, length)
    }
}

/** Whole rupees: digits only, 12 at most. */
internal val Rupees = Only(12, Char::isDigit)

/** A weight: digits and a point. */
internal val Decimals = Only { it.isDigit() || it == '.' }

/** Shows 18000 as 18,000 while typing; the value stays plain digits. */
internal val Thousands = OutputTransformation {
    var at = length - 3
    while (at > 0) { insert(at, ","); at -= 3 }
}
