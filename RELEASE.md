# Pubblicare Batteria su Google Play

Versione del progetto: 2.7.1 (versionCode 22).

## 1. Aprire il progetto
- Usa Android Studio Meerkat (2024.3.1) Patch 1 o successivo.
- Usa JDK 17 (Android Studio include un runtime compatibile).
- Installa Android SDK Platform 36 e Android SDK Build-Tools 36.
- Apri in Android Studio la cartella principale `Batteria` (quella che contiene `settings.gradle`).
- Il Gradle wrapper incluso usa Gradle 8.11.1; il progetto usa Android Gradle Plugin 8.9.1.
- `local.properties` viene creato da Android Studio. Attendi la sincronizzazione Gradle.

## 2. Creare la chiave di caricamento (una volta sola)
Esegui dal terminale:
```bash
keytool -genkeypair -v -keystore chiave-di-caricamento.jks -alias batteria -keyalg RSA -keysize 2048 -validity 10000
```
- Conserva il file `.jks` e le password in un luogo sicuro, con una copia di backup.
- Non caricare mai la chiave o le password su GitHub e non inviarle in chat.
- Copia `keystore.properties.example` in `keystore.properties` nella cartella principale e inserisci i valori:
  - `storeFile=chiave-di-caricamento.jks` (oppure un percorso assoluto)
  - `storePassword=...`
  - `keyAlias=batteria`
  - `keyPassword=...`
- Il file `keystore.properties` è escluso da `.gitignore`.
- In Play Console attiva «Firma delle app di Play»: Google conserva la chiave di firma dell'app e tu carichi il bundle firmato con la tua chiave di caricamento.

## 3. Generare i pacchetti Release
Con `keystore.properties` configurato:
```bash
./gradlew clean bundleRelease
```
Su Windows:
```bat
gradlew.bat clean bundleRelease
```
Il bundle firmato per Google Play viene creato in:
`app/build/outputs/bundle/release/app-release.aab`

Per generare anche un APK Release da installare e provare:
```bash
./gradlew assembleRelease
```
Output:
`app/build/outputs/apk/release/app-release.apk`

Senza una chiave configurata, Gradle può generare artefatti Release non firmati: non sono caricabili su Google Play. Non confondere `app-debug.apk` con il bundle Release.

## 4. Aggiornamento ad Android 16
- `compileSdk` e `targetSdk` sono impostati a 36, requisito per inviare nuove app e aggiornamenti a Google Play dal 31 agosto 2026.
- Il progetto usa AGP 8.9.1 e Gradle 8.11.1, compatibili con API 36.
- È stato aggiunto il trattamento degli inset di sistema alla schermata WebView, per evitare che la UI finisca sotto le barre di sistema sui dispositivi che applicano edge-to-edge.
- Questa modifica di compatibilità va comunque provata su un dispositivo reale, sia con navigazione gestuale sia con i tre pulsanti, e con tema chiaro/scuro.

## 5. Verifiche prima della pubblicazione
1. **Permesso `QUERY_ALL_PACKAGES`:** usato per mostrare nomi e icone delle app nella scheda Consumi. Google Play richiede una dichiarazione e una giustificazione; l'approvazione non è garantita.
2. **Servizio in primo piano `specialUse`:** usato per aggiornare il widget in tempo reale. Occorre dichiarare il caso d'uso in Play Console e fornire la spiegazione richiesta.
3. **Bluetooth e notifiche:** spiegare l'uso dei permessi `BLUETOOTH_CONNECT` e `POST_NOTIFICATIONS`.
4. **Privacy e sicurezza dei dati:** predisporre un'informativa accessibile via URL e compilare il modulo Sicurezza dei dati in base al comportamento effettivo dell'app. Il progetto non dichiara il permesso Internet; verificare comunque tutte le librerie e il comportamento del pacchetto finale.
5. **Shizuku:** alcune funzioni avanzate, inclusi lettura dei cicli/valori batteria e limite di carica Samsung, richiedono Shizuku avviato e l'autorizzazione dell'utente. Spiegarlo chiaramente nella scheda Store.
6. **Test funzionali:** provare avvio e autorizzazione Shizuku, cicli e integrità, limite Samsung (incluso ripristino a 100%), consumi, Bluetooth, widget e aggiornamento in tempo reale.
7. **Scheda Store:** preparare icona 512×512 PNG, grafica promozionale 1024×500, screenshot, descrizione, categoria e classificazione dei contenuti.

## Nota sullo stato di questa cartella
Questa cartella contiene il progetto sorgente aggiornato per target API 36, ma l'archivio consegnato non contiene una chiave di firma. La compilazione deve essere eseguita e verificata in Android Studio/Gradle con Android SDK 36 installato. Prima della pubblicazione è indispensabile testare la build Release sul telefono: non considerare sufficiente la sola compilazione.


## 6. Compilazione senza Android Studio (GitHub Actions)
È possibile compilare il progetto anche da telefono usando GitHub Actions:
1. Carica il contenuto di questa cartella nella radice del repository GitHub (devono comparire `app/`, `gradle/`, `settings.gradle` e `.github/` nella pagina principale).
2. Apri la scheda **Actions**, seleziona **Build Batteria Release** e premi **Run workflow**.
3. Al termine, scarica l'artefatto **batteria-release**.

Se non hai ancora configurato la chiave di firma, la build serve soltanto a verificare la compilazione: l'AAB generato non è firmato e non può essere caricato su Google Play. Per pubblicare, configura in GitHub Secrets i segreti `RELEASE_KEYSTORE_B64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS` e `RELEASE_KEY_PASSWORD` con una chiave di caricamento creata e conservata in modo sicuro. Non inserire mai chiavi o password nel codice o nei file pubblici del repository.
