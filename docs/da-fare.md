# Da fare

Elenco delle cose rimandate di proposito. Aggiornato il 15 dicembre 2026.

## Segnali extra negli avvisi sulla baseline

Fatto nel passo 13a (colonne nello storico, lettura da Health Connect, avviso sulla baseline). Resta da verificare sul telefono, con la diagnostica, se il Fitbit Air passa davvero questi dati.

## SpO2: trovare un modo per farla arrivare

Si pensa che Health Connect non riceva la saturazione di ossigeno dal Fitbit Air. Prima si controlla la riga «Saturazione di ossigeno» della diagnostica (Impostazioni, ultimi 7 giorni). Se è a 0, cercare un'alternativa (per esempio l'API web di Fitbit, che richiede un accesso con account e una nuova autorizzazione) e verificare cosa espone davvero il dispositivo. Nel frattempo la colonna resta nello storico, vuota, e non dà errori.

## Avviso combinato di possibile malattia (respirazione, temperatura, SpO2)

Idea: avvisare prima di una malattia quando più segnali si spostano insieme rispetto alla norma personale. I tre parametri sono frequenza respiratoria, scostamento della temperatura cutanea e SpO2, eventualmente insieme a frequenza a riposo più alta e HRV più bassa.

Regole da rispettare, dai principi del progetto:
- Nessuna probabilità o percentuale (sarebbe una precisione falsa). Avviso prudente a conteggio, per esempio «3 segnali su 4 fuori dalla tua norma da 2 notti».
- Soglie e pesi non inventati: si validano sul tuo storico e si calibrano con il tuo riscontro («ero malato / no»), con una domanda nella coda dei feedback.
- Servono prima almeno alcune settimane di dati di ogni segnale, altrimenti non c'è una norma personale. Prima di tutto verificare quali segnali arrivano davvero (diagnostica).
- Probabilmente conviene misurare respirazione e temperatura solo dentro la sessione di sonno (oggi sono medie dell'intero giorno).
- Ogni novità visibile deve avere anche un'azione del Coach con conferma.

## Scartato di comune accordo (nessuna influenza sull'uso)

- Indicatore di copertura dei dati cardio.
- Test automatico sul consenso Salute del prompt del Coach (richiede di estrarre il prompt dal ViewModel).
