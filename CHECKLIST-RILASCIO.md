# Checklist di rilascio

Si spunta in ordine, a ogni versione (qui `X.Y.Z` è la nuova versione, per esempio `2.8.9`). Non si pubblica niente finché non lo decide chi sta rilasciando.

## 1. Versione
- [ ] `app/build.gradle`: `versionName 'X.Y.Z'` e `versionCode` aumentato di 1 rispetto alla versione pubblicata.
- [ ] Altri riferimenti alla versione aggiornati (per esempio la riga «Versione del progetto» in `RELEASE.md`). Quelli storici (le versioni già pubblicate) non si toccano.
- [ ] Non si modificano Release, tag e APK già pubblicati.

## 2. Testi e traduzioni
- [ ] `app/src/main/assets/i18n.js`: stesse chiavi in italiano e in inglese (stesso numero, nessuna solo in una lingua) e nessuna chiave mancante in pagina (`window.missing` vuoto).
- [ ] Testi Java in `res/values` e `res/values-en` allineati, se si è toccato qualcosa lì.

## 3. Documenti
- [ ] `README.md` (inglese) e `README.it.md` (italiano) aggiornati: funzioni, novità della versione, frase sulla privacy («No ads and no tracking. The only network connections are the update check to GitHub and, when you choose to install an update, its download from GitHub. The automatic check can be turned off in Details.» / «Niente pubblicità e niente tracciamento. Le uniche connessioni di rete sono il controllo aggiornamenti su GitHub e, quando scegli di installare un aggiornamento, il suo download da GitHub. Il controllo automatico si può spegnere in Dettagli.»). Se si aggiunge un'altra connessione di rete, la frase va rivista.
- [ ] `RELEASE.md`: versione e novità.
- [ ] Novità in-app: un nuovo blocco **in cima** a `ENTRIES` in `app/src/main/java/it/valori/batteria/WhatsNew.java`, con lo stesso `versionCode` e `versionName` di `app/build.gradle` e le frasi in italiano e in inglese (una per riga). Senza il blocco la finestra delle novità non compare per quella versione.
- [ ] Nessuna chiave, password o dato personale nel codice o nei documenti.

## 4. Workflow di pubblicazione
- [ ] `.github/workflows/release.yml`: valore predefinito del campo `version` e esempi uguali a `X.Y.Z`; note della Release aggiornate: sezione inglese «## What's new in $VERSION» **e** sezione italiana «## Novità della $VERSION» (l'app le usa per l'avviso di aggiornamento, con questi due titoli esatti), funzioni, frase sulla privacy.
- [ ] Le verifiche del workflow restano tutte: versione valida, tag e Release non esistenti, un solo APK, firma (non di debug), pacchetto `it.valori.batteria`, `versionName` uguale alla versione chiesta.
- [ ] `.github/workflows/apk.yml` («Batteria Release») non si cambia senza motivo.

## 5. Test della pagina (Playwright)
- [ ] Pagina con i temi (chiaro, scuro, Amoled, dinamico con colori di prova chiari e scuri, Giornale chiaro e scuro) in italiano e in inglese: zero errori JavaScript, nessuna chiave mancante, nessun testo tagliato, contrasto leggibile.
- [ ] Riga di stato in tutti gli stati di carica, in italiano e in inglese (a batteria: solo «In scarica» / «Discharging», mai «None»).
- [ ] Scheda Limite (card «Sostieni il progetto», quattro pulsanti PayPal, Ko-fi, Telegram, TikTok) e Dettagli (Aggiornamenti) in tutti i temi: testo leggibile sui pulsanti pieni e sui bordati; ogni pulsante apre il suo link.
- [ ] Regressione completa: tutti i test passano, nessuno saltato.
- [ ] Si guardano gli screenshot, non ci si fida solo dei numeri.
- [ ] Se si tocca la logica Java che non dipende da Android (per esempio `UpdateRules`, `UpdateFlow`, `ReleaseNotes`, `WhatsNew`, `ApkDownloader`, `DynamicColors`): prova con un programma Java a parte, fuori dal repository (`javac` sui soli file puri, con un piccolo server HTTP locale per `ApkDownloader`).
- [ ] Widget (si prova sul telefono): con l'opacità dello sfondo a 0% testi e icone sono bianchi (secondari con alfa 0,85) in tema chiaro e scuro e in tutte le misure, compresi archi del widget piccolo e icone dei dispositivi; da 1% in su i colori sono quelli del tema, come prima; l'opacità cambia solo lo sfondo. La regola dei colori sta in `WidgetInk` (prova Java a parte).
- [ ] Slider (limite di carica, opacità del widget in Dettagli, cursore a pillola delle impostazioni del widget): un tick per ogni valore cambiato col dito, un po' più forte a 0%, 50% e 100%; niente da fermo, all'apertura o per cambi automatici (prova t35 sulla pagina; sul telefono si sente solo con il feedback al tocco acceso). Ogni nuovo slider deve usare `SliderHaptics`.
- [ ] Finestre e promemoria (novità, aggiornamento, download, errori) con tutti i temi, in italiano e in inglese, tastiera e `inert` sulla pagina sotto la finestra, tasto Indietro che chiude la finestra.

## 6. Compilazione su ramo temporaneo
In locale l'app non si compila. Prima del push su `app-batteria` si verifica su GitHub:
- [ ] Commit in locale con il messaggio concordato.
- [ ] `git push origin HEAD:refs/heads/verifica-X.Y.Z`
- [ ] Avviare a mano il workflow **Batteria Release** su quel ramo (Actions, Batteria Release, Run workflow, ramo `verifica-X.Y.Z`) e aspettare che finisca con successo (APK e AAB firmati).
- [ ] Solo se riesce: `git push origin HEAD:app-batteria` (lo stesso commit). Se fallisce, ci si ferma e si corregge prima.
- [ ] Aspettare l'esecuzione di **Batteria Release** partita da quel push su `app-batteria` e controllare che riesca.

## 7. Pubblicazione della Release
Solo quando chi rilascia dà il via.
- [ ] Actions, **Batteria Pubblica Release**, Run workflow dal ramo `app-batteria`, campo `version` = `X.Y.Z`.
- [ ] Il workflow usa l'APK dell'ultima esecuzione riuscita di Batteria Release su `app-batteria`: deve essere quella del commit da pubblicare.
- [ ] Controllare che esista la Release `vX.Y.Z` con allegato **solo** `Battery-X.Y.Z.apk` (firmato), oltre agli archivi automatici del codice sorgente.
- [ ] Se il workflow fallisce non si ripete a caso: si legge il passaggio che si è fermato, e non si creano tag o Release duplicati.

## 8. Pulizia
- [ ] Cancellare il ramo temporaneo `verifica-X.Y.Z` (GitHub, Branches, cestino; oppure `git push origin --delete verifica-X.Y.Z`). Dalle sessioni di Claude Code la cancellazione di rami può essere bloccata dal proxy: in quel caso va fatta a mano da GitHub.

## 9. Aggiornamenti e novità in app
Non si creano Release o tag finti per provarlo. Si prova con le versioni vere:
- [ ] Con la versione **precedente** installata sul telefono (per esempio la 2.8.8 quando si rilascia la 2.8.9): Dettagli, Aggiornamenti, «Cerca aggiornamenti» deve dire «Aggiornamento disponibile: X.Y.Z» con il pulsante «Installa».
- [ ] Il controllo automatico (acceso di default) alla riapertura dell'app, al massimo una volta all'ora (15 minuti per riprovare dopo un errore): finestra con le novità della Release e i pulsanti «Scarica e installa» e «Più tardi». Dopo «Più tardi» niente finestra per 24 ore per quella versione, ma in alto resta il promemoria «Installa» e in Dettagli «Aggiornamento disponibile».
- [ ] «Scarica e installa»: percentuale, «Annulla», «Riprova» (per esempio con la rete spenta), poi il programma di installazione di Android; la prima volta anche il permesso «Installa app sconosciute» e, tornati nell'app, si continua senza riscaricare.
- [ ] Installata la nuova versione: «L'app è aggiornata» e, al primo avvio, la finestra delle novità (chi salta più versioni le vede tutte, dalla più recente). Si segna letta solo con «Ho capito»; chiusa in altro modo resta il promemoria «Leggi» in alto; il pulsante «Novità di questa versione» in Dettagli la riapre. Su una prima installazione la finestra non compare.
- [ ] Con l'interruttore «Controllo automatico» spento l'app non contatta GitHub da sola, ma il pulsante manuale funziona.
