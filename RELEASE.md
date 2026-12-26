# Pubblicare Voltly su Google Play

Versione del progetto: 2.8.9 (versionCode 32). In questo progetto non c'è nessuna chiave né password.

## Novità della 2.8.9
- Feedback aptico su **tutti** gli slider (limite di carica e opacità del widget nella pagina, cursore a pillola delle impostazioni del widget a pressione lunga): un tick di sistema leggero (`CLOCK_TICK`) a ogni valore cambiato dall'utente, un po' più forte (`CONTEXT_CLICK`) a 0%, 50% e 100% (inizio, metà e fine per uno slider senza percentuale). Niente da fermo, all'apertura o quando il valore cambia da solo; segue l'impostazione di sistema del feedback al tocco. Regola in `SliderHaptics.java`; la pagina chiede il tick solo sull'evento `input` (`sliderHaptic` nel ponte). Grafica, valori, range e funzionamento degli slider invariati. L'app non usa Compose: niente `LocalHapticFeedback`, si usa `View.performHapticFeedback`.

## Novità della 2.8.8
- Widget: con l'opacità dello sfondo a **0%** testi e icone sono bianchi `#FFFFFF` (testi secondari bianco con alfa 0,85), in tema chiaro e scuro; anche gli archi del widget piccolo e le icone dei dispositivi collegati. Sopra lo 0% i colori restano quelli del tema. L'opacità vale solo per il colore dello sfondo, mai per il contenuto. Regola in `WidgetInk.java`.

## Novità della 2.8.7
- Card **Sostieni il progetto** (scheda Limite) rifatta: quattro pulsanti in griglia 2x2, della stessa misura. PayPal e Ko-fi pieni (colore primario del tema), Telegram e TikTok solo bordo. Colori sempre del tema (chiaro, scuro, AMOLED, Dinamico, Giornale), testo sempre leggibile. I quattro indirizzi stanno in `SupportLinks.java`; la pagina manda solo l'id e Java apre il link con `ACTION_VIEW` (senza errori se nessuna app lo apre).

## Novità della 2.8.6
- Nuovo nome visibile dell'app: **Voltly** (launcher, titolo in app, finestre). Restano `applicationId` `it.valori.batteria`, firma, URL del repository, nomi dei workflow e nome dell'APK `Battery-X.Y.Z.apk`: il cambio è solo di facciata e gli aggiornamenti sopra la versione precedente funzionano come prima.
- Nuovo tema **Giornale** (una sola voce, segue il chiaro o scuro del dispositivo): carta avorio e inchiostro nero, carta nera e inchiostro crema. Il widget non cambia.
- Controllo aggiornamenti ogni ora (solo quando si apre l'app o si torna in primo piano; 15 minuti per riprovare dopo un errore).
- Download e installazione degli aggiornamenti dentro l'app, senza passare da GitHub: percentuale, «Annulla» e «Riprova», APK nella cache interna, installazione con il programma di installazione di Android (permesso `REQUEST_INSTALL_PACKAGES`, `ApkProvider` per condividere il file).
- Promemoria in alto nell'app per l'aggiornamento rimandato e per le novità non lette.
- Finestra con le novità al primo avvio dopo un aggiornamento: i testi si scrivono in `WhatsNew.java` (un blocco per versione, italiano e inglese).
- Dalla 2.8.5: tema **Dinamico** (Material You) in Dettagli → Aspetto; riga di stato corretta («In scarica» a batteria, senza «Nessuno (a batteria)»).

## 1. Aprire il progetto
- Android Studio recente (Ladybug o successivo). Il JDK 17 è incluso e l'SDK Platform 34 lo propone da solo.
- File → Open → cartella del progetto. `local.properties` lo crea Android Studio.
- Il Gradle wrapper è incluso (Gradle 8.10.2) e al primo avvio scarica quello giusto.

## 2. Chiave di caricamento (una volta sola, solo tua)
```
keytool -genkeypair -v -keystore chiave-di-caricamento.jks -alias batteria -keyalg RSA -keysize 2048 -validity 10000
```
- Tieni il file `.jks` e le password fuori dal progetto e in un posto sicuro (se le perdi serve il supporto di Google Play per reimpostare la chiave).
- Copia `keystore.properties.example` in `keystore.properties`, nella cartella principale, e compila i quattro valori. Il file è già escluso da `.gitignore`.
- In Play Console usa «Firma delle app di Play»: Google custodisce la chiave finale, tu carichi con questa chiave di caricamento.

## 3. Compilare la Release
- Bundle per Google Play: `./gradlew bundleRelease` → `app/build/outputs/bundle/release/app-release.aab`.
- APK per provarlo sul telefono: `./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk`.
- Da Android Studio: Build → Generate Signed App Bundle / APK.
- Senza `keystore.properties` i file escono **senza firma** e Google Play li rifiuta (Gradle lo avvisa).
- La Release non riduce il codice (niente R8): l'app usa Shizuku, reflection e un ponte WebView, e così si compila esattamente il codice provato.

## 4. Cosa blocca o rallenta la pubblicazione
1. **targetSdk 34 non basta più.** Dal 31 agosto 2026 Google Play richiede targetSdk 36 (Android 16) per nuove app e aggiornamenti. Alzarlo richiede compileSdk 36, un Android Gradle Plugin più recente e una revisione dell'interfaccia (le versioni nuove di Android forzano il disegno sotto le barre di sistema). Non l'ho fatto per non cambiare il comportamento provato dell'app.
2. **`QUERY_ALL_PACKAGES`** (nomi e icone delle app in Consumi): Google Play richiede una dichiarazione in Play Console con la giustificazione; può essere rifiutata.
3. **Servizio in primo piano di tipo `specialUse`** (widget in tempo reale): va compilata la dichiarazione dei servizi in primo piano, con la spiegazione.
4. **Permessi `BLUETOOTH_CONNECT` e `POST_NOTIFICATIONS`**: spiegali nella scheda dell'app.
5. **Informativa sulla privacy** (serve un indirizzo web) e modulo **Sicurezza dei dati**: l'app ha il permesso Internet solo per il controllo degli aggiornamenti e per scaricare l'aggiornamento da GitHub; non invia dati del telefono, niente pubblicità né tracciamento.
6. **Aggiornamento dall'app e `REQUEST_INSTALL_PACKAGES`**: Google Play limita questo permesso e non vuole che un'app si aggiorni da fuori dal negozio. Per la versione su Play vanno tolti il permesso, `ApkProvider` e il download dell'APK (resterebbe il solo avviso di aggiornamento); la versione su GitHub può tenerli.
7. **Shizuku**: il limite di carica Samsung e i cicli di carica funzionano solo con Shizuku avviato. Scrivilo nella descrizione.
8. **Materiali della scheda**: icona 512×512 PNG, immagine di presentazione 1024×500, screenshot del telefono, categoria e classificazione dei contenuti.

## Compilazione su GitHub
`.github/workflows/apk.yml` compila debug, release e bundle a ogni push. I segreti opzionali `KEYSTORE_B64` e `KEYSTORE_PASSWORD` danno la firma fissa alle compilazioni di prova.
