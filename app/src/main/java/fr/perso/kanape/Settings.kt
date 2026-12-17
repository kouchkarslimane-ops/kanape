package fr.perso.kanape

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- Avatar

@Composable
fun ProfileAvatar(p: Profile, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.12f))
            .background(Color(PROFILE_COLORS[p.color % PROFILE_COLORS.size])),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            p.name.trim().take(1).uppercase(), color = Color.White, fontFamily = Brand,
            fontSize = (size.value * 0.5f).sp,
        )
    }
}

// ---------------------------------------------------------------- « Qui regarde ? »

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfilePicker(vm: AppViewModel) {
    val tv = LocalIsTv.current
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(150); runCatching { first.requestFocus() } }
    Column(
        Modifier.fillMaxSize().background(Night).systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Lockup(if (tv) 44.dp else 36.dp)
        Spacer(Modifier.height(if (tv) 48.dp else 36.dp))
        Text("Qui regarde ?", color = Color.White, fontSize = if (tv) 44.sp else 30.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(32.dp))
        val avatar = if (tv) 140.dp else 96.dp
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(if (tv) 32.dp else 20.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            vm.profiles.forEachIndexed { i, p ->
                Column(
                    Modifier.width(avatar + 16.dp)
                        .then(if (i == 0) Modifier.focusRequester(first) else Modifier)
                        .focusGlow(RoundedCornerShape(10.dp), 1.08f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { vm.chooseProfile(p.id) }
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ProfileAvatar(p, avatar)
                    Spacer(Modifier.height(10.dp))
                    Text(p.name, color = Color(0xFFB3B3B3), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
            Column(
                Modifier.width(avatar + 16.dp)
                    .focusGlow(RoundedCornerShape(10.dp), 1.08f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { vm.startAddAccount() }
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(avatar).clip(RoundedCornerShape(avatar * 0.12f)).background(Color(0xFF232323)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Add, null, tint = Color(0xFFB3B3B3), modifier = Modifier.size(avatar * 0.45f))
                }
                Spacer(Modifier.height(10.dp))
                Text("Ajouter", color = Color(0xFFB3B3B3))
            }
        }
    }
}

// ---------------------------------------------------------------- Réglages

private data class Choice<T>(val title: String, val options: List<Pair<T, String>>, val current: T, val onPick: (T) -> Unit)

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val tv = LocalIsTv.current
    val s = vm.settings
    var choice by remember { mutableStateOf<Choice<*>?>(null) }
    var renaming by remember { mutableStateOf<Profile?>(null) }
    var deleting by remember { mutableStateOf<Profile?>(null) }
    // Code parental : "create" = créer/modifier, "unlock" = déverrouiller les contenus adultes
    var pinMode by remember { mutableStateOf<String?>(null) }
    val info = vm.accountInfo
    val lib = vm.library

    val subtitleOptions = listOf("off" to "Désactivés") + LANGUAGES
    val formats = listOf(0 to "Adapter à l'écran", 1 to "Remplir (rogne les bords)", 2 to "Étirer")

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = hPad(), end = hPad(), top = if (tv) 36.dp else 76.dp, bottom = 40.dp),
    ) {
        item {
            Text("Réglages", color = Color.White, fontSize = if (tv) 36.sp else 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
        }

        if (info != null) {
            item { SectionTitle("Mon abonnement") }
            item {
                val now = System.currentTimeMillis()
                SettingRow("Statut", buildString {
                    append(if (info.status.equals("Active", true) || info.status.isBlank()) "Actif" else info.status)
                    if (info.trial) append(" · période d'essai")
                }, onClick = {})
                SettingRow("Expiration", info.expires?.let { exp ->
                    val days = ((exp - now) / 86_400_000L).toInt()
                    val date = java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale.FRENCH).format(java.util.Date(exp))
                    when {
                        days < 0 -> "Expiré le $date"
                        days == 0 -> "Expire aujourd'hui ($date)"
                        else -> "$date · dans $days jour${if (days > 1) "s" else ""}"
                    }
                } ?: "Illimité", trailing = {
                    val exp = info.expires
                    if (exp != null && exp - now < 7 * 86_400_000L) Text("Bientôt", color = Accent, fontWeight = FontWeight.Bold)
                }, onClick = {})
                if (info.maxConnections > 0) {
                    SettingRow(
                        "Écrans",
                        "${info.activeConnections} utilisé${if (info.activeConnections > 1) "s" else ""} sur ${info.maxConnections} autorisé${if (info.maxConnections > 1) "s" else ""}",
                        onClick = {},
                    )
                }
                info.created?.let {
                    SettingRow("Abonné depuis", java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale.FRENCH).format(java.util.Date(it)), onClick = {})
                }
            }
        }

        item { SectionTitle("Comptes") }
        items(vm.profiles, key = { it.id }) { p ->
            val active = p.id == vm.activeId
            SettingRow(
                title = p.name,
                value = when (val a = p.account) {
                    is Account.Xtream -> a.server.removePrefix("http://").removePrefix("https://") + " · " + a.user
                    is Account.M3u -> "Playlist M3U"
                },
                leading = { ProfileAvatar(p, 40.dp) },
                trailing = { if (active) Text("Actif", color = Accent, fontWeight = FontWeight.Bold) },
                onClick = { if (!active) vm.chooseProfile(p.id) else renaming = p },
            )
            Row(Modifier.padding(start = 56.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!active) SmallAction("Utiliser") { vm.chooseProfile(p.id) }
                SmallAction("Renommer") { renaming = p }
                SmallAction("Supprimer") { deleting = p }
            }
        }
        item {
            SettingRow(
                title = "Ajouter un compte", value = "Xtream Codes ou playlist M3U",
                leading = { Box(Modifier.size(40.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF2F2F2F)), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Add, null, tint = Color.White) } },
                onClick = { vm.startAddAccount() },
            )
            if (vm.profiles.size > 1) SettingRow("Changer de profil", "Retour à l'écran « Qui regarde ? »", onClick = { vm.switchProfile() })
        }

        item { SectionTitle("Lecture") }
        item {
            SettingRow("Qualité vidéo", s.quality.label, onClick = {
                choice = Choice("Qualité vidéo", Quality.entries.map { it to it.label }, s.quality) { q -> vm.updateSettings { it.copy(quality = q) } }
            })
            Note("Si ta chaîne ou ton film existe en plusieurs qualités, Kanapé prend la meilleure sans dépasser ce choix. Beaucoup de flux IPTV n'ont qu'une seule qualité.")
            SettingRow("Langue des sous-titres", subtitleOptions.first { it.first == s.subtitles }.second, onClick = {
                choice = Choice("Langue des sous-titres", subtitleOptions, s.subtitles) { v -> vm.updateSettings { it.copy(subtitles = v) } }
            })
            SettingRow("Langue audio préférée", languageName(s.audio), onClick = {
                choice = Choice("Langue audio préférée", LANGUAGES, s.audio) { v -> vm.updateSettings { it.copy(audio = v) } }
            })
            SettingRow("Format d'image par défaut", formats[s.format.coerceIn(0, 2)].second, onClick = {
                choice = Choice("Format d'image", formats, s.format) { v -> vm.updateSettings { it.copy(format = v) } }
            })
            ToggleRow("Épisode suivant automatique", s.autoNext) { v -> vm.updateSettings { it.copy(autoNext = v) } }
        }

        item { SectionTitle("Contrôle parental") }
        item {
            SettingRow(
                "Code parental",
                if (s.pin.isBlank()) "Aucun code : crée-en un pour protéger les contenus adultes" else "Code à 4 chiffres enregistré · modifier",
                onClick = { pinMode = "create" },
            )
            SettingRow(
                "Contenus adultes",
                when {
                    vm.adultUnlocked -> "Visibles jusqu'à la fermeture de l'app · masquer"
                    vm.hiddenAdult > 0 -> "Masqués (${vm.hiddenAdult}) · afficher avec le code"
                    else -> "Masqués · aucun contenu adulte détecté"
                },
                onClick = {
                    when {
                        vm.adultUnlocked -> vm.lockAdult()
                        s.pin.isBlank() -> pinMode = "createUnlock"
                        else -> pinMode = "unlock"
                    }
                },
            )
            Note("Les contenus marqués adultes par ton fournisseur, ou rangés dans une catégorie « Adultes », « XXX », « +18 »…, sont masqués partout.")
        }

        item { SectionTitle("Télécommande") }
        item {
            SettingRow("Sens du zapping", if (s.upIsNext) "▲ = chaîne suivante" else "▲ = chaîne précédente", onClick = {
                choice = Choice("Touche ▲ pendant le direct", listOf(true to "Chaîne suivante (comme une TV)", false to "Chaîne précédente (comme une liste)"), s.upIsNext) { v ->
                    vm.updateSettings { it.copy(upIsNext = v) }
                }
            })
        }

        item { SectionTitle("Affichage") }
        item {
            ToggleRow("Logo animé à l'ouverture", s.splash) { v -> vm.updateSettings { it.copy(splash = v) } }
        }

        item { SectionTitle("Diagnostic du compte") }
        item {
            if (lib == null) {
                SettingRow("Diagnostic", "Disponible une fois ta liste chargée", onClick = {})
            } else {
                val epgSample = rememberEpg(lib.live.firstOrNull()?.id?.takeIf { Epg.available })
                val replay = lib.live.filter { it.archiveDays > 0 }
                info?.let {
                    SettingRow("Serveur", it.serverUrl.ifBlank { "—" } + (it.timezone?.let { tz -> " · fuseau $tz" } ?: ""), onClick = {})
                    SettingRow("Formats de flux autorisés",
                        if (it.formats.isEmpty()) "Non précisé (Kanapé utilise ${XtreamApi.liveExt})" else it.formats.joinToString(", ") + " · Kanapé utilise ${XtreamApi.liveExt}",
                        onClick = {})
                }
                SettingRow("Chaînes", buildString {
                    append("${lib.live.size} chaînes")
                    if (lib.live.any { it.num > 0 }) append(" · numérotées")
                }, onClick = {})
                SettingRow("Replay", if (replay.isEmpty()) "Aucune chaîne avec replay" else
                    "${replay.size} chaîne${if (replay.size > 1) "s" else ""} · jusqu'à ${replay.maxOf { it.archiveDays }} jours en arrière", onClick = {})
                SettingRow("Programme TV", when {
                    !Epg.available -> "Indisponible (playlist M3U)"
                    epgSample.isNotEmpty() -> "Fourni par le serveur"
                    else -> "Vérification… ou non fourni pour la 1re chaîne"
                }, onClick = {})
                if (lib.radios.isNotEmpty()) SettingRow("Radios", "${lib.radios.size} stations", onClick = {})
                SettingRow("Films", "${lib.movies.size} films · ${lib.movies.count { it.rating > 0 }} avec note · ${lib.movies.count { it.added > 0 }} avec date d'ajout", onClick = {})
                SettingRow("Séries", "${lib.series.size} séries · ${lib.series.count { it.added > 0 }} avec date de mise à jour", onClick = {})
                SettingRow("Contenus adultes", if (vm.adultUnlocked) "Affichés" else "${vm.hiddenAdult} masqués", onClick = {})
            }
        }

        item { SectionTitle("À propos") }
        item {
            SettingRow("Kanapé", "Version 1.4.1 · lecteur personnel · aucune publicité, aucun suivi", onClick = {})
            SettingRow("Actualiser ma liste", "Recharger les chaînes, films et séries", onClick = { vm.reload() })
        }
    }

    // ---- Fenêtres
    choice?.let { c ->
        @Suppress("UNCHECKED_CAST")
        val cc = c as Choice<Any?>
        ChoiceDialog(cc.title, cc.options, cc.current, onPick = { cc.onPick(it); choice = null }, onDismiss = { choice = null })
    }
    renaming?.let { p ->
        var text by remember(p.id) { mutableStateOf(p.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            containerColor = Color(0xFF232323),
            title = { Text("Renommer le compte", color = Color.White) },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.renameProfile(p.id, text); renaming = null }) { Text("Enregistrer", color = Color.White) } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Annuler", color = Muted) } },
        )
    }
    pinMode?.let { mode ->
        PinDialog(
            title = if (mode == "unlock") "Code parental" else "Choisis un code parental à 4 chiffres",
            onDone = { code ->
                if (mode != "unlock") {
                    vm.setPin(code)
                    // Code créé depuis « Contenus adultes » : on les affiche tout de suite
                    if (mode == "createUnlock") vm.unlockAdult(code)
                    pinMode = null; true
                } else {
                    val ok = vm.unlockAdult(code)
                    if (ok) pinMode = null
                    ok
                }
            },
            onDismiss = { pinMode = null },
        )
    }
    deleting?.let { p ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = Color(0xFF232323),
            title = { Text("Supprimer « ${p.name} » ?", color = Color.White) },
            text = { Text("Le compte, ses favoris et son historique seront retirés de cet appareil. Ton abonnement n'est pas touché.", color = Color(0xFFB3B3B3)) },
            confirmButton = { TextButton(onClick = { vm.deleteProfile(p.id); deleting = null }) { Text("Supprimer", color = Accent) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Annuler", color = Color.White) } },
        )
    }
}

@Composable
private fun SectionTitle(t: String) {
    Text(
        t, color = Muted, fontWeight = FontWeight.Bold, fontSize = 15.sp,
        modifier = Modifier.padding(top = 26.dp, bottom = 6.dp),
    )
}

@Composable
private fun Note(t: String) {
    Text(t, color = Color(0xFF6F6F6F), fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp).widthIn(max = 640.dp))
}

@Composable
private fun SettingRow(
    title: String,
    value: String,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().widthIn(max = 760.dp).padding(vertical = 3.dp)
            .focusGlow(RoundedCornerShape(8.dp), 1.02f)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1C1C1C))
            .clickable(onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Medium)
            Text(value, color = Color(0xFFB3B3B3), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) trailing() else Text("›", color = Muted, fontSize = 24.sp)
    }
}

@Composable
private fun ToggleRow(title: String, on: Boolean, onChange: (Boolean) -> Unit) {
    SettingRow(title, if (on) "Activé" else "Désactivé", trailing = {
        Switch(
            checked = on, onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = Accent, checkedThumbColor = Color.White),
        )
    }, onClick = { onChange(!on) })
}

@Composable
private fun SmallAction(label: String, onClick: () -> Unit) {
    Text(
        label, color = Color(0xFFD0D0D0), fontSize = 14.sp,
        modifier = Modifier.focusGlow(RoundedCornerShape(50), 1.06f)
            .clip(RoundedCornerShape(50)).background(Color(0xFF2A2A2A))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
private fun <T> ChoiceDialog(title: String, options: List<Pair<T, String>>, current: T, onPick: (T) -> Unit, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(120); runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF232323),
        title = { Text(title, color = Color.White) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                options.forEach { (value, label) ->
                    val sel = value == current
                    Row(
                        Modifier.fillMaxWidth()
                            .then(if (sel) Modifier.focusRequester(focus) else Modifier)
                            .focusGlow(RoundedCornerShape(6.dp), 1.02f)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onPick(value) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(30.dp)) { if (sel) Icon(Icons.Filled.Check, null, tint = Accent) }
                        Text(label, color = if (sel) Color.White else Color(0xFFCFCFCF), fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer", color = Color.White) } },
    )
}


/**
 * Saisie d'un code à 4 chiffres avec un pavé numérique utilisable à la télécommande.
 * [onDone] renvoie faux si le code est refusé (le pavé se vide et affiche « Code incorrect »).
 */
@Composable
fun PinDialog(title: String, onDone: (String) -> Boolean, onDismiss: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(120); runCatching { first.requestFocus() } }
    fun press(k: String) {
        wrong = false
        when (k) {
            "⌫" -> code = code.dropLast(1)
            "OK" -> if (code.length == 4) { if (!onDone(code)) { wrong = true; code = "" } }
            else -> if (code.length < 4) {
                code += k
                if (code.length == 4 && !onDone(code)) { wrong = true; code = "" }
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF232323),
        title = { Text(title, color = Color.White) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(4) { i ->
                        Box(Modifier.size(18.dp).clip(RoundedCornerShape(50)).background(if (i < code.length) Color.White else Color(0xFF555555)))
                    }
                }
                Text(if (wrong) "Code incorrect" else " ", color = Accent, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
                listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "OK")).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 5.dp)) {
                        row.forEach { k ->
                            Box(
                                Modifier.size(width = 64.dp, height = 52.dp)
                                    .then(if (k == "1") Modifier.focusRequester(first) else Modifier)
                                    .focusGlow(RoundedCornerShape(8.dp), 1.08f)
                                    .clip(RoundedCornerShape(8.dp)).background(Color(0xFF333333))
                                    .clickable { press(k) },
                                contentAlignment = Alignment.Center,
                            ) { Text(k, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Annuler", color = Color.White) } },
    )
}
