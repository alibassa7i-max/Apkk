# MangaVoice AI — prototype Android 0.1

Application compagnon indépendante, non affiliée à Mihon. Android 11 ou supérieur. Aucun compte, aucune API distante, aucun catalogue de mangas. Utiliser des contenus auxquels vous avez légalement accès.

## Compilation
Actions > Build Android APK. L'artefact MangaVoice-AI-debug contient app-debug.apk si la compilation réussit. Localement : JDK 17, SDK 35, Gradle 8.9, gradle assembleDebug.

## Utilisation et limites
Installez une voix Android hors ligne, choisissez langue et direction, puis ouvrez Mihon en mode paginé. Le service d'accessibilité est une permission puissante permettant de voir l'écran et d'effectuer des gestes. Activez-le seulement si vous faites confiance au code. Les captures et gestes sont limités au lecteur Mihon après appui explicite sur Lire. Stop ou quitter le lecteur arrête la lecture. Si Android refuse une capture ou l'activation du service, ne contournez pas sa protection. L'OCR local (ML Kit) ne traduit pas le texte et l'ordre des bulles est approximatif. Pas de reconnaissance des personnages. Aucune capture ni dialogue n'est enregistré par le code. L'application ne demande pas Internet ; vérifier la confidentialité du moteur TTS Android, application distincte. Prototype : compatibilité réelle avec Android et Mihon non testée.
