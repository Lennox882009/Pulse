# Formule e punteggi di Pulse

Documento vivo: elenca ogni calcolo dell'app, da quali dati dipende, con quali numeri e se il numero ha una base (studio) o è stato scelto a mano. **Ogni modifica a una formula aggiorna questo file nello stesso PR** (regola del progetto). Le regole generali stanno in `docs/principi-formule.md`; il piano di refactoring è in `docs/formule-spec-v2.md`. I valori attuali sono bloccati dai test in `FormulaBaselineTest`.

Legenda origine: **[studio]** riferimento noto; **[scelto]** valore scelto a mano, senza base verificabile; **[calibrato]** si adatta ai voti dell'utente.

Ultimo aggiornamento: 13 dicembre 2026 (stato dopo la release v1.0.20, prima dei passi della spec v2).

## Registro delle modifiche

| Data | Passo spec v2 | Cosa è cambiato | Valori che cambiano per l'utente |
| --- | --- | --- | --- |
| 13 dic 2026 | 1 | Test di regressione dei valori attuali e questo documento | nessuno |
| 13 dic 2026 | 2 | Soglie 34/67 in un'unica fonte (`PulseThresholds`); tipi `EstimateMetadata` con messaggi su sufficienza dei dati; la schermata Oggi mostra se il Recupero è ancora standard | nessun valore; cambia il testo sotto il Recupero (conteggio voti 0/5…) |
| 13 dic 2026 | 3 | Zone cardio con una sola definizione (`HeartRateZones`) per sforzo e dettaglio allenamento; battiti con lo stesso istante contati una volta | Dettaglio allenamento: Z1 ora è 50–60 % (prima «sotto il 60 %»), i minuti sotto il 50 % non compaiono più; Z2–Z5 invariate. Lo sforzo non cambia, salvo battiti duplicati. Gli allenamenti più vecchi di 30 giorni, già salvati, restano con le vecchie zone |
| 13 dic 2026 | 4 | Coda del feedback: pagina unica con le domande aperte (voto del mattino e voto agli allenamenti), tetto di 10 domande e 5 minuti al giorno, scadenze, «più tardi / non ricordo / salta». Nuove tabelle nel database (versione 11) | nessun valore. I voti restano dove erano e calibrano come prima |
| 13 dic 2026 | 5 | Motore di calibrazione v2 per categoria (pesi, cardio, altri sport, sforzo della giornata, recupero), calcolato sempre dai voti attivi; in Impostazioni «Cosa ho imparato» con «Azzera» per categoria. **Solo mostrato: non cambia ancora nessun valore** (l'attivazione è il passo 6) | nessuno |
| 13 dic 2026 | 6 | Interruttore «Usa la calibrazione per categoria» (spento di base): acceso, ogni allenamento usa il fattore della sua categoria, lo sforzo del giorno quello di «Sforzo della giornata», il Recupero lo spostamento v2 (±10). Il valore standard resta sempre nel dettaglio; spegnendo si torna al v1 | solo se acceso: sforzo, Recupero, storico |
| 14 dic 2026 | 7 | Piano sonno: senza notti registrate negli ultimi 7 giorni mostra l'orario standard dichiarato come tale (prima la scheda spariva); nota fissa «stima basata su obiettivo, sonno registrato e primo evento; la compensazione è indicativa». Nuova domanda facoltativa «Com'è stato il sonno?» (1-5, una al giorno, dopo una notte registrata finita oggi), solo raccolta in prova | scheda «Stanotte» senza dati; punteggio sonno invariato |
| 14 dic 2026 | 8 | Muscoli: senza carichi recenti dice «Nessun carico muscolare registrato di recente» (non «riposato»). Nuova domanda DOMS 0-5 sul muscolo più lavorato (24-72 h dopo, max 2 visibili, mai su muscoli con infortunio). Tempi di recupero per muscolo corretti dai DOMS **solo se la calibrazione per categoria è accesa** | testo della mappa muscoli; con interruttore acceso, tempi per muscolo |
| 14 dic 2026 | 9 | Nutrizione: tolto il doppio conteggio (media 300 kcal/seduta nella base + bonus allenamento): i nuovi setup con «Seguono l'allenamento» acceso calcolano la base senza allenamenti; per le basi già con la media, il bonus la toglie. Tendenza del peso con retta ai minimi quadrati su 28 giorni (min. 14 pesate su 10 giorni). Stima del fabbisogno osservato dal diario, solo in prova | obiettivi calorie dei nuovi setup; giorni di allenamento/riposo se la media è nota |
| 14 dic 2026 | 10 | Insight: ogni correlazione mostra l'effetto standardizzato g di Hedges con intervallo bootstrap e la frase «non dimostra la causa»; minimo 5 giorni per gruppo (prima 4 in due casi). Nuovo avviso informativo «Variazione rispetto alla tua baseline» (solo se due gruppi di segnali diversi sono fuori dal solito, o uno per 3 giorni). «Tutto bene» rinominato «Recupero alto»; senza dati «Dati insufficienti» | testo degli insight; nessuna notifica |
| 14 dic 2026 | 11 | Azioni del Coach (sempre con conferma) per le novità: `FEEDBACK_RISPOSTA`, `CALIBRAZIONE_CATEGORIE`, `CALIBRAZIONE_AZZERA`, oltre a `FEEDBACK_SALTA`; controllo privacy e backup (sotto) | nessun calcolo |
| 14 dic 2026 | 12 | Fitbit Air: HRV solo notturna da sonni di almeno 3 ore (niente HRV di giorno, niente valori ripetuti, giorno senza HRV fuori dalla baseline, messaggio «HRV: dati non ancora sufficienti»); temperatura cutanea solo come scostamento; riletti ogni giorno gli ultimi 7 giorni; extra calorie dall'orologio spento di base (l'obiettivo include la media degli allenamenti) | Recupero dei giorni senza sonno lungo o con HRV solo di giorno; baseline HRV; obiettivi calorici |
| 14 dic 2026 | 13a | DOMS fuori dai calcoli (solo informazione), categoria GIORNATA tolta, tre colonne sensori nello storico | Sforzo di giornata e Recupero muscolare non usano più il dolore segnalato; lo sforzo di giornata somma i carichi già calibrati per categoria |
| 14 dic 2026 | 13b | Statistica degli insight: bootstrap a blocchi di 3 giorni, intervallo corretto per 3 confronti, minimo 7 giorni per gruppo, etichetta «Evidenza rilevante» solo con |g| ≥ 0,35 e intervallo senza zero | meno correlazioni mostrate; testo degli insight |
| 14 dic 2026 | 13c | Sforzo dei pesi anche dalle serie di Hevy: ibrido 0,60 serie + 0,40 battito (se il battito copre almeno metà della seduta), solo serie senza battito, etichetta «Cardio mancante (stima da serie Hevy)» | gli allenamenti di Hevy senza battito non valgono più 0; sforzo di giornata più alto in quei giorni |
| 14 dic 2026 | 13d | Baseline HRV: media mobile esponenziale del log(RMSSD) con restringimento verso una dispersione tipica; la notte del giorno non entra nella propria baseline; meno di 5 notti = nessuna componente HRV con messaggio «in costruzione (X/5 notti)»; 5-13 notti «preliminare» | i valori di Recupero cambiano: la norma segue di più le ultime settimane e la dispersione è meno ballerina; Recupero senza HRV nelle prime 5 notti (prima 3) |
| 14 dic 2026 | 13e | Calibrazione V2 accesa di base (se spenta: valori grezzi, mai più la V1); mappa del voto atteso adattiva (fino a metà, da 10 voti effettivi); etichette 1-5 sotto i tasti; chip «Valori ricalibrati sul tuo profilo (V2)» con confronto coi grezzi; avviso una tantum sull'obiettivo giornaliero | sforzo e Recupero calibrati subito da 5 voti effettivi; la V1 non si applica più; avviso al primo avvio se l'obiettivo era già salvato |
| 14 dic 2026 | 13f | Diario: segno «giornata completa / incompleta» (nuova tabella nella migrazione 10 -> 11) e regola di completezza; tendenza del peso con media mobile (alfa 0,15); fabbisogno osservato con confidenza e carta di conferma (passi da 100 kcal, al massimo 300 in 28 giorni); azioni del Coach DIARIO_GIORNATA e TDEE_AGGIORNA | il fabbisogno osservato cambia (soglie 10 pesate su 18 giorni e 16 giorni completi, arrotondato a 25 kcal); compare una carta che propone un piccolo cambio dell'obiettivo, mai applicato senza conferma |
| 25 dic 2026 | 18 | Giorni di malessere (dal malanno «malessere» fino a 2 giorni dopo la chiusura) fuori da norme personali, calibrazione, correlazioni e domande sui voti | con un malessere registrato: baseline HRV e FC a riposo, Monitor, correzioni da voti e da dolore muscolare possono cambiare; nessun cambiamento senza malesseri registrati |
| 28 dic 2026 | 18b | Dopo un malessere il Recupero aspetta 5 notti sane (HRV) e 3 giorni sani (FC a riposo) invece di calcolarsi col solo sonno | con pochi dati sani: «in calibrazione» al posto di un numero; nessun cambiamento senza malesseri registrati |
| 28 dic 2026 | 18c | La regola dei giorni sani vale anche per «Segnali di affaticamento», fascia della norma nei grafici e fabbisogno osservato | dopo un malessere il fabbisogno osservato riparte da capo (circa 3 settimane); l'avviso di affaticamento chiede sempre 5 giorni di HRV e 3 di FC a riposo nella base, anche senza malesseri |
| 2 gen 2027 | — | Recupero muscolare: il tempo si accumula se alleni un muscolo non recuperato, conta l'abitudine allo sport, il dolore corregge per muscolo e sport; una sola domanda per muscolo | stato dei muscoli, consigli e domanda sul dolore |

## Dati disponibili

| Fonte | Cosa fornisce | Note |
| --- | --- | --- |
| Health Connect (Fitbit Air) | Sonno e fasi, HRV (RMSSD), FC a riposo, battito, passi, calorie attive, allenamenti, distanza, dislivello, percorso | Distanza, dislivello e percorso solo se la corsa parte dal telefono |
| Health Connect, permessi aggiunti il 13 dic 2026 | Frequenza respiratoria, temperatura cutanea, SpO2, calorie totali, VO2max, piani, velocità, massa grassa e magra | Solo lettura e diagnostica in Impostazioni: nessun calcolo li usa |
| Hevy | Esercizi, serie, ripetizioni, carichi, muscolo principale e secondari | |
| Utente | Cibo, acqua, caffeina, peso, voti, tipi di allenamento, muscoli, malanni, recuperi, obiettivi | |
| Calendario Google | Eventi e allenamenti pianificati | |
| 16 dic 2026 | 14 | Avviso di possibile malattia: frase a conteggio («N segnali su M fuori dalla tua norma da K notti»), una notifica al mattino (dopo le 7, fuori dal silenzio, una al giorno), domanda «stai covando qualcosa?» che registra un malessere o un falso allarme; soglia z 3,0 tarata sulle risposte (3,5 / 2,5). Respirazione, temperatura cutanea e SpO2 lette solo dentro la sessione di sonno | testo del vecchio avviso baseline; con storico già importato respirazione e temperatura cambiano significato (solo notte) alla prossima rilettura |
| 17 dic 2026 | 15 | Monitor della salute in Oggi: sei riquadri (respirazione, FC a riposo, HRV, SpO2, temperatura, sonno) con valore, parola e barra rispetto alla tua norma dei 28 giorni | nessun punteggio esistente cambia; riquadro nuovo |
| 17 dic 2026 | 16 | Pagina Sonno: sei giudizi sulla notte (durata, riduzione della frequenza cardiaca, REM, profondo, efficienza, continuità) con cinque livelli | nessun punteggio cambia; vista nuova |
| 17 dic 2026 | 17 | Pagina Sport: schede Durata attività, Energia attiva (mese in corso contro mese scorso), VO2 max, calo della FC dopo l'allenamento; barra delle zone su ogni allenamento | nessun punteggio cambia; viste nuove |
| 21 dic 2026 | — | Pisolini riconosciuti a parte: non sono più sommati alla notte né valutati come notte | Sonno e Recupero non includono più i pisolini; i totali descrittivi del sonno li includono |
| 22 dic 2026 | — | Pause tra sessioni di sonno: veglia fino a 30 min, domanda fino a 120, poi riposi separati | La notte spezzata si ricompone; la pausa conta come veglia |
| 22 dic 2026 | — | Recupero muscolare: base unica di 48 h, serie pesate per durezza, via il fattore del Recupero del giorno, dolore mattina e sera che corregge i tempi dopo 5 episodi | stato dei muscoli (piccoli più lunghi, grandi più corti); nuove domande e notifiche |
| 24 dic 2026 | — | Ossigeno nel sangue anche da Google Health (facoltativo), solo per le notti senza misure in Health Connect | nessun punteggio cambia; grafico della notte, Monitor e avviso di malattia possono avere l'ossigeno |

FC massima = Tanaka (208 − 0,7 × età) **[studio]**, salvo valore inserito dall'utente.

## Sonno, 0–100 (`Scores.sleepScore`)

```
D = min(1, dormito / obiettivo)
E = clamp((dormito / a_letto − 0,6) / 0,3)
R = min(1, (profondo + REM) / (0,4 × dormito))
con fasi:    S = 100 × (0,5 D + 0,2 E + 0,3 R)
senza fasi:  S = 100 × (0,75 D + 0,25 E)
```

Pesi, soglie di efficienza e quota 40 % **[scelti]**. Le fasi di un braccialetto da polso sono stime.

## Pisolini (`SleepSessions`)

**Riconoscimento automatico [scelto].** È un pisolino la sessione che rispetta entrambe le condizioni: inizio nell'intervallo locale [10:00, 20:00) (10:00 inclusa, 20:00 esclusa) e durata dormita maggiore di 0 e non oltre 180 minuti. La durata dormita esclude la veglia quando ci sono le fasi; senza fasi (o senza nessuna fase di sonno) è l'intera sessione. Si usa il fuso orario del telefono. Sono soglie euristiche scelte a mano, **non criteri clinici**.

**Pause tra due sessioni [scelte].**

| Pausa | Cosa succede |
| --- | --- |
| fino a 30 min | stessa notte, la pausa conta come veglia (senza chiedere) |
| oltre 30 e fino a 120 min | Pulse chiede «veglia o due riposi?» (scheda in Sonno e in Oggi, notifica al mattino se quelle del mattino sono accese, azione del Coach); finché non c'è risposta vale come veglia |
| oltre 120 min | due riposi separati (senza chiedere) |

La notte unita va al giorno in cui finisce l'ultimo pezzo, anche se il primo finisce prima di mezzanotte. Tra i blocchi dello stesso giorno la notte è quello con più sonno (non un pisolino, almeno 60 minuti); gli altri sono riposi a parte e nei calcoli valgono come i pisolini. Due pisolini non vengono mai uniti tra loro. La pausa vale come veglia in efficienza e continuità.

| Dove | Pisolini |
| --- | --- |
| Punteggio Sonno e suo storico, giudizi del sonno, FC nel sonno, respirazione, temperatura, SpO2, HRV notturna | esclusi |
| Piano del sonno (debito, ora di letto), avviso «Poco sonno», Monitor della salute, correlazioni | esclusi: il pisolino non sostituisce la notte |
| Recupero | nessun effetto diretto (formula e pesi invariati) |
| Totali descrittivi: grafico dei 7 giorni e storico del Sonno, «Sonno medio» (settimana, 30 giorni, report mensile) | inclusi (anche i riposi separati), con dicitura che lo dice |

- **Perché nessun bonus al Recupero.** Un pisolino può aiutare vigilanza e stanchezza, ma niente dimostra un effetto quantificabile sul Recupero calcolato da Pulse: un +2 o +3 sarebbe una costante arbitraria (vedi `principi-formule.md`). Nessuna penalità, per lo stesso motivo. HRV, FC a riposo e gli altri segnali continuano a contare con le regole di sempre.
- **Solo pisolini.** Il giorno è come senza notte: nessun punteggio Sonno (non 0/100), il Recupero usa gli altri segnali disponibili, il giorno non entra nelle baseline notturne né nelle medie del sonno. Il grafico dei 7 giorni mostra la barra del pisolino.
- **Obiettivo.** Nelle medie a 30 giorni il confronto con l'obiettivo resta sulla sola notte; nel grafico la barra si colora in pieno solo se la notte da sola lo raggiunge.
- **Doppioni.** Pisolini sovrapposti (due app) si contano una volta; il tempo già dentro una notte non si ripete.
- **Limiti.** La risposta su una pausa non si può cambiare; le domande riguardano solo gli ultimi 3 giorni. Chi fa i turni può vedere pezzi di sonno diurno classificati come pisolini. Senza fasi, la veglia a letto conta come dormito. I giorni già salvati si correggono solo se vengono riletti (ultimi 7 giorni, modifiche in Health Connect o importazione).

## Google Health (solo lettura)

Da Google Health API si leggono i **brevi risvegli** e i minuti per addormentarsi, che Health Connect non passa. Si mostrano nella pagina Sonno e al Coach; **non entrano in nessun punteggio**. L'API non dà il punteggio del sonno di Google e Google non ne pubblica i pesi: prima di usare questi dati si confrontano per qualche settimana con il punteggio di Google. Il punteggio di Google si può annotare a mano nella pagina Sonno (disattivabile nelle Impostazioni): resta accanto ai dati della notte e non entra in nessun calcolo. «Copia il confronto» aggiunge la risposta 1-5 a «Com'è stato il sonno?» di quella mattina (`voto_sonno`) e la nota scritta sotto (`nota_sonno`).

Con un permesso a parte, attivabile nelle Impostazioni, si legge anche l'**ossigeno nel sangue** (ultimi 14 giorni). Vale solo per le notti in cui Health Connect non ha misure, con gli stessi limiti (80-100 %): entra dove entrava già l'ossigeno di Health Connect (grafico della notte, Monitor della salute, avviso di malattia) e in nessun punteggio. I valori dei giorni già salvati si aggiornano per gli ultimi 7 giorni.

## Recupero, 0–100 (`Scores.recovery`, `Baselines`)

- HRV del giorno: media delle misure RMSSD nella finestra della sessione di sonno; altrimenti mediana del giorno.
- FC a riposo: mediana del giorno; altrimenti 5° percentile del battito nel sonno (almeno 10 campioni).
- Baseline: 28 giorni precedenti (giorno in esame escluso). HRV = exp(mediana dei ln HRV), FC = mediana; almeno 3 giorni ciascuna. σ = deviazione standard dei ln HRV.
- Il punteggio compare con almeno 7 giorni di dati.

```
C_HRV = clamp(0,5 + (ln HRV − ln HRV_base) / (4 σ))      (senza σ: 0,5 + (HRV/base − 1) × 1,67)
C_RHR = clamp(0,5 + 5 × (RHR_base − RHR) / RHR_base)
C_S   = sonno / 100
Recupero = 100 × (0,5 C_HRV + 0,25 C_RHR + 0,25 C_S) / somma dei pesi presenti
```

HRV su scala logaritmica contro la propria baseline: prassi generale **[studio]**. Pesi, fattori 4σ / 1,67 / 5, finestre **[scelti]**. Etichette: ≥ 67 «Ottimo», 34–66 «Discreto», < 34 «Basso» **[scelte]**, definite una sola volta in `PulseThresholds` e usate da etichetta, colore, obiettivo di sforzo, tempi dei muscoli, consiglio di Oggi e notifica di stimolo.

Sufficienza (`EstimateInfo.recovery`): con meno di 7 giorni di dati il Recupero non compare e si mostra «Dati non ancora sufficienti (X/7)»; con baseline attiva ma meno di 5 voti del mattino resta il valore standard e si mostra «Baseline sensori attiva · Dati feedback non ancora sufficienti (X/5) per calibrazione personale»; da 5 voti «calibrazione iniziale», da 8 «calibrato». Confidenza (bassa, media, alta) da copertura dei segnali e numero di voti, mai dal valore del punteggio. Oggi la correzione personale si applica comunque da 1 voto (vecchia calibrazione, vedi sotto): la soglia dei 5 voti entra in vigore ai passi 5-6.

## Sforzo, 0–21 (`Scores.trimp`, `Scores.strain`)

Peso di zona sulla % della FC massima: < 50 % → 0; 50–60 → 1; 60–70 → 2; 70–80 → 3; 80–90 → 4; ≥ 90 → 5 (TRIMP di Edwards **[studio]**). Ogni campione pesa per il tempo fino al successivo (massimo 5 minuti; 1 minuto per l'ultimo).

```
Sforzo = 21 × (1 − exp(−TRIMP / 200))
```

Curva e costante 200 **[scelte]**. Sforzo del singolo allenamento: solo i campioni della sessione. Sforzo del giorno: tutto il battito dalla mezzanotte. Le zone sono definite una sola volta in `HeartRateZones`: indice 0 = sotto il 50 % (non conta), 1–5 = 50–60, 60–70, 70–80, 80–90, ≥ 90 %; il peso di Edwards è l'indice. Il dettaglio allenamento mostra le zone 1–5. Campioni con lo stesso istante (due fonti) valgono una volta. Non fatto: indicatore di copertura del battito per sessione.

## Calibrazione sui voti **[calibrato]**

Due motori. È **applicato il motore v1** (sotto) finché in Impostazioni non si accende «Usa la calibrazione per categoria»; il **motore v2** è sempre calcolato e mostrato in «Cosa ho imparato». Acceso, il v2 sostituisce il v1 su sforzo dei singoli allenamenti, sforzo del giorno, Recupero e storico.

### Motore v1 (`Calibration`, applicato)

```
w(n) = n / (n + 8)
fattore sforzo = clamp(exp(w × media ln(atteso(voto) / sforzo)), 0,6 … 1,6)       rapporto limitato a 0,4–2,5, solo sforzo ≥ 1
spostamento Recupero = clamp(round(w × media(atteso(voto) − Recupero)), −15 … 15)
```

Sforzo atteso per voto 1–5: 3 / 6 / 10 / 14 / 18. Recupero atteso: 10 / 30 / 50 / 70 / 90. Prior 8 e limiti **[scelti]**. Un solo fattore per tutti gli sport, nessun peso temporale.

### Motore v2 (`CalibrationEngine`, in prova)

Categorie: Pesi, Cardio, Altri sport, Sforzo della giornata (tutti i voti agli allenamenti insieme) e Recupero. Un voto vale solo per la sua categoria (la categoria viene dal tipo di Health Connect, dall'app di origine o dalle parole del titolo). Le tabelle del voto atteso sono le stesse del v1 (restano il punto più arbitrario).

Per ogni categoria: residuo per voto (sforzo: ln(atteso / sforzo), con rapporto 0,4–2,5; Recupero: atteso − Recupero standard), limitato a ±2 MAD (MAD minimo 0,1 in log e 8 punti), peso per età con emivita 90 giorni, un solo voto per allenamento o giorno.

```
a_i = exp(−ln2 × età_giorni / 90)            ESS = (Σa)² / Σa²
precisione = 1/τ² + Σa_i / σ²                μ = (Σ a_i r_i / σ²) / precisione           SD = 1 / √precisione
sforzo: τ = 0,15, σ = 0,35 (log), μ limitato a ln 0,8 … ln 1,25        Recupero: τ = 6, σ = 18 punti, μ limitato a ±10
ESS < 5            → nessuna correzione (valore standard)
ESS ≥ 5            → ramp = clamp((ESS − 4) / 8, 0…1); sforzo × exp(ramp × μ); Recupero + ramp × μ
```

τ, σ, limiti e rampa sono prior tecnici **[scelti]**, non studi: «bayesiano» non vuol dire certo. Il risultato si ricalcola sempre dai voti attivi, quindi «Azzera» (per categoria) esclude i voti precedenti senza cancellarli. Con 8 voti coerenti (sforzo 10, voto 4) il v1 darebbe ×1,18 e +10 punti, il v2 ×1,11 e +5: il v2 è più prudente.
## Obiettivo di sforzo e consiglio (`Scores.strainGoal`, `TodayAdvice`)

Recupero < 34 → 4–8 «leggera»; 34–66 → 8–13 «moderata»; ≥ 67 → 13–18 «impegnativa»; assente → 8–13. Fasce **[scelte]**. Il consiglio aggiunge la nota sonno < 6 h, muscoli pronti o in recupero e zone bloccate da infortuni.

## Stato dei muscoli (`MuscleRecovery`)

Carico per allenamento in «serie efficaci» per muscolo:
- Hevy: 1 per il muscolo principale, 0,5 per ciascun secondario, per ogni serie di lavoro. Carico e ripetizioni non contano.
- Altri sport: tabella sport → pesi per muscolo; serie efficaci = peso × min(10, minuti/10 × intensità), intensità = sforzo/10 limitata a 0,6–1,4. Sport non in tabella ≥ 10 min: si chiede all'utente.

```
T = H × clamp(0,6 + serie/10, 0,6 … 1,6) × F_rec
riposo = Π sui carichi di (1 − clamp(1 − ore_trascorse / T))      affaticamento = 1 − riposo
```

H: 60 h (quadricipiti, femorali, glutei, petto, dorsali, alto e basso dorso), 36 h (bicipiti, tricipiti, avambracci, addominali, polpacci), 48 h (altri). F_rec: Recupero < 34 → 1,25; 34–66 → 1,0; ≥ 67 → 0,9. Tutti **[scelti]**. Stato: < 0,25 «Riposato», < 0,6 «In recupero», altrimenti «Affaticato». «Pronto» = non bloccato, affaticamento < 0,25 e meno di 10 serie in 7 giorni. Le ore rimanenti non si mostrano (principio 3). Infortuni in corso bloccano le zone. Le sessioni di recupero non cambiano il calcolo (principio 5).

## Carico settimanale (`TrainingLoad`)

Somma degli sforzi su finestre di 7 giorni; confronto tra la corrente e la media delle 3 precedenti. Avviso se rapporto > 1 + soglia (default 50 %, 0 = spento) e carico corrente ≥ 6. Volume pesi: avviso analogo con carico corrente ≥ 1000 kg. Idea ispirata al rapporto acuto/cronico **[studio, dibattuto]**; il resto **[scelto]**.

## Avvisi, correlazioni, tendenze (`Insights`) — tutte le soglie **[scelte]**

| Avviso | Condizione |
| --- | --- |
| Recupero basso | almeno 2 degli ultimi 3 giorni con Recupero, tutti < 50 |
| Poco sonno | 3 notti su 3 sotto (obiettivo − 60 min) |
| Affaticamento | FC a riposo ultimi 3 giorni ≥ media giorni −16…−3 + 4 bpm e HRV ≤ 85 % |
| Carico in aumento | vedi sopra |
| Inattività | 0 allenamenti in 7 giorni e almeno 2 nelle 3 settimane prima |
| Caffeina | ≥ 3 giorni su 7 oltre 400 mg |
| Tutto bene | nessun avviso rosso e Recupero medio ≥ 70 |

Correlazioni (120 giorni): confronto di medie tra due gruppi con numerosità e differenza minime, senza test statistico.

## Piano del sonno (`SleepPlanner`)

Debito = somma su 7 giorni di (obiettivo − sonno), non negativo. Extra = debito / 4 arrotondato per difetto a 5 min, massimo 45. Sveglia = abituale (5:00–10:00), anticipata se il primo evento richiede 90 min di preparazione (minimo 4:30). Ora di letto = sveglia − (obiettivo + extra) − 15 min. Tutti **[scelti]**.

## Nutrizione (`GoalCalc`, `GoalAdjust`)

- BMR: Mifflin–St Jeor **[studio]**.
- Fabbisogno = BMR × fattore (1,2 / 1,35 / 1,5) + sessioni a settimana × 300 / 7 **[scelti]**.
- Variazione: dimagrire −275 / −550 / −750 (massimo 20 % del fabbisogno), aumentare +150 / +300 / +450; minimo 1500 / 1200 / 1350 kcal **[scelti, prassi]**.
- Proteine 2,0 / 1,8 / 1,6 g/kg **[in linea con la letteratura]**; grassi 25 %; carboidrati il resto; acqua 35 ml/kg tra 1,5 e 4 L.
- Giorni di allenamento (opzionale): + 60 % delle calorie attive del Fitbit, massimo 600; pesi: + 15 g di proteine.
- **Noto:** le 300 kcal a seduta e il 60 % delle calorie attive contano due volte l'allenamento (da correggere, passo 9).

## Salute e recupero

Malanni, dolori e sessioni di recupero sono registri dell'utente, senza formula. Effetti: zone bloccate nello stato muscolare, nota sul Recupero, etichetta «Durante: infortunio». Nessun effetto numerico, tranne i giorni di malessere qui sotto.

### Giorni di malessere (`SickDays`)

Con la febbre o l'influenza voti e parametri sono alterati: non dicono com'è la tua norma. Un giorno è di **malessere** se cade tra l'inizio di un malanno di tipo «malessere» e **2 giorni dopo la chiusura** **[scelta]**; finché il malanno resta aperto lo sono tutti i giorni dall'inizio. La data di guarigione è quella che scegli (oggi, ieri o un giorno passato, correggibile anche dopo), non quella in cui premi il tasto. Infortuni e altri malanni non contano. Contano solo i malesseri registrati in Salute.

- **Si continuano a mostrare** i valori veri (Recupero, HRV, sonno, grafici).
- **Non entrano** nelle norme personali (baseline HRV e frequenza a riposo del Recupero, Monitor, avviso dei segnali fuori norma, segnali di affaticamento, correlazioni) né nella calibrazione (voti di allenamento e risveglio, dolore muscolare).
- **Non si chiedono** voto del mattino, sforzo percepito, qualità del sonno e dolore muscolare (domande e notifiche); il diario del malanno resta. Un voto dato a mano si salva ma non conta.
- Con un malessere in corso non compare la domanda «stai covando qualcosa?».
- Nel testo «Copia il confronto» le notti di questi giorni hanno la colonna `malessere`.
- Cambiando i malanni, il Recupero degli ultimi 7 giorni si ricalcola; quelli salvati prima restano com'erano.
- **Senza una norma sana niente Recupero.** Se, tolti i giorni di malessere, restano meno di 5 notti sane con HRV o meno di 3 giorni sani di frequenza a riposo (nei 28 precedenti), il Recupero non si calcola: «In calibrazione dopo il malessere». Prima veniva calcolato quasi col solo sonno e poteva risultare 100 (`HealthyNorm`). Un voto del mattino di quei giorni non entra nella calibrazione. Un segnale che il dispositivo non dà non viene richiesto.
- **La stessa regola per le altre statistiche con una norma.** «Segnali di affaticamento»: nella base servono almeno 5 giorni sani di HRV e 3 di frequenza a riposo, e anche gli ultimi 3 giorni si leggono senza quelli di malessere. Fascia «la tua norma» nei grafici: i giorni di malessere si vedono ma non contano; se ne restano meno di 5 sani nel periodo la fascia non compare. Fabbisogno osservato: dopo un malessere negli ultimi 28 giorni contano solo i giorni successivi (cibo e pesate), perché il peso perso da malati falserebbe il conto; la stima torna dopo circa 3 settimane.
- **Consigli.** Il punteggio di Recupero non cambia, ma finché sei malato schermata Oggi, consiglio del giorno, notifiche e Coach dicono di riposare: niente obiettivo di sforzo, niente spinta ad allenarti, niente «puoi spingere», niente proposte di recupero attivo. Dal giorno di guarigione e per i 2 di margine: ripresa leggera (obiettivo 4-8) **[scelta]**. Il Coach vede anche i malesseri chiusi negli ultimi 14 giorni **[scelta]**, solo se condividi con lui i dati di salute.
- **Cosa resta com'è.** Carico di allenamento e volume dei pesi (misurano il lavoro fatto davvero: il rientro dopo una pausa è un aumento reale), medie e tendenze descrittive, soglie assolute del sonno.

**Deciso di non farlo.** La febbre o il malessere non pesano sul punteggio di Recupero: non c'è uno studio che dia un numero, ne tengono conto solo i consigli.

## Feedback e coda delle domande (`FeedbackQueue`, `FeedbackRepository`)

Una sola pagina «Feedback» (scheda in Oggi quando ci sono domande) raccoglie le richieste di voto. Regole:

- Massimo **10 domande** e **5 minuti stimati** (10 secondi a voto) al giorno; conta solo ciò a cui si risponde. «Salta», «Non ricordo» e «Più tardi» non contano come voto e non toccano il budget.
- Ordine: scadenza più vicina, poi priorità (mattino 80, allenamento 70), poi più recente.
- Domanda del mattino: una al giorno dopo le 5, scade a fine giornata, non c'è se il voto è già stato dato.
- Domanda dopo un allenamento: da 10 minuti dopo la fine, solo con sforzo ≥ 1, scade 24 ore dopo la fine (prima 48).
- La pagina Feedback si apre dall'icona in alto in Oggi e dalle notifiche di voto. Oltre ai voti mostra: il tipo degli allenamenti delle ultime 24 ore, «veglia o due riposi?» e il punteggio di Google della notte (se Google Health è collegato e il campo è acceso).
- I voti si salvano dove vivevano già (`RatingStore`) e la calibrazione (sezione sopra) non cambia. Una domanda a cui si risponde altrove (notifica, scheda in Oggi o Sport, Coach) si chiude da sola.
- Non si crea mai due volte la stessa domanda (chiave unica per tipo e origine), anche dopo che è stata chiusa o scaduta.
- Coach: i voti esistenti (`VALUTAZIONE_ALLENAMENTO`, `VALUTAZIONE_MATTINA`) chiudono la domanda; `FEEDBACK_SALTA` la toglie dalla coda.
- Tipi di domanda previsti dalla spec e non ancora attivi: sera, dolore muscolare (passo 8), sport senza tabella (resta nel flusso attuale), nutrizione.

Il database passa alla versione 11 con tabelle `feedback_items` e `feedback_daily_budget`. Poiché la migrazione è scritta a mano, `FeedbackSchemaTest` confronta l'SQL con lo schema che Room genera in compilazione.


## Piano sonno e domanda sulla qualità del sonno (passo 7)

Il piano è invariato: debito = somma dei (obiettivo − sonno) delle ultime 7 notti con dati, mai negativo; extra = debito/4 arrotondato **per difetto** a multipli di 5, massimo 45 min; sveglia abituale tra 05:00 e 10:00 (standard 07:00), anticipata se il primo evento di domani richiede 90 min di preparazione (minimo 04:30); a letto = sveglia − (obiettivo + extra) − 15 min per addormentarsi. Le notti sono contate nel fuso del telefono.

Novità: con 0 notti registrate il piano è l'orario standard senza compensazione e lo dice. La compensazione resta una stima, non «sonno recuperabile».

Domanda «Com'è stato il sonno?»: 1-5, facoltativa, una al giorno, solo se è registrata una notte finita oggi; passa dallo stesso budget del feedback (10 domande, 5 minuti). **La risposta è solo salvata** (con la nota se la scrivi, i minuti dormiti e il punteggio di quella notte) per capire in seguito se il punteggio ti somiglia; non cambia il punteggio. Per la spec servono almeno 5 risposte su più settimane prima di pensare a una correzione, al massimo ±5 punti.


## Muscoli e DOMS

Stima per muscolo, **[scelta]** nei numeri:
```
T = 48 h × clamp(0,6 + E/10, 0,6…1,6) × P × A
T_effettivo = min(120 h, T + 0,5 × ore che mancavano quando è iniziato l'allenamento)
```
- **48 h** per tutti i muscoli (prima 60/36/48 per grandezza, senza una base).
- **E** = serie pesate. A cedimento o RPE ≥ 9,5: 1,25. RPE ≤ 7,5, o 1-3 ripetizioni con peso: 0,75. Altrimenti 1. I muscoli secondari contano metà. Se nessuna serie di Hevy ha RPE o cedimento, vale il voto all'allenamento: 5 → ×1,15, 1-2 → ×0,85. Le serie settimanali (obiettivo 10) contano come prima, non pesate.
- **Accumulo:** allenare un muscolo che non ha recuperato aggiunge metà del tempo che mancava.
- **A, abitudine:** volte in cui quello sport ha lavorato il muscolo nelle 4 settimane prima: 0 → ×1,15, 4 → ×1, 8 o più → ×0,85. Senza 4 settimane di storico, ×1. La direzione (effetto della seduta ripetuta) ha base negli studi **[studio]**.
- **P** = correzione personale dal dolore (sotto) per muscolo e sport, 1 finché non ci sono abbastanza episodi. I pesi (Hevy e forza) sono uno sport, ogni altro tipo di esercizio uno a sé.
- Gli altri sport calcolano il carico come prima e usano la stessa base.
- Il Recupero del giorno non cambia più i tempi (prima ×1,25 o ×0,9, senza una base).
- Il sonno non entra: può ridurre la forza, ma niente dice di quante ore allungare.
- Infortuni: la zona resta bloccata finché il malanno è attivo.

Cosa dicono gli studi (piccoli, soprattutto uomini allenati): il cedimento e il volume rallentano il recupero della prestazione **[studio]**; il dolore rispecchia male il danno muscolare **[studio]**. I valori esatti sono scelti.

Le ore residue non sono mai mostrate (restano dato interno). Senza nessun carico negli ultimi 8 giorni la mappa dice «Nessun carico muscolare registrato di recente».

**Domanda DOMS**: «[Muscolo]: quanto dolore senti?», 0-5, una sola per muscolo, per i muscoli con più serie di ogni allenamento (almeno 3), mattina e sera (orari «Domanda del mattino» e «Diario del dolore») dal giorno dopo, finché rispondi 0 o 1, al massimo 4 giorni. Vale per tutti gli allenamenti fatti prima che il muscolo recuperasse. Mai su un muscolo fermo per infortunio, al massimo 2 visibili insieme, dentro il budget del feedback. Notifica disattivabile.

**P, per muscolo e sport**: un episodio è la serie di allenamenti fatti prima del recupero, con le risposte date.
```
+1  se dopo T faceva ancora male (3-5)
−1  se era passato (0-1) entro 0,75 T
 0  altrimenti; nessun segnale se le risposte non bastano
```
Un episodio con più sport conta per ciascuno in proporzione al carico. Con almeno 5 episodi (somma delle proporzioni) di uno sport su un muscolo: m = media dei segnali (il peso dimezza ogni 90 giorni), rampa = min(1, (n − 4) / 8), P = exp(ln(1,2) × m × rampa), quindi tra ×0,83 e ×1,20 (con 5 episodi al massimo ±2 %, pieno da 12). Si applica con «Usa la calibrazione per categoria» acceso; le risposte sono raccolte comunque.


## Calorie, peso e diario (passo 9)

**Doppio conteggio tolto.** Prima: base = BMR × fattore attività + sedute settimanali × 300 / 7, e nei giorni di allenamento si aggiungeva anche il 60 % delle calorie bruciate (max 600). Ora, con «Seguono l'allenamento» acceso (di base), il setup calcola la base **senza** la media delle sedute (fattore attività 1,2/1,35/1,5 = vita quotidiana fuori dagli allenamenti) e le sedute entrano solo nei giorni in cui ti alleni. Se la base già contiene la media (setup fatto con l'opzione spenta, memorizzata come «baseSessionKcal»), quando l'opzione è accesa la media viene tolta dalla base e il bonus la rimpiazza. Una base scritta a mano non viene toccata. Obiettivi già salvati non cambiano da soli.

**Tendenza del peso.** Retta ai minimi quadrati sulle pesate degli ultimi 28 giorni (una per giorno), solo con almeno 14 pesate su 10 giorni diversi; i valori oltre 3 MAD dalla retta si escludono dal secondo calcolo e si dichiarano. Liquidi e sale muovono il peso: è una tendenza, non un peso previsto.

**Giorno di diario completo:** voci a colazione (prima delle 11), pranzo (11-17) e cena (dalle 17). Un giorno senza voci non vale 0 kcal.

**Fabbisogno osservato (solo in prova).** Con almeno 21 giorni completi su 28 e una tendenza valida: `TDEE osservato = introito medio dei giorni completi − 7700/7 × tendenza (kg a settimana)`, arrotondato a 50 kcal; 7700 kcal/kg è approssimato. Mostrato in Impostazioni → Obiettivi; **non cambia gli obiettivi**. Messaggi: «Dati diario non ancora sufficienti (X/21 giorni completi) — obiettivo standard».


## Insight: statistiche e baseline (passo 10)

**Effetto standardizzato** per le tre correlazioni (caffeina di ieri sopra la mediana vs sonno; allenamento serale vs sonno; sforzo ≥ 14 vs Recupero del giorno dopo):
```
d = (media1 − media0) / s_combinata,   s_combinata = √(((n1−1)s1² + (n0−1)s0²) / (n1+n0−2))
g = d × (1 − 3 / (4(n1+n0) − 9))                       (correzione di Hedges)
IC 98,3 % (Bonferroni per 3 confronti) = percentili 0,83 e 99,17 di 1000 ricampionamenti a blocchi di 3 giorni consecutivi (moving block bootstrap) con seme fisso (stessi dati, stesso risultato)
```
Servono almeno 7 giorni per gruppo; con dispersione nulla non c'è g. Il testo dice «Evidenza rilevante» solo se |g| ≥ 0,35 **e** l'intervallo esclude lo zero; altrimenti «Nessuna associazione chiara: rumore compatibile con zero». I blocchi tengono insieme giorni vicini (che si somigliano): ricampionare un giorno alla volta renderebbe l'intervallo troppo stretto. I blocchi seguono l'ordine dei giorni dentro ciascun gruppo. Resta sempre accanto la differenza in minuti o punti. Sono associazioni nei giorni osservati, non cause.

**Variazione rispetto alla baseline.** Per HRV, frequenza a riposo e durata del sonno (e, quando saranno disponibili, respirazione, temperatura cutanea, SpO2): z robusto `0,6745 × (x − mediana) / MAD` contro i 28 giorni precedenti (giorno valutato escluso), anomalo se |z| ≥ 3; con MAD = 0 si usa lo scarto medio assoluto e, se è zero anche quello, nessun giudizio. Servono almeno 7 giorni (baseline «preliminare» sotto 14); valori fuori da un intervallo plausibile per sensore sono ignorati. HRV e frequenza a riposo contano come un solo gruppo («cuore»). Avviso solo con 2 gruppi diversi anomali nello stesso giorno (oggi o ieri) o 1 segnale anomalo per 3 giorni di fila; testo: «controlla che il dato sia giusto e come ti senti; non è una diagnosi». Elenca i sensori non disponibili. **Nessuna notifica.** Respirazione, temperatura e SpO2 oggi non sono salvate nello storico, quindi non partecipano ancora.

**Dati insufficienti.** Se non c'è nessun altro avviso e negli ultimi 7 giorni ci sono meno di 3 giorni con recupero o sonno, il riepilogo dice «Dati insufficienti per un riepilogo affidabile». «Tutto bene» (recupero medio ≥ 70) ora si chiama «Recupero alto».


## Azioni del Coach, privacy e backup (passo 11)

Ogni funzione nuova ha un'azione nell'interfaccia e una del Coach; il Coach propone, l'utente conferma con una carta (nessuna si applica da sola, c'è un test):

| Funzione | Interfaccia | Coach |
|---|---|---|
| Domande di feedback (voto, sonno, DOMS) | pagina Feedback: rispondi, più tardi, non ricordo, salta | `FEEDBACK_RISPOSTA`, `FEEDBACK_SALTA` |
| Calibrazione per categoria | Impostazioni → «Cosa ho imparato»: interruttore | `CALIBRAZIONE_CATEGORIE` |
| Azzera una categoria | «Azzera» per categoria (i voti restano salvati, smettono di contare) | `CALIBRAZIONE_AZZERA` |
| Obiettivi senza doppio conteggio | Impostazioni → Calcola dalle mie risposte | `OBIETTIVI` (già esistente) |

**Privacy e backup (controllo fatto a mano, non verificato sul telefono):**
- Nessun dato esce dal telefono per questi calcoli: tutto è locale; nessuna chiave API in nessuna nuova tabella o impostazione.
- Le nuove tabelle (`feedback_items`, `feedback_daily_budget`) stanno nello stesso database del backup (versione 11); le nuove impostazioni (`calibrationV2Active`, `calibrationResets`, `baseSessionKcal`) stanno nelle impostazioni già salvate nel backup, che esclude le chiavi API.
- Il Coach riceve solo riepiloghi (stato della calibrazione, domande aperte con id, tendenza del peso e diario); i dati di Salute (malanni, infortuni, sessioni di recupero, zone bloccate) restano dietro il consenso già esistente. Le risposte DOMS non finiscono in nessun prompt.
- Le domande DOMS non partono su muscoli con un infortunio registrato.

**Non fatto:** la «telemetria locale di coverage» della spec (indicatore di copertura dei dati cardio) e un test automatico sul consenso Salute del prompt del Coach (il prompt sta nel ViewModel e non è testabile senza Android).


## Fitbit Air (passo 12)

- **Pesi: finestra di Hevy.** Il battito dei pesi si legge solo tra inizio e fine della seduta di Hevy (`HeartRateZones.clip`); la copia di Health Connect della stessa seduta viene nascosta. Lo sforzo dei pesi si calcola dai minuti nelle zone, non dal picco di seduta (che resta solo un dato mostrato): un singolo picco di 2 secondi sposta lo sforzo di meno di 0,05. La componente «meccanica» di Hevy è nel passo 13c.
- **HRV.** Una sola misura a notte, sul sonno più lungo di almeno 3 ore (`HrvNights`). Sonno più corto o nessuna misura nel sonno: HRV assente, mai stimata, mai presa da giorni prima o da misure di giorno. Il giorno senza HRV non entra nella baseline (che ora si calcola solo su notti valide: i valori di Recupero possono cambiare rispetto a prima). Il Recupero di quel giorno usa solo frequenza a riposo e sonno e lo dice. La Readiness di Google non è importata né usata.
- **Calorie.** Il fabbisogno osservato (passo 9) usa solo peso e diario, mai le calorie dell'orologio. L'extra giornaliero per l'allenamento che si basa su quelle calorie è **spento di base**: l'obiettivo include la media degli allenamenti (300 kcal a seduta / 7). Si può riaccendere in Impostazioni → Obiettivi; in quel caso la media si toglie dalla base (passo 9).
- **Temperatura cutanea** solo come scostamento dalla norma personale (intervallo plausibile −5…+5 °C); SpO2, respirazione e temperatura sono tre segnali indipendenti e opzionali: se mancano, quel segnale non partecipa e non c'è nessun errore né falso allarme. Oggi non sono ancora salvati nello storico (vedi `docs/da-fare.md`).
- **Sincronizzazione.** Solo Health Connect. Una volta al giorno, all'apertura, si rileggono almeno gli ultimi 7 giorni (il Fitbit Air tiene 7 giorni di dati dettagliati). La diagnostica in Impostazioni elenca già permessi e record ricevuti per battito, HRV, frequenza a riposo, sonno, SpO2, respirazione e temperatura cutanea.


## Passo 13a: DOMS, GIORNATA, sensori

- **DOMS** (superato il 22 dic 2026, vedi «Muscoli e DOMS»). La schermata del muscolo mostra «Dolore segnalato: n/5» per 7 giorni. Il Coach lo riceve come riepilogo, solo se il consenso Salute è attivo. Le domande DOMS restano e si salvano.
- **GIORNATA tolta.** Le categorie calibrate sono PESI, CARDIO, ALTRO, RECUPERO. Sforzo di giornata = 21 (1 - exp(-(TRIMP libero + somma f_c * TRIMP_k) / 200)): il carico libero (quello non spiegato dagli allenamenti) non è scalato; ogni allenamento k è scalato dal fattore della sua categoria.
- **Segnali secondari.** Respirazione (media), scostamento della temperatura cutanea (media, -5...+5 °C) e SpO2 (media, 80-100 %) si salvano nello storico giornaliero (colonne nulle nella stessa migrazione 10 -> 11) e alimentano `BaselineAnomaly`; se Health Connect non li ha o manca il permesso la colonna resta nulla, senza errori. Nessuno entra in Recupero o Sforzo.
- **Diagnostica.** Impostazioni -> Diagnostica elenca anche i record degli ultimi 7 giorni per tipo (battito, frequenza a riposo, HRV, sonno, respirazione, temperatura, SpO2, allenamenti).

## Passo 13c: sforzo meccanico dei pesi (Hevy)

Le costanti sono **[scelta]**, non validate da uno studio; si correggono con i voti come ogni altro sforzo.
```
peso serie w = 0,5 + 0,7 (RPE − 6) / 4, limitato a 0,4-1,3   se RPE tra 6 e 10
             = 1,15 (cedimento) | 0,90 (drop set) | 0,85 (normale)   altrimenti
S = somma dei pesi delle serie di lavoro (riscaldamento escluso)
D = durata in minuti, limitata a 10-120
TRIMP_mecc = 6,5 S + 0,35 D
```
- **Caso A** (battito su almeno il 50 % della seduta, con buchi di al massimo 5 minuti): TRIMP = 0,60 TRIMP_mecc + 0,40 TRIMP_cardio; fonte `IBRIDO_HEVY_CARDIO`.
- **Caso B** (battito assente o sotto il 50 %): TRIMP = TRIMP_mecc; fonte `SOLO_MECCANICO_CARDIO_MANCANTE`; etichetta «Cardio mancante (stima da serie Hevy)».
- **Caso C** (seduta di pesi di Health Connect senza serie di Hevy): resta lo sforzo cardio se c'è, altrimenti 0 con l'etichetta «Dati insufficienti (né serie né battiti)».
- Sforzo = 21 (1 − exp(−TRIMP/200)). La fonte è salvata nella seduta (colonna nulla `strainSource`, stessa migrazione 10 → 11). Se più tardi arriva la copia di Health Connect con il battito, una seduta solo-serie diventa ibrida (copertura presa per piena: limite noto).
- Sforzo di giornata: l'allenamento solo-serie non è dentro il battito della giornata, quindi si **somma** (scalato dal fattore della categoria) e non si toglie dal carico libero; quello ibrido segue la regola del passo 13a (può togliere un po' più del suo carico cardio: la sottrazione è limitata a zero).

## Passo 13d: baseline HRV (media mobile e restringimento)

Costanti **[scelta]**: alfa = 2/29, dispersione tipica sigma0 = 0,15, prior 7 notti, minimo 0,06.
```
x_t = ln(RMSSD della notte t)        (solo notti valide: passo 12, sonno >= 180 minuti)
mu_1 = x_1, v_1 = 0
per t >= 2:  delta = x_t − mu_(t−1);  mu_t = mu_(t−1) + alfa delta;  v_t = (1 − alfa)(v_(t−1) + alfa delta²)
sigma_eff = max(0,06, √(((n−1) v + 7 sigma0²) / ((n−1) + 7)))      n = notti valide precedenti
Recupero (HRV) = 0,5 + (ln(HRV di oggi) − mu_(t−1)) / (4 sigma_eff), limitato a 0-1
```
Il Recupero di un giorno usa la baseline calcolata **prima** di quella notte. Con meno di 5 notti valide la componente HRV non c'è (pesi ridistribuiti, come per l'HRV mancante) e l'app scrive «Baseline HRV in costruzione (X/5 notti)»; da 5 a 13 notti la baseline è «preliminare», da 14 «stabile». La mediana su 28 giorni e la deviazione standard semplice non si usano più per l'HRV. I giorni senza notte valida non contano come notti. Si usano le notti lette da Health Connect (finestra di 28 giorni): una finestra più lunga sarebbe possibile ma non è stata cambiata.

## Passo 13e: calibrazione V2 di base, mappa adattiva, etichette

- **Interruttore** «Applica calibrazione personale (V2)»: acceso di base. Spento, sforzo e Recupero sono **grezzi** (scala standard); la calibrazione V1 (fattore unico) non si applica più da nessuna parte e resta solo nei test di regressione. Le correzioni restano a zero sotto 5 voti effettivi.
- **Chip** sui grafici di Sforzo e Recupero quando la calibrazione è accesa e almeno una categoria ha 5 voti effettivi: «Valori ricalibrati sul tuo profilo (V2). Tocca per confrontare i grezzi»; un tocco passa ai valori grezzi, un altro torna ai calibrati.
- **Mappa del voto atteso adattiva.** Di partenza M0: Sforzo 3 / 6 / 10 / 14 / 18, Recupero 10 / 30 / 50 / 70 / 90. Con N_eff < 10 voti effettivi, o dispersione dei voti s_v < 0,35, si usa M0. Altrimenti lambda = limitato(0, 0,5) di (N_eff − 10)/20 e
```
M_rel(v) = M0(3) + (v − 3) / s_v × s_y             (centrata su v = 3 e M0(3), non sulle medie)
M(v) = (1 − lambda) M0(v) + lambda × limitato(M_rel(v), min M0, max M0)
```
  dove s_v e s_y sono la dispersione (pesata per età) dei voti e dei valori standard della stessa categoria. Costanti **[scelta]**. Il resto del motore (tau, sigma, MAD, rampa (ESS − 4)/8) non cambia.
- **Etichette** sotto i tasti 1-5. Sforzo: «1 Molto leggero · 2 Leggero · 3 Moderato · 4 Duro · 5 Massimale». Recupero: «1 Esausto · 2 Stanco · 3 Normale · 4 Riposato · 5 Al top».
- **Avviso una tantum** (finestra): solo per chi ha già salvato gli obiettivi prima della media degli allenamenti e non ha mai toccato l'interruttore «Seguono l'allenamento». Il Coach mantiene l'azione CALIBRAZIONE_CATEGORIE (stesso interruttore, con conferma).

## Passo 13f: diario completo e fabbisogno osservato

Costanti **[scelta]** della revisione, non validate da uno studio.

- **Giorno completo.** Segnato completo dall'utente (serve almeno una voce: non si contano mai zero calorie); oppure, se non è segnato incompleto, calorie >= 0,65 x metabolismo a riposo **e** (voci in almeno 2 fasce orarie con >= 4 ore tra la prima e l'ultima, **oppure** almeno 3 alimenti). Fasce: prima delle 11, 11-17, dalle 17. Metabolismo a riposo: Mifflin-St Jeor dal profilo; se il profilo è incompleto la soglia è 800 kcal. «Giorno incompleto» esclude sempre. I segni stanno nella tabella `diary_day_flags` (stessa migrazione 10 -> 11, test dello schema).
- **Tendenza del peso.** Media mobile esponenziale alfa = 0,15, una pesata al giorno (l'ultima), nei giorni senza pesata resta l'ultima tendenza. Pendenza al giorno = (tendenza all'ultima pesata − tendenza alla prima) / giorni tra le due. Servono 10 pesate su un arco di almeno 18 giorni nella finestra di 28 giorni. Il vecchio metodo (retta dei minimi quadrati con esclusione di valori anomali) non si usa più.
```
TDEE osservato = media delle calorie dei giorni completi − 7700 x variazione di peso al giorno       (arrotondato a 25 kcal)
```
  Servono almeno 16 giorni completi su 28. Confidenza **alta** con almeno 22 giorni completi e 12 pesate; **media** altrimenti.
- **Aggiornamento del fabbisogno (carta di conferma).** Proposta solo se la confidenza è alta da almeno 7 giorni di fila e la differenza dal valore attuale è di almeno 100 kcal. Il passo è al massimo 100 kcal e il totale in 28 giorni al massimo 300 kcal (in valore assoluto, per direzione). L'applicazione cambia **l'obiettivo di calorie e il fabbisogno di riferimento dello stesso passo**, solo dopo il tocco (carta nella schermata Cibo o azione del Coach TDEE_AGGIORNA). Il fabbisogno di riferimento parte dal setup (o, per chi non l'ha salvato, dal calcolo del profilo: metabolismo x attività + media degli allenamenti). Limite noto: se cambi a mano le calorie, il riferimento non cambia.
- Non dipende mai dalle calorie dell'orologio.

## Coach: routine su Hevy con nomi esatti

Non è una formula: il Coach riceve l'elenco completo degli esercizi di Hevy a ripetizioni (nome esatto, per muscolo principale) e deve copiare il nome identico per `ROUTINE_HEVY`. Se un nome non si trova, l'errore indica i più simili (parole in comune). Pulse non crea esercizi personalizzati in Hevy.

## Avviso di possibile malattia (passo 14)

Usa lo stesso confronto con la tua norma di «Variazione rispetto alla baseline» (z robusto su 28 giorni, due gruppi diversi nello stesso giorno o un segnale per 3 giorni) e lo rende un conteggio: «3 segnali su 4 fuori dalla tua norma da 2 notti: HRV, frequenza a riposo, durata del sonno». Le notti sono i giorni consecutivi fuori norma (massimo 3). Non è una diagnosi e non dà percentuali.

- **Lettura notturna [scelto].** Respirazione, scostamento della temperatura cutanea e SpO2 si leggono solo dentro la sessione di sonno (`NightWindow`); senza sonno registrato il valore manca, mai la media del giorno (mescolerebbe allenamenti e attività). La respirazione arriva come un solo valore per notte segnato al risveglio: se dentro la notte non c'è nulla, vale quello scritto entro 3 ore dal risveglio. Il Fitbit Air non è ancora in uso: finché non arrivano questi dati l'avviso lavora su HRV, frequenza a riposo e sonno.
- **Notifica [scelto].** Titolo «Possibile malattia in arrivo?» (mai una certezza), una al giorno, dopo le 7:00, fuori dalle ore di silenzio, solo se l'avviso è attivo; si spegne da Impostazioni («Segnali fuori norma») o dal Coach.
- **Riscontro [calibrato].** Con l'avviso attivo l'app chiede «Ti senti poco bene o stai covando qualcosa?». Sì crea un malessere (tipo «malessere», 3 giorni previsti) dal primo giorno fuori norma, nella stessa sezione Salute > Malanni; No segna un falso allarme.
- **Soglia [calibrato].** z = 3,0. Con almeno 5 risposte e almeno il 60% di falsi allarmi sale a 3,5; con almeno 2 malesseri registrati senza avviso nei 5 giorni precedenti scende a 2,5. Senza evidenza resta 3,0.

## Monitor della salute (passo 15)

Sei riquadri nella sezione Corpo della schermata Oggi: respirazione, FC a riposo, HRV, SpO2, temperatura cutanea, sonno. Ognuno mostra il valore del giorno, una parola e una barra verticale con la fascia della tua norma e un punto per dove sei.

- **Norma.** Stessi 28 giorni precedenti (giorno in esame escluso), stesso z robusto `0,6745 × (x − mediana) / MAD` (con MAD = 0 lo scarto medio assoluto) e stessi intervalli plausibili per sensore dell'avviso di possibile malattia, così i due non si contraddicono. Servono almeno 7 giorni di quel segnale: prima, «In costruzione», senza barra.
- **Parola [scelto].** |z| < 1,0 «Normale»; z ≥ 1,0 la parola dell'alto («Più elevata», «Più alta», «Più lungo»); z ≤ −1,0 quella del basso. La soglia 1,0 è scelta a mano, senza base verificabile. Se non c'è variabilità nello storico (z non calcolabile) non si dà nessun giudizio.
- **Colore.** Arancione solo per lo scostamento sfavorevole: in alto per FC a riposo, respirazione e temperatura; in basso per HRV, SpO2 e sonno. L'altro verso è mostrato in neutro, mai come un problema.
- **Barra.** Posizione = (z limitato tra −3 e +3 + 3) / 6; il punto in alto è «sopra la norma». Fine scala a |z| = 3, come la soglia dell'avviso.
- **Senza dato.** «Nessun dato» (oggi respirazione, SpO2 e temperatura finché il Fitbit Air non li fornisce di notte).
- **Impostazioni e Coach.** Quali riquadri e in che ordine: Impostazioni, Collegamenti e aspetto; Coach con l'azione MONITOR_RIQUADRI (scheda di conferma). Un tocco su un riquadro apre il grafico dei giorni.

## Giudizi del sonno (passo 16)

Sei giudizi nella pagina Sonno, sotto le fasi. Sono una **vista**: non entrano nel punteggio del sonno né nel Recupero. Cinque livelli: Ottimo, Adeguato, Sufficiente, Mediocre, Scarso (barra 100, 80, 60, 40, 20 %). Senza il dato il giudizio dice «Nessun dato». Le soglie sono dal livello migliore al peggiore.

| Giudizio | Misura | Soglie | Origine |
|---|---|---|---|
| Durata | sonno effettivo / tuo obiettivo | ≥100 %, ≥90, ≥80, ≥65 | obiettivo tuo; percentuali **[scelte]** |
| Efficienza | sonno effettivo / tempo a letto | ≥90 %, ≥85, ≥80, ≥70 | 85 % come minimo normale da consenso di esperti **[studio]**, il resto **[scelto]** |
| Continuità | minuti svegli nella notte (solo con le fasi) | ≤20, ≤30, ≤45, ≤60 | 20 min da consenso di esperti **[studio]**, il resto **[scelto]** |
| REM | quota sul sonno effettivo (solo con le fasi) | fascia 20-25 %; scarto dalla fascia ≤3, ≤6, ≤10 punti | fascia tipica dell'adulto **[studio]**, margini **[scelti]** |
| Profondo | quota sul sonno effettivo (solo con le fasi) | ≥13 %, ≥10, ≥8, ≥5 | quota tipica, in calo con l'età **[studio]**; nessuna correzione per età **[scelto]** |
| Riduzione della FC | 1 − FC mediana nel sonno / FC mediana da sveglio nelle 16 ore prima | ≥15 %, ≥10, ≥7, ≥3 | un calo del 10-20 % è tipico, prove deboli per la FC **[scelto]** |

La riduzione della FC usa i battiti già autorizzati in Health Connect (nessun permesso in più) e serve almeno 10 battiti nel sonno e 30 da sveglio; gli allenamenti nelle 16 ore prima rialzano la FC da sveglio (la mediana li attenua, non li toglie), quindi il calo può risultare sovrastimato dopo una giornata di sport. Si legge solo per gli ultimi 14 giorni, per non rallentare l'import dello storico. Le fasi del sonno misurate da un braccialetto sono meno precise di un esame in laboratorio: la scheda lo dice.

## Schede Cardio (passo 17)

Viste della pagina Sport; non entrano in nessun punteggio.

- **Durata attività e Energia attiva.** Somma cumulata, giorno per giorno, delle durate e delle calorie dei tuoi allenamenti (esclusi quelli nascosti) nel mese in corso, contro la linea del mese scorso. Il testo dice quanto avevi allo stesso giorno del mese scorso. Le calorie sono quelle registrate dal dispositivo per l'allenamento; se mancano valgono 0.
- **VO2 max.** L'ultimo valore degli ultimi 90 giorni letto da Health Connect (intervallo plausibile 10-100 ml/kg/min), senza giudizio: i valori di riferimento dipendono da età e sesso e non li uso. Senza dato: «Nessun dato».
- **Calo della FC dopo l'allenamento.** Media della FC negli ultimi 30 s dell'allenamento meno la media tra 30 e 90 s dopo la fine, sul più recente allenamento (ultimi 30 giorni, almeno 10 minuti, non di Hevy) tra gli ultimi tre che abbiano abbastanza battiti. Serve una FC finale di almeno 110 bpm (sotto, il calo non è confrontabile). Livelli **[scelti]**: ≥25 Ottimo, ≥18 Adeguato, ≥12 Sufficiente, ≥8 Mediocre, sotto Scarso; 12 battiti come minimo normale è un valore da studi **[studio]**, da riverificare. I pesi non si valutano: le pause tra le serie falsano il calo.
- **Zone su ogni allenamento.** Barra sottile nell'elenco con i minuti nelle cinque zone (le stesse del dettaglio).
