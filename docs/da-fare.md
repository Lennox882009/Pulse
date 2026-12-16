# Da fare

Elenco delle cose rimandate di proposito. Aggiornato il 16 dicembre 2026.

## Segnali extra negli avvisi sulla baseline

Fatto nel passo 13a (colonne nello storico, lettura da Health Connect, avviso sulla baseline). Resta da verificare sul telefono, con la diagnostica, se il Fitbit Air passa davvero questi dati.

## SpO2: trovare un modo per farla arrivare

Stato al 16 dicembre 2026: in attesa. Il Fitbit Air non è ancora arrivato, quindi non c'è nessun dato misurato e non si può provare niente. Non si scrive codice prima.

Cosa risulta dalla documentazione Google (controllata il 16 dicembre; da riverificare quando si riparte):
- Il Fitbit Air ha i sensori per la SpO2, ma la misura avviene solo durante il sonno (almeno 3 ore di sonno di buona qualità, band stretta, sincronizzazione al mattino). Google dichiara la SpO2 «non disponibile in tutte le regioni» senza pubblicare l'elenco: da verificare se l'Italia c'è.
- Secondo una fonte non ufficiale Google non scrive la saturazione di ossigeno in Health Connect, ed è il motivo per cui Pulse non la riceve. Non c'è conferma diretta da Google.
- L'API web di Fitbit è chiusa (fine ottobre / 2 novembre 2026). L'alternativa è la Google Health API (`https://health.googleapis.com/v4`, accesso OAuth con scope `health_metrics_and_measurements.readonly`). Per il Fitbit Air espone `oxygen-saturation` (campioni al minuto), `daily-oxygen-saturation`, `respiratory-rate-sleep-summary` e `daily-sleep-temperature-derivations`. Quindi lo stesso collegamento darebbe anche respirazione e temperatura solo notturne.

Piano:
1. Arriva il Fitbit Air, due o tre notti di dati.
2. Controllare nell'app Google Health se la SpO2 compare. Se non compare (regione o altro), SpO2 esce dal progetto e l'avviso di malattia usa gli altri segnali.
3. Se compare: collegamento diretto alla Google Health API. Serve un progetto Google Cloud creato dall'utente (API abilitata, client OAuth Android con la firma della release, sé stesso come utente di prova), guidato passo passo.
4. Chiave e token cifrati come quelli di Hevy e Gemini, esclusi dai backup; ogni funzione visibile con la sua azione del Coach.

Rischi da chiarire provando: verifica dell'app richiesta da Google per uso personale, scadenza dei token in modalità test, API nuova che può cambiare. Nel frattempo la colonna resta nello storico, vuota, e non dà errori.

## Avviso combinato di possibile malattia (respirazione, temperatura, SpO2)

Stato al 16 dicembre 2026: predisposto, in attesa dei dati del Fitbit Air. Fatti: frase a conteggio, notifica del mattino, domanda di riscontro che registra un malessere (sezione Salute > Malanni) o un falso allarme, soglia calibrata sulle risposte, lettura notturna di respirazione, temperatura e SpO2, azione del Coach per la notifica. Da fare con il dispositivo: verificare con la diagnostica quali segnali arrivano, controllare che il confronto con la norma abbia dati notturni sufficienti (alcune settimane). Lo storico già importato ha respirazione e temperatura come media del giorno: si rilegge dalla prossima sincronizzazione.

Idea: avvisare prima di una malattia quando più segnali si spostano insieme rispetto alla norma personale. I tre parametri sono frequenza respiratoria, scostamento della temperatura cutanea e SpO2, eventualmente insieme a frequenza a riposo più alta e HRV più bassa.

Regole da rispettare, dai principi del progetto:
- Nessuna probabilità o percentuale (sarebbe una precisione falsa). Avviso prudente a conteggio, per esempio «3 segnali su 4 fuori dalla tua norma da 2 notti».
- Soglie e pesi non inventati: si validano sul tuo storico e si calibrano con il tuo riscontro («ero malato / no»), con una domanda nella coda dei feedback.
- Servono prima almeno alcune settimane di dati di ogni segnale, altrimenti non c'è una norma personale. Prima di tutto verificare quali segnali arrivano davvero (diagnostica).
- Respirazione e temperatura si misurano solo dentro la sessione di sonno (fatto).
- Ogni novità visibile deve avere anche un'azione del Coach con conferma.

## Scartato di comune accordo (nessuna influenza sull'uso)

- Indicatore di copertura dei dati cardio.
- Test automatico sul consenso Salute del prompt del Coach (richiede di estrarre il prompt dal ViewModel).
