package fr.perso.kanape

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun LoginScreen(vm: AppViewModel) {
    val tv = LocalIsTv.current
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var server by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    val first = vm.profiles.isEmpty()

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .systemBarsPadding().imePadding().verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Spacer(Modifier.height(if (tv) 8.dp else 32.dp))
            Lockup(52.dp)
            Text(
                if (first) "Installe-toi, on s'occupe du reste." else "Ajouter un compte",
                color = if (first) MaterialTheme.colorScheme.onSurfaceVariant else Color.White,
                style = if (first) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.headlineSmall,
                fontWeight = if (first) FontWeight.Normal else FontWeight.Bold,
            )
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Nom du compte (ex : Maison, Sport, Papa)") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("Xtream Codes") })
                FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("Playlist M3U") })
            }
            if (mode == 0) {
                OutlinedTextField(
                    value = server, onValueChange = { server = it },
                    label = { Text("Serveur (ex : http://monserveur.com:8080)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(
                    value = user, onValueChange = { user = it }, label = { Text("Identifiant") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = pass, onValueChange = { pass = it }, label = { Text("Mot de passe") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            } else {
                OutlinedTextField(
                    value = url, onValueChange = { url = it }, label = { Text("Adresse de la playlist M3U") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
            vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = {
                    vm.addAccount(
                        name.trim(),
                        if (mode == 0) Account.Xtream(server.trim(), user.trim(), pass)
                        else Account.M3u(url.trim()),
                    )
                },
                enabled = !vm.loading,
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).focusGlow(RoundedCornerShape(6.dp), 1.03f),
            ) {
                if (vm.loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Color.White)
                else Text(if (first) "Se connecter" else "Ajouter ce compte", fontWeight = FontWeight.Bold)
            }
            if (!first) {
                TextButton(
                    onClick = { vm.cancelAddAccount() },
                    modifier = Modifier.fillMaxWidth().focusGlow(RoundedCornerShape(6.dp), 1.03f),
                ) { Text("Annuler", color = Color.White) }
            }
            Text(
                if (tv) "Avec la télécommande : sélectionne un champ puis appuie sur OK pour ouvrir le clavier."
                else "Le premier chargement peut prendre un moment si ta liste est grande.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
