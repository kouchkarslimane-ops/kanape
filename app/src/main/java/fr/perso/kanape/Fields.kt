package fr.perso.kanape

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Champ de saisie adapté à la télécommande.
 *
 * Sur téléphone : champ classique.
 * Sur Fire TV : une case que l'on peut survoler librement avec ▲▼ ; OK ouvre le clavier ;
 * « Suivant » ou « OK » sur le clavier le referme et revient sur le formulaire
 * (« Suivant » passe aussi à la case du dessous).
 */
@Composable
fun FormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    last: Boolean = false,
    placeholder: String = "Appuie sur OK pour saisir",
) {
    val tv = LocalIsTv.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val imeAction = if (last) ImeAction.Done else ImeAction.Next
    val type = if (password) KeyboardType.Password else keyboardType

    if (!tv) {
        OutlinedTextField(
            value = value, onValueChange = onValueChange, label = { Text(label) },
            singleLine = true, modifier = modifier.fillMaxWidth(),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = imeAction),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                onDone = { keyboard?.hide() },
            ),
        )
        return
    }

    var editing by remember { mutableStateOf(false) }
    var moveNext by remember { mutableStateOf(false) }
    var returnFocus by remember { mutableStateOf(false) }
    val boxFocus = remember { FocusRequester() }
    val fieldFocus = remember { FocusRequester() }
    var fieldHadFocus by remember { mutableStateOf(false) }

    fun finish(next: Boolean) {
        keyboard?.hide()
        moveNext = next
        returnFocus = true
        editing = false
    }

    if (editing) {
        OutlinedTextField(
            value = value, onValueChange = onValueChange, label = { Text(label) },
            singleLine = true,
            modifier = modifier.fillMaxWidth()
                .focusRequester(fieldFocus)
                .onFocusChanged {
                    // Si on quitte le champ avec les flèches (après Retour sur le clavier), on revient en mode case.
                    if (it.isFocused) fieldHadFocus = true
                    else if (fieldHadFocus) { fieldHadFocus = false; editing = false }
                },
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = imeAction),
            keyboardActions = KeyboardActions(onNext = { finish(true) }, onDone = { finish(false) }),
        )
        LaunchedEffect(Unit) {
            delay(60)
            runCatching { fieldFocus.requestFocus() }
            keyboard?.show()
        }
    } else {
        Column(
            modifier.fillMaxWidth()
                .focusRequester(boxFocus)
                .focusGlow(RoundedCornerShape(6.dp), 1.02f)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF1F1F1F))
                .border(1.dp, Color(0xFF4D4D4D), RoundedCornerShape(6.dp))
                .clickable { editing = true }
                .heightIn(min = 60.dp)
                .padding(horizontal = 16.dp, vertical = 9.dp),
        ) {
            Text(label, color = Color(0xFF9A9A9A), fontSize = 13.sp)
            Text(
                when {
                    value.isEmpty() -> placeholder
                    password -> "•".repeat(value.length.coerceAtMost(24))
                    else -> value
                },
                color = if (value.isEmpty()) Color(0xFF6F6F6F) else Color.White,
                fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        // Retour sur la case après la saisie, puis éventuellement case suivante
        LaunchedEffect(Unit) {
            if (returnFocus) {
                returnFocus = false
                delay(60)
                runCatching { boxFocus.requestFocus() }
                if (moveNext) {
                    moveNext = false
                    delay(30)
                    focusManager.moveFocus(FocusDirection.Down)
                }
            }
        }
    }
}
