# Lingue dell'app

Italiano = lingua predefinita. Inglese per tutti gli altri telefoni. In Dettagli → «Language · Lingua» si può scegliere
**Automatico** (segue il telefono: italiano se il telefono è in italiano, altrimenti inglese), **Italiano** o **English**.

## Dove stanno i testi

| Parte | Italiano | Inglese |
| --- | --- | --- |
| Java, notifica, widget, layout XML | `app/src/main/res/values/strings.xml` | `app/src/main/res/values-en/strings.xml` |
| Pagina (WebView) | `app/src/main/assets/i18n.js`, blocco `it` | `app/src/main/assets/i18n.js`, blocco `en` |

Per aggiungere un testo: una riga con la stessa chiave nei due file. Non c'è nessuna pagina HTML duplicata.

### Java
- `Lang.java` sceglie la lingua (`pref` = scelta salvata, `get` = lingua in uso) e dà `Lang.s(context, R.string.chiave)`.
- Il widget e la notifica leggono i testi con `Lang.s`, quindi seguono la scelta fatta nell'app.
- Date e numeri: `Lang.locale(context)` → it-IT o en-US.

### Pagina
- `i18n.js` definisce `I18N = { it: {...}, en: {...} }`, `t('chiave', valore0, valore1…)` e `applyI18n()`.
- HTML: `data-i18n="chiave"` per il testo, `data-i18n-aria-label` / `-title` / `-alt` / `-placeholder` / `-data-title` per gli attributi.
- Lingua rilevata nell'ordine: `window.app.getLang()` (Java, dal sistema Android) → parametro `?l=` → `navigator.language`.
- Date e numeri: `LOC` = `it-IT` o `en-US`. Non ci sono valute nell'app.
- Non si traducono id, classi CSS, nomi di funzioni e variabili, URL, log.

## Testi lasciati uguali di proposito
- `assets/index.html:140` titolo «Language · Lingua» e righe 143 «Italiano» / «English»: il selettore deve restare leggibile in qualunque lingua.
- Nomi propri e sigle che sono uguali nelle due lingue: Kernel, Bluetooth, NFC, Wi-Fi, Android, One UI, Chip, RAM, GPU, Vulkan, OpenGL ES, Snapdragon…
  (`DeviceInfo.java` righe 91, 93, 95, 118, 132-137, 171, 174, 319-321, 333, 335; `MainActivity.java` righe 430-436).
- Unità: `h`, `min`, `dpi`, `GHz` (`BatteryWidget.java:316`, `DeviceInfo.java:158, 211, 379`).
- Messaggi del servizio Shizuku `BatteryService.java:75` («Valore non valido») e `:97` («Errore: »): il servizio gira in un altro processo e li
  manda in italiano; `MainActivity.localized()` (righe 486-490) li traduce prima di mostrarli.
- Il nome dell'app sotto l'icona (`app_name`) segue la lingua del telefono, non la scelta fatta nell'app (limite di Android).
- Nomi di app, dispositivi e servizi di sistema letti dal telefono (Galaxy Watch, WhatsApp…) restano come li dà Android.
