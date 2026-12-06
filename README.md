# Cloud Keyboard
Navigateur Android pour console noVNC. Coller le lien HTTPS direct, ouvrir, toucher le champ Windows, puis Clavier → saisir → Envoyer. Le clavier Android est affiché via un champ natif masqué. Tab, retour arrière et Entrée sont également disponibles. Aucune permission autre qu'Internet. Le texte est transmis à la console sélectionnée, sans journal ni sauvegarde par l'application. Les liens HTTP sont refusés ; ne pas transmettre un mot de passe sur une console non sécurisée.

## Compiler
Android Studio avec SDK 35 et JDK 17 : ouvrir ce dossier, synchroniser Gradle, puis Build > Build APK(s). Sinon Gradle 8.9 : `gradle assembleDebug`. Résultat : `app/build/outputs/apk/debug/app-debug.apk`.

Sur GitHub : Actions > Build APK > Run workflow. Le fichier APK sera dans l'artefact Cloud-Keyboard-APK si la compilation réussit. Ne jamais publier de lien de console ou de mot de passe dans le dépôt.

## Limites
Pas de test sur Android ni sur la console OVH réelle. La transmission cible noVNC classique et Lite ; la compatibilité avec les versions personnalisées et les dispositions de clavier du serveur n'est pas garantie. Une console embarquée dans une iframe d'un autre domaine n'est pas prise en charge. Ouvrir l'URL directe.
