# Kanapé

Ton lecteur IPTV perso, façon Netflix, pour téléphone et Fire TV.

## Avec Claude Code
1. Dézippe ce dossier sur ton ordinateur.
2. Ouvre un terminal dans le dossier `Kanape` et lance `claude`.
3. Colle le message qui se trouve dans `PROMPT_CLAUDE_CODE.txt`.

Claude Code compile l'APK, corrige les erreurs et peut l'installer directement sur ton téléphone (USB) ou ta Fire TV (Wi-Fi).
Ensuite, demande-lui les améliorations du plan une par une (« passe à l'étape 2, point 1 »).

## Installer sur la Fire TV
- Vérifie d'abord : Paramètres > Ma Fire TV > À propos. Il faut **Fire OS** (les modèles récents sous Vega OS refusent les APK).
- Le plus simple : laisse Claude Code faire (il te guidera pour activer le « Débogage ADB »).
- Sans ordinateur : installe l'app « Downloader » sur la Fire TV et ouvre le lien de ton APK (par exemple un lien Google Drive).

## La télécommande Fire TV en direct
| Touche | Action |
|---|---|
| ▲ / ▼ | Chaîne suivante / précédente |
| OK | Liste des chaînes |
| ◀ | Revenir à la chaîne d'avant |
| ▶ | Infos de la chaîne |
| ≡ | Format d'image |
| ⏯ | Pause |
| Retour | Fermer la liste / quitter |

## Plan B sans rien installer : GitHub
Mets le dossier dans un dépôt GitHub privé : l'onglet « Actions » compile l'APK tout seul (dans « Artifacts »).
