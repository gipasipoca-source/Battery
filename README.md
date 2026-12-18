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
Tieni premuto sulla Home, Widget, Batteria. Si ridimensiona a qualsiasi misura: dal quadratino 1×1 al 4×4 cambia da solo la disposizione (piccolo con archi per batteria e temperatura, striscia, quadrato con i valori, versione completa). L'icona con i cursori regola l'opacità dello sfondo; la sfocatura è quella di One UI Home.

## Consumi
La scheda Consumi mostra il grafico del livello (6, 24 o 48 ore; verde quando è collegato al caricatore) e l'elenco delle app con la percentuale di batteria usata dall'ultima carica completa. I dati sono quelli di `dumpsys batterystats`, letti tramite Shizuku.
