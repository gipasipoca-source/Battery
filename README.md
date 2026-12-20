# Battery

App Android (10 o successivo) che mostra i valori della batteria. Non chiede permessi.

## Compilare su GitHub (anche dal telefono)
1. Carica in un repository tutto il contenuto di questa cartella, compresa `.github`.
2. Apri la scheda **Actions**, poi l'ultima esecuzione di **APK**.
3. Scarica **batteria-apk**, estrai lo zip e installa `app-debug.apk`.

## Cicli di carica sui Samsung
Avvia Shizuku (o Shizuku Next), apri l'app e consenti l'accesso.

## Firma
Il segreto `KEYSTORE_B64` contiene la chiave di firma. Senza, l'APK usa una firma temporanea e la Release non viene aggiornata.

## Compilare con Android Studio
Apri la cartella, attendi la sincronizzazione e premi **Run**.

## Widget
Tieni premuto sulla Home, Widget, Batteria. Si ridimensiona a qualsiasi misura: dal quadratino 1×1 al 4×4 cambia da solo la disposizione (piccolo con archi per batteria e temperatura, striscia, quadrato con i valori, versione completa). L'opacità dello sfondo si regola nella scheda Dettagli; la sfocatura è quella di One UI Home. Con «Aggiornamento in tempo reale» (attivo di default) un servizio con una notifica silenziosa tiene il widget aggiornato a ogni variazione; da spento si aggiorna circa una volta al minuto.

## Consumi
La scheda Consumi mostra il grafico del livello (6, 24 o 48 ore; verde quando è collegato al caricatore o il livello sale; si aggiorna dal vivo, con il tempo prima della ricarica e da quanto è staccato) e l'elenco delle app con la percentuale di batteria usata (un tocco su un'app apre le sue «Informazioni applicazione» di Android) dall'ultima carica completa. I dati sono quelli di `dumpsys batterystats`, letti tramite Shizuku.

## Pagine e tema
Si passa da una scheda all'altra anche con lo swipe a sinistra e a destra. In Dettagli, «Aspetto» sceglie il tema: automatico (segue Android), chiaro, scuro o Amoled (nero puro, per gli schermi OLED); la scelta vale anche per il widget.

Il titolo di ogni scheda è grande e al centro; scorrendo sfuma e si riduce a un titolo piccolo in alto a sinistra, come in Impostazioni di One UI.

## Batteria dei dispositivi collegati
In alto a destra del widget 4×2 (e di quello grande) compaiono, fino a tre, le batterie dei dispositivi Bluetooth collegati: prima orologi, poi cuffie e altro. Android le conserva in `BluetoothDevice.getBatteryLevel()`, un metodo nascosto che si legge via reflection; serve il permesso «Dispositivi nelle vicinanze». Un dispositivo compare solo se comunica la batteria al telefono. In Dettagli → Widget si può nascondere e si vede cosa è stato trovato.
