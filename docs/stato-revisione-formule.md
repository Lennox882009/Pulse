# Pulse: stato dell'implementazione delle formule, lacune e punti da rivedere

Documento per il revisore delle formule. Aggiornato il 15 dicembre 2026, dopo l'unione in `main` di tutte le pull request (#99-#116). Riferimenti: `docs/formule-spec-v2.md` (spec ricevuta), Step 12 sul Fitbit Air, Step 13 (revisione), catalogo vivo in `docs/formule.md` (con registro delle modifiche per passo), rinvii in `docs/da-fare.md`, principi in `docs/principi-formule.md`.

Contesto: app Android (Kotlin, Jetpack Compose), dati da Health Connect provenienti da un **Fitbit Air** (fascia senza schermo), allenamenti con i pesi da Hevy, interfaccia in italiano. Un solo utente. Nessun dato lascia il telefono per questi calcoli.

## 1. Stato in una pagina

- Gli 11 passi della spec, lo Step 12 (Fitbit Air) e lo Step 13 (sei blocchi, 13a-13f) sono implementati e **uniti in `main`** (18 pull request, merge commit). Test unitari, lint e build sono verdi su `main`.
- **Nessuna prova su dispositivo.** Tutto è verificato solo con test unitari e build in CI. Vale soprattutto per la migrazione del database (versione 10 → 11, ora con colonne e tabelle in più), per le schermate e per la lettura dei dati reali del Fitbit Air.
- Ultima release pubblicata al momento della scrittura: v1.0.20, quindi **nulla di questo è ancora sul telefono dell'utente**.
- Con lo Step 13 la **calibrazione V2 è accesa di base** (spenta: valori grezzi, la V1 non si applica più). Le correzioni restano a zero sotto 5 voti effettivi.
- Tutte le costanti non derivate da uno studio sono dichiarate come **scelte** (euristica) in `docs/formule.md`.

## 2. Che cosa è stato fatto

| Passo | PR | Contenuto |
|---|---|---|
| 1 | #99 | Test di regressione con i valori di partenza e catalogo `docs/formule.md` |
| 2 | #100 | Soglie uniche (fasce Recupero 34 e 67), metadati di sufficienza, messaggi esatti |
| 3 | #101 | Un solo helper per zone cardio e deduplica dei campioni; Zona 1 dal 50 % della FC massima |
| 4 | #102 | Coda feedback locale (max 10 domande e 300 s al giorno), migrazione Room 10 → 11 con test sullo schema |
| 5-6 | #103, #104 | Motore di calibrazione v2 per categoria; interruttore di attivazione |
| 7 | #105 | Piano sonno senza dati (orario standard dichiarato); domanda sulla qualità del sonno (solo raccolta) |
| 8 | #106 | Domanda sul dolore muscolare (DOMS) e messaggio «nessun carico recente» |
| 9 | #107 | Tolto il doppio conteggio calorie; tendenza del peso; giorni di diario completi |
| 10 | #108 | Effetto standardizzato con intervallo; avviso «variazione rispetto alla baseline»; «dati insufficienti» |
| 11 | #109 | Azioni del Coach con conferma; controllo privacy; `docs/da-fare.md` |
| 12 | #110 | Fitbit Air: HRV solo notturna (sonno >= 180 minuti), temperatura come scostamento, sincronizzazione di 7 giorni, extra calorie dell'orologio spento |
| 13a | #111 | DOMS fuori dai calcoli (solo informazione); categoria GIORNATA tolta (sforzo di giornata = somma dei carichi calibrati); tre colonne nuove (respirazione, scostamento temperatura, SpO2) nello storico, lette da Health Connect e collegate agli avvisi; diagnostica degli ultimi 7 giorni |
| 13b | #112 | Insight con bootstrap a blocchi di 3 giorni, intervallo corretto per 3 confronti (98,3 %), minimo 7 giorni per gruppo; «Evidenza rilevante» solo con \|g\| >= 0,35 e intervallo senza zero |
| 13c | #113 | Sforzo dei pesi dalle serie di Hevy: ibrido 0,60 serie + 0,40 battito (battito su >= 50 % della seduta), oppure solo serie con etichetta «Cardio mancante (stima da serie Hevy)» |
| 13d | #114 | Baseline HRV con media mobile esponenziale e restringimento; sotto 5 notti nessuna componente HRV |
| 13e | #115 | Calibrazione V2 accesa di base; mappa del voto atteso adattiva; etichette sotto i tasti 1-5; chip grezzi/calibrati sui grafici; avviso una tantum sull'obiettivo |
| 13f | #116 | Interruttori «giornata completa / incompleta» (nuova tabella nel database); peso con media mobile; fabbisogno osservato con confidenza e carta di conferma; azioni del Coach `DIARIO_GIORNATA` e `TDEE_AGGIORNA` |

## 3. Punti del documento precedente ora risolti

- Sforzo meccanico dei pesi senza battiti e etichetta «cardio mancante»: fatti (13c).
- Respirazione, temperatura e SpO2 salvate e collegate agli avvisi: fatto (13a); resta da vedere se il Fitbit Air le invia.
- Indicazione di versione sui grafici: chip «Valori ricalibrati sul tuo profilo (V2)» con confronto sui grezzi (13e).
- Categoria GIORNATA (scostamento dalla spec): tolta (13a).
- DOMS che modificavano i tempi per muscolo: ora solo informazione (13a).
- Intervallo bootstrap con giorni indipendenti e tre confronti senza correzione: bootstrap a blocchi e correzione (13b).
- «Segna il giorno come completo» e aggiornamento del fabbisogno: fatti, con conferma dell'utente (13f).
- Baseline HRV con mediana e deviazione standard su 28 giorni: media mobile esponenziale con restringimento (13d).
- Mappa del voto atteso solo fissa: adattiva (13e).

## 4. Che cosa NON è stato fatto, e perché

1. **SpO2 dal Fitbit Air.** Si pensa che Health Connect non la riceva. Da verificare con la diagnostica sul telefono; poi cercare un'alternativa (per esempio l'API web di Fitbit, con accesso e autorizzazione). In `docs/da-fare.md`.
2. **Avviso combinato di possibile malattia** (respirazione, temperatura, SpO2, eventualmente frequenza a riposo e HRV). Idea dell'utente, rimandata finché non si sa quali segnali arrivano e si ha qualche settimana di storico. Senza percentuali, con soglie validate sul suo storico e domanda di riscontro. In `docs/da-fare.md`.
3. **Respirazione e temperatura solo nel sonno.** Oggi sono medie dell'intero giorno; per confrontarle meglio converrebbe restringerle alla sessione di sonno.
4. **Correzione ±5 sul punteggio del sonno** citata nello Step 12: non esiste. La domanda sul sonno raccoglie risposte ma non modifica nulla.
5. **Indicatore di copertura dei dati cardio** e **test automatico sul consenso Salute del Coach**: scartati di comune accordo con l'utente (nessuna influenza sull'uso).
6. **Obiettivi calorici già salvati**: non si correggono automaticamente. Chi li aveva salvati prima vede un avviso una tantum, ma il valore non cambia.
7. **Domande della sera e sull'alimentazione** nella pagina Feedback: ci sono solo mattina, allenamento, sonno e DOMS.
8. **Prova sul telefono** di migrazione, schermate, domande e lettura dei dati reali.

## 5. Costanti e scelte da rivedere (tutte euristiche, non validate)

- **Sforzo dei pesi (13c).** Peso di una serie w = 0,5 + 0,7 (RPE − 6)/4 limitato a 0,4-1,3 (RPE 6-10), altrimenti 1,15 cedimento / 0,90 drop set / 0,85 normale; TRIMP_mecc = 6,5 S + 0,35 D (D = minuti, 10-120); mix 0,60 serie + 0,40 battito se il battito copre >= 50 % della seduta (buchi <= 5 minuti). Il «gemello» di Health Connect arrivato dopo rende ibrida una seduta solo-serie con copertura presa per piena (limite noto).
- **Baseline HRV (13d).** alfa = 2/29, sigma0 = 0,15, prior 7 notti, minimo 0,06; meno di 5 notti nessuna componente HRV; 5-13 preliminare; da 14 stabile. Finestra di lettura di 28 giorni.
- **Calibrazione (5, 13e).** Prior τ = 0,15 (log) e 6 punti (Recupero), σ = 0,35 e 18 punti; limiti ln 0,8 … ln 1,25 e ±10 punti; emivita dei voti 90 giorni; residui limitati a ±2 MAD; nessuna correzione sotto 5 voti effettivi; rampa (ESS − 4)/8.
- **Mappa del voto atteso.** M0: sforzo 3/6/10/14/18, recupero 10/30/50/70/90. Adattiva solo con N_eff >= 10 e dispersione dei voti >= 0,35, lambda = (N_eff − 10)/20 fino a 0,5, ancorata a v = 3 e dentro l'intervallo di M0. La mappa di partenza resta il punto più debole: tutto dipende da una scala fissata a mano.
- **Insight (13b).** Bootstrap a blocchi L = 3, 1000 ricampionamenti, seme fisso; 7 giorni per gruppo; soglia \|g\| >= 0,35; intervallo 98,3 %. I blocchi seguono l'ordine dei giorni dentro ciascun gruppo.
- **Diario e fabbisogno (13f).** Giorno completo: >= 0,65 x metabolismo a riposo e (voci in 2 fasce a >= 4 ore, oppure >= 3 alimenti); soglia di 800 kcal senza profilo. Peso: alfa 0,15, finestra 28 giorni, 10 pesate su 18 giorni, 16 giorni completi; confidenza alta da 22 giorni completi e 12 pesate; TDEE arrotondato a 25 kcal; proposta con confidenza alta per 7 giorni di fila e differenza >= 100 kcal, passo <= 100, <= 300 in 28 giorni. Il riferimento non segue le modifiche manuali delle calorie.
- **Soglie, zone cardio, HRV notturna (>= 180 minuti), baseline per gli avvisi** (z robusto >= 3, almeno 7 giorni): come nel catalogo `docs/formule.md`.

## 6. Verifica e limiti

- Test JUnit nel repository: valori fissati per le formule, confini delle soglie, zone, coda feedback, schema Room contro l'esportazione (comprese le nuove colonne e la tabella del diario), motore di calibrazione, mappa adattiva, sforzo meccanico, baseline HRV (ricorsione calcolata a mano), tendenza del peso, completezza del giorno, passi del fabbisogno, effetto standardizzato, azioni del Coach.
- CI (test, lint, build) verde su `main`. Il solo passaggio che a volte fallisce è il caricamento dell'APK, per limiti di spazio degli artefatti, non per errori del codice.
- **Non verificato su telefono:** migrazione, schermate, domande, HRV reale, sincronizzazione, diagnostica, quali segnali invia davvero il Fitbit Air.
- I fatti sul Fitbit Air dello Step 12 (campionamento, API chiuse, calorie sottostimate, una HRV a notte, temperatura come scostamento) non sono stati controllati.

## 7. Privacy e backup

- I calcoli sono locali. Nel database (versione 11, incluso nel backup) ci sono `feedback_items`, `feedback_daily_budget`, `diary_day_flags` e le nuove colonne (`respiratoryRate`, `skinTempDelta`, `spo2`, `strainSource`). Le nuove impostazioni (calibrazione, avviso una tantum, aggiornamenti del fabbisogno) stanno nelle impostazioni già salvate nel backup, che esclude le chiavi API (Hevy e Gemini sono cifrate).
- Il Coach (Gemini) riceve riepiloghi: stato della calibrazione, domande aperte, tendenza del peso e diario, proposta sul fabbisogno. I dati di Salute restano dietro il consenso esistente; il riepilogo del dolore muscolare è dietro quel consenso. Il controllo è manuale, senza test automatico.
- Tutte le azioni del Coach per queste funzioni passano da una carta di conferma.

## 8. Domande per il revisore

1. La mappa fissa del voto atteso è difendibile? Esiste un modo migliore di impararla (per esempio una regressione ordinale), senza peggiorare con pochi voti?
2. Le costanti dello sforzo meccanico (6,5, 0,35, 0,60/0,40, pesi RPE) hanno una base? Come validarle sui dati reali, per esempio con i voti dell'utente?
3. Con la sola HRV notturna del Fitbit Air, il restringimento (sigma0 0,15, prior 7 notti) e la media mobile con alfa 2/29 sono adeguati?
4. Il fabbisogno osservato: 7700 kcal/kg, finestra di 28 giorni e le soglie 16/22 giorni sono accettabili? Che trattamento per liquidi e giorni di diario incompleto?
5. Per l'avviso combinato di malattia: quali segnali e quali regole prudenti sono sostenibili senza probabilità, e come validarle con il riscontro dell'utente?
6. Quali costanti di questo documento andrebbero tolte dal calcolo e tenute solo come informazione?
