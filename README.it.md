# Voltly

Voltly è un'app Android (10 o successivo) che mostra i valori della batteria. Per pubblicarla su Google Play vedi `RELEASE.md`.

## Novità della 2.8.9
- Tutti gli slider danno ora un lieve feedback aptico a ogni valore, più marcato a 0%, 50% e 100%.

## Novità della 2.8.8
- Widget: con l'opacità dello sfondo a 0% testi e icone diventano bianchi, in tema chiaro e scuro.

## Novità della 2.8.7
- La card «Sostieni il progetto» nella scheda Limite ha ora quattro pulsanti: PayPal, Ko-fi, Telegram e TikTok. Seguono il tema.

## Novità della 2.8.6
- Voltly è il nuovo nome dell'app.
- Nuovo tema **Giornale**: carta avorio e inchiostro nero di giorno, carta nera e inchiostro crema di notte. Segue automaticamente il tema del dispositivo.
- Controllo aggiornamenti più frequente, ogni ora.
- Ora puoi scaricare e installare gli aggiornamenti direttamente dall'app, senza passare da GitHub.
- Se rimandi un aggiornamento o le novità, troverai un promemoria in alto nell'app.
- Al primo avvio dopo un aggiornamento vedrai una finestra con le novità.
- Nuovo tema **Dinamico** (Material You), dalla 2.8.5: in Dettagli, «Aspetto», scegli Dinamico per usare i colori dello sfondo di Android 12 o successivo. Segue il chiaro o scuro del telefono; sotto Android 12 ripiega sul tema chiaro o scuro di sistema e la scelta dice «Richiede Android 12 o superiore».
- La scheda Stato non mostra più «Nessuno (a batteria)» (anche questo dalla 2.8.5): quando non è in carica dice solo «In scarica».

## Aggiornamenti e privacy
In Dettagli, sezione «Aggiornamenti», si vede la versione installata e si può cercare una versione nuova su GitHub con un tocco («Cerca aggiornamenti»). Il «Controllo automatico» è attivo di default: controlla al massimo una volta all'ora (se non riesce riprova dopo 15 minuti) e solo quando apri l'app o ci torni (mai dal widget né in background). Se trova una versione più recente mostra una finestra con le novità di quella versione e i pulsanti «Scarica e installa» e «Più tardi»: con «Più tardi» la finestra non torna per 24 ore (per la stessa versione), ma in alto nell'app resta un promemoria «Installa», e in Dettagli resta indicato che l'aggiornamento è disponibile. Il download parte solo se lo chiedi tu, si vede la percentuale, si può annullare e riprovare; poi Android chiede la conferma dell'installazione (la prima volta anche il permesso di installare app da Battery). Si può spegnere il controllo con l'interruttore; il pulsante manuale funziona anche da spento. Il controllo legge solo la Release più recente di questo repository e non invia nessun dato del telefono.

Dopo un aggiornamento, al primo avvio, una finestra mostra le novità (chi salta più versioni le vede tutte, dalla più recente). Si segna come letta solo con «Ho capito»; se la chiudi in altro modo resta un promemoria «Leggi» in alto, e in Dettagli il pulsante «Novità di questa versione» la riapre quando vuoi. Le novità delle prossime versioni si scrivono in `app/src/main/java/it/valori/batteria/WhatsNew.java` (vedi `CHECKLIST-RILASCIO.md`).

Niente pubblicità e niente tracciamento. Le uniche connessioni di rete sono il controllo aggiornamenti su GitHub e, quando scegli di installare un aggiornamento, il suo download da GitHub. Il controllo automatico si può spegnere in Dettagli.

## Compilare su GitHub (anche dal telefono)
1. Carica in un repository tutto il contenuto di questa cartella, compresa `.github`.
2. Il workflow **Batteria Release** parte da solo a ogni push sul ramo `app-batteria`. Si può avviare anche a mano: scheda **Actions**, **Batteria Release**, **Run workflow**.
3. Apri l'esecuzione e, quando è finita, scorri fino a **Artifacts** e scarica **Batteria-Release**.
4. Estrai lo zip: dentro ci sono l'APK di release firmato e l'AAB (il formato che si carica su Google Play). Per installare l'app sul telefono usa l'APK.

## Cicli di carica sui Samsung
Avvia Shizuku (o Shizuku Next), apri l'app e consenti l'accesso.

## Firma delle compilazioni su GitHub
Il workflow firma l'APK e l'AAB di release con quattro segreti del repository (GitHub: **Settings**, **Secrets and variables**, **Actions**):

- `KEYSTORE_B64`: il file della chiave di firma (`.p12`) in base64. Il workflow lo decodifica in un file temporaneo prima di compilare;
- `RELEASE_STORE_PASSWORD`: la password di quel file;
- `RELEASE_KEY_ALIAS`: il nome (alias) della chiave;
- `RELEASE_KEY_PASSWORD`: la password della chiave.

Se `KEYSTORE_B64` manca o è vuoto, il workflow si ferma al passaggio «Prepara keystore di firma» e non compila nulla. Il workflow non crea né aggiorna nessuna Release di GitHub: carica solo l'artefatto **Batteria-Release** nell'esecuzione. La chiave e le password non stanno mai nel progetto.

## Compilare con Android Studio
Apri la cartella, attendi la sincronizzazione e premi **Run**. Il Gradle wrapper è incluso (`./gradlew`, su Windows `gradlew.bat`).

## Widget
Tieni premuto sulla Home, Widget, Voltly. Si ridimensiona a qualsiasi misura: dal quadratino 1×1 al 4×4 cambia da solo la disposizione (piccolo con archi per batteria e temperatura, striscia, quadrato con i valori, versione completa). L'opacità dello sfondo si regola nella scheda Dettagli; la sfocatura è quella di One UI Home. Con «Aggiornamento in tempo reale» (attivo di default) un servizio con una notifica silenziosa tiene il widget aggiornato a ogni variazione; da spento si aggiorna circa una volta al minuto.

## Consumi
La scheda Consumi mostra il grafico del livello (6, 24 o 48 ore; verde quando è collegato al caricatore o il livello sale; si aggiorna dal vivo, con il tempo prima della ricarica e da quanto è staccato) e l'elenco delle app con la percentuale di batteria usata (un tocco su un'app apre le sue «Informazioni applicazione» di Android) dall'ultima carica completa. I dati sono quelli di `dumpsys batterystats`, letti tramite Shizuku.

## Pagine e tema
Si passa da una scheda all'altra anche con lo swipe a sinistra e a destra. In Dettagli, «Aspetto» sceglie il tema: automatico (segue Android), chiaro, scuro, Amoled (nero puro, per gli schermi OLED) o Dinamico (i colori dello sfondo di Android 12 o successivo, Material You; segue il chiaro o scuro del telefono e sotto Android 12 ripiega sul chiaro o scuro di sistema) o Giornale (una sola voce, segue il dispositivo: carta avorio e inchiostro nero di giorno, carta nera e inchiostro crema di notte, con titoli in serif, schede a bordo sottile e una doppia riga sotto il titolo; vale solo per l'app). La scelta vale anche per il widget, tranne Dinamico e Giornale: lì il widget segue il chiaro o scuro di Android come in automatico.

Il titolo di ogni scheda è grande e al centro; scorrendo sfuma e si riduce a un titolo piccolo in alto a sinistra, come in Impostazioni di One UI.

## Batteria dei dispositivi collegati
Fino a tre dispositivi Bluetooth (prima orologi, poi cuffie e altro) compaiono in due posti: nella scheda Stato dell'app, in una sezione «Dispositivi collegati» tra le misure e «Ricarica», e in alto a destra nel widget 4×2 e in quello grande. Android conserva la batteria in `BluetoothDevice.getBatteryLevel()`, un metodo nascosto che si legge via reflection; serve il permesso «Dispositivi nelle vicinanze». Un dispositivo compare solo se comunica la batteria al telefono; se non compare, la sezione dell'app dice perché.

Galaxy Watch e Redmi Watch non danno la batteria al telefono nel modo standard (la tengono le loro app, Galaxy Wearable e Mi Fitness), quindi in genere non compaiono.

Per funzionare anche con l'app chiusa: ogni valore letto o ricevuto (avviso `BATTERY_LEVEL_CHANGED`) viene ricordato e, se il sistema risponde «sconosciuto» mentre il dispositivo è ancora collegato, si usa l'ultimo valore noto; `BluetoothReceiver` e il servizio in tempo reale aggiornano il widget a ogni collegamento/scollegamento e ricontrollano dopo qualche secondo. In Dettagli → Widget si possono nascondere e si vede cosa è stato trovato.

## Sfondo sfocato del widget
La sfocatura non la disegna l'app: la fa One UI Home dietro lo sfondo del widget, come per i widget Samsung. Serve la vista radice `@android:id/background` con un colore con alfa tra 1 e 254 e `app:widgetStyle="colorful"` con un `app:widgetSize` nel file del widget. L'app sceglie solo il velo: bianco nel tema chiaro e nero in quello scuro (come nelle linee guida di One UI), con opacità iniziale 30% regolabile da Dettagli o tenendo premuto il widget.
