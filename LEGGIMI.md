# Registro Olio – app Android

App per il frantoio: quattro tasti grandi (Arrivo olive, Molitura, Uscita olio, Imbottigliamento), una domanda per schermata, tastiera numerica grande. Funziona senza internet. Le registrazioni si mandano al PC con un file (email, WhatsApp, Drive) oppure si crea direttamente il file per il portale SIAN.

Questa cartella è un progetto Android standard, senza librerie esterne. Per ottenere il file `.apk` da installare ci sono due strade.

## Strada A – Android Studio (sul tuo PC)

1. Installa Android Studio (gratuito): https://developer.android.com/studio
2. «Open» e scegli questa cartella `RegistroOlio`. Attendi la sincronizzazione: la prima volta scarica gli strumenti necessari, servono alcuni minuti.
   Se Android Studio propone di aggiornare Gradle o il plugin Android, accetta.
3. Menu **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
4. A fine compilazione clicca «locate»: il file è `app/build/outputs/apk/debug/app-debug.apk`.

## Strada B – GitHub, senza installare nulla

1. Crea un account e un repository su https://github.com (anche privato).
2. Carica tutto il contenuto di questa cartella, compresa la cartella nascosta `.github`.
3. Apri la scheda **Actions**: la compilazione parte da sola (circa 5 minuti).
4. Apri l'esecuzione terminata: in fondo, sotto **Artifacts**, scarica `RegistroOlio-apk` (è uno zip con dentro l'APK).

## Installare sul telefono

1. Copia `app-debug.apk` sul telefono (cavo USB, email, Drive).
2. Aprilo dal telefono. Android chiede di consentire l'installazione da questa fonte: conferma.
3. Play Protect può avvisare che l'app non è nota: scegli «Installa comunque». È normale per le app di prova non pubblicate sul Play Store.

Richiede Android 10 o successivo.

## Primo utilizzo

1. Sul PC, nella web app, scheda «Soggetti e silos» → **Configurazione per il telefono**: crea un file `.json`.
2. Manda quel file al telefono (email, WhatsApp, Drive) e salvalo.
3. Nell'app: ingranaggio in alto a destra → **Importa configurazione** → scegli il file. Carica dati del frantoio, fornitori, clienti e silos.

## Uso quotidiano

- Tocca il tasto dell'operazione e rispondi alle domande; alla fine **SALVA**.
- **Da inviare** → **Invia al PC**: crea un file e apre «Condividi». Il file resta anche in `Download/RegistroOlio`.
- Sul PC: «Importa Excel, file dal telefono o anagrafiche SIAN» e scegli il file ricevuto. Le operazioni finiscono nell'azienda giusta; reimportare lo stesso file non crea doppioni.

## Cosa fa ogni operazione

| Tasto | Codici SIAN creati |
|---|---|
| Arrivo olive | AP (olive proprie) oppure A1/A2/A3 secondo il fornitore (Italia, UE, extra UE) |
| Molitura | B0 (olive molite) + B2 (olio in attesa di classificazione) o B1 (olio classificato) |
| Uscita olio | S1/S2/S3 secondo il cliente |
| Imbottigliamento | L (scarico sfuso in kg, densità 0,916, e carico confezionato in litri, con lotto e formato) |
| Altra operazione | Qualsiasi codice della tabella, con i campi previsti |

## Modificare l'app

L'interfaccia è tutta in `app/src/main/assets/index.html` (HTML e JavaScript). Il codice Java (`MainActivity.java`) serve solo per salvare e condividere i file, scegliere i file da importare e gestire il tasto Indietro.
Dopo ogni modifica ricompila (strada A o B) e reinstalla: i dati già salvati sul telefono restano.
Per pubblicare sul Play Store serve una build «release» firmata con una tua chiave (Android Studio: Build → Generate Signed App Bundle).
