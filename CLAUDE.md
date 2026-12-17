# Kanapé : instructions pour Claude Code

Lecteur IPTV Android **pour téléphone et Fire TV**, usage personnel.
Kotlin, Jetpack Compose, Media3/ExoPlayer. Package `fr.perso.kanape`. Interface en français.
Le code a été écrit sans pouvoir être compilé : **commencer par le compiler et corriger les erreurs.**

## Étape 1 : compiler l'APK
1. JDK 17 ou plus (`java -version`). Celui d'Android Studio convient.
2. SDK Android : chercher `ANDROID_HOME` / `ANDROID_SDK_ROOT` ou les emplacements par défaut
   (Windows `%LOCALAPPDATA%\Android\Sdk`, macOS `~/Library/Android/sdk`, Linux `~/Android/Sdk`).
   S'il manque : proposer Android Studio (le plus simple) ou les command-line tools +
   `sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"` et `sdkmanager --licenses`.
   Écrire `local.properties` avec `sdk.dir=...`.
3. `./gradlew assembleDebug` (Windows : `gradlew.bat assembleDebug`).
4. Corriger les erreurs **sans changer l'architecture ni l'ergonomie** (imports, versions, API Compose/Media3).
5. Installation :
   - Téléphone en USB : `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
   - **Fire TV par le Wi-Fi** : sur la Fire TV, Paramètres > Ma Fire TV > Options pour les développeurs >
     activer « Débogage ADB » ; noter l'adresse IP (Paramètres > Ma Fire TV > À propos > Réseau) ; puis
     `adb connect <IP>:5555`, accepter sur la TV, et `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
     (Si « Options pour les développeurs » est caché : Paramètres > Ma Fire TV > À propos, cliquer 7 fois sur le nom de l'appareil.)
   - Attention : les Fire TV sous **Vega OS** (Fire TV Stick 4K Select, Fire TV Stick HD 2026) n'acceptent pas les APK.
     Vérifier dans Paramètres > Ma Fire TV > À propos que le système est « Fire OS ».

**S'arrêter là et faire tester l'utilisateur (téléphone ET Fire TV) avant l'étape 2.**

## Ergonomie (à respecter)
- **Inspirée de Netflix** : grande affiche en haut (Lecture / Ma liste / Plus d'infos), rangées horizontales
  par catégorie, « Continuer à regarder » avec barre de progression, page de détail avec synopsis et épisodes.
- **Téléphone** : barre de navigation en bas, barre du haut transparente.
- **Fire TV** : menu latéral à gauche, tout se pilote à la télécommande, l'élément sélectionné grossit et s'entoure de blanc
  (`Modifier.focusGlow()`, à placer avant `clickable`). Le premier bouton utile reçoit le focus à l'ouverture d'un écran.
- **Zapping Fire TV** (direct) : ▲▼ chaîne suivante/précédente (constante `UP_IS_NEXT_CHANNEL`), OK = mini-guide des chaînes,
  ◀ = chaîne précédente (rappel), ▶ = bandeau d'infos, ≡ = format d'image, ⏯ pause, Retour = ferme puis quitte.
  Le zapping boucle sur la liste de la catégorie d'où on a lancé la chaîne.
- **Zapping téléphone** : glisser ↑↓, toucher pour le bandeau, bouton liste en haut.
- **Films/épisodes à la télécommande** : ◀▶ = ±10 s quand les commandes sont masquées, ⏪⏩ = ±10 s, Retour masque puis quitte.

## Version 1.1
- Logo : canapé rouge avec le triangle « lecture » creusé dans le dossier (`logo_mark.xml`), logotype en police Anton (`res/font/anton.ttf`, licence SIL OFL).
- Palette Netflix : rouge `#E50914`, fond `#141414`, panneaux `#181818`, boutons secondaires gris translucide.
- Plusieurs comptes (profils) : écran « Qui regarde ? », favoris et historique propres à chaque compte (`Settings.kt`).
- Réglages : qualité max (Auto, 4K, 1080p, 720p, 480p, 360p), langue des sous-titres, langue audio, format d'image, épisode suivant auto, sens du zapping, logo animé.
- Lecteur : touche ≡ = panneau Audio / Sous-titres / Qualité / Image (pistes réelles du flux), badge de qualité dans le bandeau.
- Fiches : bande-annonce (YouTube, ou recherche YouTube si le fournisseur n'en donne pas), distribution, réalisation, genres, titres similaires.

## Version 1.2
- Saisie Fire TV : `FormField` (Fields.kt) — case survolable, clavier seulement sur OK.
- Connexion : d'abord comme la v1.0 (agent VLC), réessais sur 5xx, autres agents/ports seulement en secours (`XtreamApi.connect`).
- Photos d'acteurs via Wikipédia (`ActorPhotos.kt`), images via le client réseau de l'app (`KanapeApp`).
- Bandes-annonces lues dans l'app (`TrailerActivity`, lecteur YouTube intégré) ; si le fournisseur n'en donne pas, recherche YouTube automatique (`TrailerFinder`).
- Titres nettoyés des étiquettes du fournisseur (`cleanTitle`).
- Programme TV (`Epg.kt`, `Guide.kt`) : émission en cours sous chaque chaîne, encadré descriptif dans Direct (TV), bandeau du lecteur avec en ce moment / descriptif / ensuite, grille « Programme TV » dans le menu.

## Version 1.3
- Tous les champs Xtream exploités : abonnement (expiration, écrans, essai), formats autorisés (ts/m3u8 auto), fuseau du serveur,
  date d'ajout (rangées « Nouveautés », rubans « Nouveau / Nouvel épisode »), note (« Les mieux notés »), numéros officiels de chaînes,
  contenus adultes (masqués, code parental), radios (catégorie « Radios », logo en grand dans le lecteur), badges techniques 4K/HDR/HEVC/5.1/Dolby,
  âge conseillé, pays, résumé/durée des épisodes, résumé des saisons.
- Replay (`fullEpg`, `replayUrl`, `Entry.canReplay`) depuis la grille Programme TV, remontée jusqu'à 7 jours.
- Réglages : Mon abonnement, Contrôle parental (`PinDialog`), Diagnostic du compte. Alerte d'expiration sur l'accueil (7 jours).
- Lecteur : saisie d'un numéro de chaîne (touches chiffres), bascule sur la liste complète si besoin.

## Déjà en place
Connexion Xtream/M3U mémorisée ; Accueil / Direct / Films / Séries / Ma liste / Recherche ; page de détail (fiche via
`get_vod_info` / `get_series_info`) ; lecteur avec qualité max par défaut, tampon élargi, reconnexion automatique (5 essais),
reprise des films/épisodes, épisode suivant automatique, sous-titres et pistes audio, messages d'erreur clairs.

## Étape 2 : plan (une fonction à la fois, compiler et faire tester entre chaque)
Issu de l'étude des concurrents (voir `ANALYSE.md`).
1. **Démarrage instantané** : bibliothèque en cache sur le disque (JSON dans `filesDir`), affichée tout de suite, rafraîchie en arrière-plan.
2. **Configurer la Fire TV depuis le téléphone** : taper un mot de passe à la télécommande est pénible. Solution simple et locale :
   la TV affiche un QR code + une adresse (petit serveur HTTP local, ex. NanoHTTPD, sur le Wi-Fi), le téléphone ouvre la page
   et envoie serveur/identifiant/mot de passe. Aucun serveur extérieur, aucune adresse MAC.
3. **Sauvegarde / restauration** : exporter compte + favoris + positions dans un fichier, réimporter.
4. **Guide TV** : programme en cours et suivant dans le bandeau et le mini-guide (`get_short_epg&stream_id=X`), jamais bloquant.
5. **Replay** depuis le guide quand `tv_archive=1` (URL `/timeshift/{user}/{pass}/{durée}/{AAAA-MM-JJ:HH-MM}/{id}.ts`).
6. **Saisie du numéro de chaîne** au clavier ou sur télécommandes avec chiffres.
7. **Image dans l'image (PiP)** sur téléphone.
8. **Plusieurs playlists**, **masquer/réordonner** catégories et chaînes, **code parental**.
9. **Chromecast** depuis le téléphone.

## Règles (tirées des erreurs des concurrents)
- Jamais d'activation, de licence liée à l'adresse MAC, ni de compte en ligne : tout reste sur l'appareil.
- Jamais de publicité ni de pistage.
- Aucune action réseau sur le fil principal ; aucun écran figé pendant un chargement.
- Toute erreur dit **quoi faire** en français simple, avec « Réessayer ».
- Tout doit être utilisable **uniquement à la télécommande** sur Fire TV (aucun élément inaccessible au focus).
- Usage strictement personnel : l'app ne fournit aucun contenu.

## Architecture
- `Models.kt` modèles + `PlayQueue` · `Http.kt` OkHttp · `XtreamApi.kt` · `M3uParser.kt` · `Storage.kt` (compte, favoris, récents, positions)
- `AppViewModel.kt` état · `Ui.kt` thème, détection TV, `focusGlow`, cartes, rangées
- `Splash.kt` logo animé à l'ouverture (image `res/drawable-nodpi/logo_splash.webp`)
- `Settings.kt` profils (« Qui regarde ? »), avatars, écran Réglages
- `Login.kt` · `Home.kt` (accueil, menu, direct, ma liste, recherche) · `Detail.kt` (fiche film/série)
- `PlayerActivity.kt` lecteur + zapping télécommande

## Version 1.4 (façon Netflix, d'après la maquette « Kanapé façon Netflix »)
- Fire TV : `TvBrowse` (Browse.kt) pour Accueil, Films, Séries. En haut, grande affiche (Lecture / Plus d'infos / Ma liste) ;
  en descendant, le haut présente le titre sélectionné (`LocalSpotlight`) et les rangées restent en bas ; ▲ depuis la 1re rangée remonte.
- Rangée « Top 10 » avec grands chiffres en contour (`Top10Rail`). Boutons Netflix (`NfButton`, `NfRoundButton`) : gris, blanc au focus.
- Titres en police Anton majuscules (affiche, fiche). Téléphone : affiche arrondie centrée (`PhoneHero`) et filtres Séries / Films / Direct.
- Lecteur direct : numéro dans une vignette et étiquette « EN DIRECT ».

## Version 1.5
- Direct : écran « Organiser » (`Organize.kt`) pour ranger catégories et chaînes. Télécommande : OK prend, ▲▼ déplace, OK pose.
  Téléphone : flèches ▲▼. Ordre par compte (`Storage.order`, `vm.ordered` / `moveInOrder`), utilisé aussi pour le zapping.
- Chargement du catalogue au fil de l'eau (`XtreamApi.streamEntries`, JsonReader) ; lecteur : tampon plafonné en mémoire, 8K détecté.
