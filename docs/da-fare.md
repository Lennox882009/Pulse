# Da fare

Elenco delle cose rimandate di proposito. Aggiornato il 21 dicembre 2026.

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

## Nuovo Storico anche per le altre statistiche

Chiesto dall'utente il 31 dicembre 2026. Lo Storico degli allenamenti (periodo settimana, mese o anno, calendario del mese, totali e confronto col periodo prima) è la prima prova: dopo che l'utente l'ha usato sul telefono, va portato anche agli storici di sonno, peso, passi, alimentazione e delle altre statistiche, che oggi usano ancora la vecchia vista a barre da scorrere di lato.

## Piano: schermate ispirate a Bevel (16 dicembre 2026)

Idee prese da schermate di Bevel che piacciono. Layout e idee sì; mascotte e tessera «Pro» no. Ogni passo è una PR separata, con CI verde e unione solo su conferma.

**Passo 1: Monitor della salute (fatto in PR, da provare sul telefono)**
- Sei riquadri: respirazione, frequenza a riposo, HRV, SpO2, temperatura, sonno. Ognuno ha valore, una parola («Più elevato», «Normale», «Più ridotta») e una barra con la posizione rispetto alla tua norma.
- Posizione: schermata Oggi, abbastanza in alto. Da valutare la possibilità di riordinare i riquadri di Oggi.
- Confronto con la norma: stessi 28 giorni e stesso z robusto dell'avviso di malattia, così i due non si contraddicono.
- Dati: oggi HRV, frequenza a riposo e sonno. Respirazione, SpO2 e temperatura mostrano «Nessun dato» fino al Fitbit Air.
- Un tocco su un riquadro apre il grafico dei 28 giorni con la fascia normale.
- Le soglie delle parole sono valori scelti e vanno dichiarate in `docs/formule.md`; si calibrano sul riscontro solo dove esiste.
- Azione del Coach: scegliere quali riquadri mostrare e in che ordine, con scheda di conferma.
- Test sulla classificazione delle parole (fatti). Riordino: nelle Impostazioni e dal Coach; un trascinamento direttamente in Oggi resta da valutare.

**Passo 2: giudizi del sonno (fatto in PR, da provare sul telefono)**
- Sei giudizi con parola e barra: durata, riduzione della frequenza cardiaca, REM, profondo, efficienza, continuità.
- Cinque livelli (Ottimo, Adeguato, Sufficiente, Mediocre, Scarso) nella pagina Sonno. Soglie e origine in `docs/formule.md` (passo 16). Le fonti degli studi citati a memoria vanno riverificate quando si ha tempo.

**Passo 3: grafico notturno con linguette (fatto in PR, da provare sul telefono)**
- Sotto le fasi del sonno, linguette FC / HRV / respirazione / SpO2. FC e HRV dalla notte; le altre due quando arrivano i dati notturni. Una linguetta senza misure lo dice. Il grafico mostra le misure della sessione di sonno con una linea mobile su 7 punti; nessun valore nuovo entra nei calcoli.

**Passo 4: Cardio (fatto in PR, da provare sul telefono)**
- Schede Durata attività, Energia attiva (mese contro mese scorso), VO2 max e calo della FC dopo l'allenamento nella pagina Sport; barra delle zone su ogni allenamento. Zone di frequenza e Focus cardio come schede di riepilogo: non richiesti per ora.

**Alla fine:** i tag li crea l'utente (l'ultimo al 21 dicembre è la v1.0.29, provata sul telefono). Da riguardare sul telefono: widget (anche dopo chiusura e riapertura dell'app; la Diagnostica ha un registro dei passaggi dei widget), scheda Hevy, Diagnostica e Monitor. Poi arriva il Fitbit Air.

## Scartato di comune accordo (nessuna influenza sull'uso)

- Indicatore di copertura dei dati cardio.
- Test automatico sul consenso Salute del prompt del Coach (richiede di estrarre il prompt dal ViewModel).
