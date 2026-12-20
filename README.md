# NoticeScan Android — version 1.0 (projet natif)

**Ce ZIP est le code source, pas un APK installable.** Le projet doit être compilé et testé sur un appareil Android. La machine qui a préparé ce projet ne dispose pas du SDK/NDK Android ni des dépendances Gradle. Aucun test sur téléphone n'a été effectué. Le workflow de compilation fourni est une proposition non exécutée.

Cette application est indépendante du PC : elle ne se connecte pas à NoticeScan Windows, à un serveur local ou à une API de traduction en ligne. Les documents et les manuels sont stockés dans le dossier privé de l'application. Une connexion est nécessaire au premier téléchargement des modèles (et pour compiler le projet).

## Fonctionnalités prévues dans le code
- Caméra et sélection d'images, importation de PDF natifs et numérisés.
- OCR local Tesseract 5 (anglais, allemand, arabe, chinois simplifié/traditionnel, français).
- Extraction directe du texte d'un PDF lorsqu'il en contient suffisamment, OCR sinon.
- Traduction locale ML Kit vers le français; choix de langue ou reconnaissance automatique.
- Bibliothèque locale, correction du texte, sélection et ordre des pages, export PDF avec images originales facultatives.
- Voix : Whisper tiny multilingue sur le téléphone, option microphone ou fichiers audio reconnus par le décodeur Android, 3 minutes maximum par enregistrement/fichier; transcription puis traduction française.
- Lecture française avec une voix système française préinstallée qui n'exige pas le réseau.
- Aucun compte ou abonnement de traduction nécessaire.

## Construire l'APK (GitHub Actions)
1. Créer un dépôt GitHub vide et privé, par exemple **NoticeScan-Android**.
2. Extraire ce ZIP. Ouvrir un terminal dans le dossier qui contient settings.gradle.
3. Ajouter l'intégralité du dossier au dépôt, y compris le dossier caché .github :
   - `git init -b main`
   - `git add -A`
   - `git commit -m "NoticeScan Android"`
   - `git remote add origin https://github.com/VOTRE_COMPTE/NoticeScan-Android.git`
   - `git push -u origin main`
4. Dans le dépôt, onglet Actions, workflow **Build Android APK**. S'il ne démarre pas automatiquement, choisir **Run workflow**.
5. Si le build réussit, ouvrir son résumé et télécharger l'artefact **NoticeScan-Android-APK**; extraire app-debug.apk.
6. Envoyer l'APK vers le téléphone, ouvrir le fichier. Android peut demander d'autoriser l'installation depuis la source de ce fichier.
7. Sur le téléphone, ouvrir NoticeScan → **Modèles hors ligne** → **Installer OCR + traduction**. Pour la voix, cliquer aussi sur **Installer voix**.
8. Activer le mode avion et vérifier les fonctions sur les documents de test.

GitHub doit autoriser Actions et l'accès aux dépendances tierces. Le fichier obtenu est un APK debug signé avec une clé de développement; il n'est pas destiné à la publication sur Google Play. Si la compilation échoue, conserver les logs Gradle.

## Compiler sur Windows avec Android Studio
Installer Android Studio, SDK API 35, NDK 27.2.12479018, CMake 3.22.1, Git et JDK 17 (le JDK d'Android Studio convient généralement). Dans le dossier du projet, lancer PREPARER_WHISPER_WINDOWS.bat, puis ouvrir ce dossier avec Android Studio et synchroniser Gradle. Configuration Gradle 8.9 / AGP 8.7.3. Choisir Build > Build APK(s) ou exécuter avec Gradle 8.9 : `gradle testDebugUnitTest assembleDebug`. APK : app/build/outputs/apk/debug/app-debug.apk.

## Téléphone et stockage
Android 8 ou ultérieur, processeur ARM64 uniquement dans cette configuration. Éviter les appareils à faible mémoire si la transcription est lente ou échoue. La traduction ML Kit télécharge ses modèles séparément, le modèle de voix est d'environ 75 Mo et les fichiers OCR tessdata_fast totalisent environ 13 Mo. Prévoir 500 Mo disponibles pour l'installation, les caches et les modèles; les manuels et fichiers PDF viennent en plus. La consommation réelle dépend du téléphone et des modèles délivrés par ML Kit. Ce ne sont pas les modèles de traduction NLLB de Windows : le résultat peut différer et la qualité technique doit être vérifiée, en particulier pour arabe/chinois/allemand vers français.

Les documents ne sont pas envoyés à un service de traduction. Les téléchargements initiaux utilisent Google ML Kit, GitHub et Hugging Face. La lecture vocale française exige une voix Android locale installée. Un composant système peut effectuer des communications propres au système, indépendamment de la traduction.

## Validation avant distribution
- Compilation : tests unitaires TextTools inclus dans le workflow. 
- Installer les modèles sur un appareil ARM64, couper Wi-Fi et données mobiles.
- Tester une image nette dans les quatre langues, un PDF textuel avec illustrations, un PDF scanné, trois pages choisies et réordonnées.
- Saisir et retraduire du texte, vérifier puis exporter, ouvrir le PDF dans un autre lecteur.
- Tester microphone et fichier audio court en allemand, anglais, arabe et chinois. Comparer la transcription.
- Vérifier persistance après redémarrage et manque d'espace. Aucun de ces essais sur appareil n'est déclaré réussi avant exécution.
- Toujours contrôler les traductions de consignes de sécurité, couple de serrage, unités, valeurs, avertissements et références.

## Composants tiers
- Google ML Kit on-device Translation et Language ID : https://developers.google.com/ml-kit/language/translation/android
- Tesseract4Android : https://github.com/adaptech-cz/Tesseract4Android (Apache 2.0; dépendances natives selon le projet)
- tessdata_fast : https://github.com/tesseract-ocr/tessdata_fast (Apache 2.0)
- PDFBox-Android : https://github.com/TomRoush/PdfBox-Android (Apache 2.0)
- whisper.cpp v1.7.6 : https://github.com/ggml-org/whisper.cpp (MIT)
- Modèle Whisper tiny : https://huggingface.co/ggerganov/whisper.cpp
- AndroidX : https://developer.android.com/jetpack/androidx (Apache 2.0)

La compilation télécharge les bibliothèques; conserver leurs licences et notices avant toute distribution publique.
