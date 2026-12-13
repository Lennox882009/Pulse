# Specifica tecnica delle formule Pulse v2

**Destinatario:** AI di coding incaricata del refactoring di `Lennox882009/Pulse`  
**Lingua prodotto:** italiano  
**Perimetro:** calcoli, calibrazione locale, feedback, presentazione, test e migrazione incrementale.  
**Riferimento codice verificato:** branch `main`, revisione `10f20f42c6cbbabe16300085856c67fc862f54dd` (13 dicembre 2026); pacchetto dati `app.pulse.data`, sorgenti in `app/src/main/java/app/pulse/data/`.  
**Vincoli:** nessuna modifica remota richiesta da questa specifica; nessun server; dati e taratura restano sul dispositivo.

> Questa è una specifica di implementazione, non una dichiarazione che le euristiche proposte abbiano validazione clinica. I parametri arbitrari restano etichettati come stime, vengono modificati lentamente e sono verificabili/azzerabili dall'utente. Non usare l'app per diagnosi o per sostituire il parere sanitario.

## 0. Decisioni vincolanti e regole trasversali

1. **Budget feedback:** massimo **5 minuti al giorno** e **10 domande al giorno** (conta ogni item che richiede una risposta). Si possono raggruppare più domande in una singola schermata; non si supera mai il tetto. Il sistema privilegia le richieste più recenti e informative. Domande strutturate al mattino, dopo allenamento e alla sera; follow-up contestuali solo quando cambiano una formula e resta budget.
2. **Visualizzazione:** Sonno e Recupero sono interi `0..100`; Sforzo è mostrato con **un decimale** sulla scala `0..21`. Ogni punteggio si presenta insieme a stato di sufficienza/confidenza, copertura e breve motivazione. La precisione grafica non deve suggerire accuratezza maggiore di quella reale.
3. **Soglie comuni:** fissare una sola fonte `PulseThresholds` in `app/src/main/java/app/pulse/data/PulseThresholds.kt`: `LOW_MAX_EXCLUSIVE = 34`, `GOOD_MIN = 67`; `<34` = «Basso», `34..66` = «Discreto», `>=67` = «Ottimo». Applicare in Recupero, consiglio sforzo e ogni altra decisione che usa queste fasce; eliminare soglie duplicate. Non apprendere soglie personali.
4. **Dati insufficienti espliciti:** la calibrazione non è attiva fino a **5 voti effettivi** nella categoria/parametro pertinente; prima si mantiene l'output standard senza correzioni e si dice così. Quando la baseline sensori richiede 7 giorni e ne ha meno, mostrare una dicitura italiana con conteggio, per esempio `Dati non ancora sufficienti (X/Y) — stima standard`. Per base sensori già attiva ma meno di cinque voti personali: `Baseline sensori attiva · Dati feedback non ancora sufficienti (X/5) per calibrazione personale`. Nessun valore `null` o insufficiente va sostituito da uno zero ingannevole.
5. **Isolamento e consenso:** Room, calcoli, aggiornamenti e metriche di validazione sono locali. Nessuna chiave API in backup o log. Dati di salute al Coach solo se il consenso dedicato è attivo; feedback non devono contenere informazioni sanitarie superflue. Ogni nuova funzione deve avere un'azione Coach confermabile e una corrispondente azione UI, inclusi correggi/annulla/reset.
6. **Non doppio conteggio:** ogni input energetico o carico deve avere una provenienza e una regola di inclusione esplicita; workout calories non si sommano al TDEE se l'attività è già coperta dal fattore di attività/sessione.
7. **Determinismo:** funzioni matematiche pure in `app.pulse.data`; nessuna lettura Room, clock, Health Connect o preferenze all'interno delle formule pure. Il chiamante passa dati già deduplicati, timestamp normalizzati e fuso orario.

## 1. Audit del codice e mappa dei file reali

I file esistenti citati sotto sono confermati nel repository e nel materiale sorgente associato. Le firme attuali elencate sono quelle da preservare ove compatibile; le firme nuove indicate come **proposta** non vanno confuse con API già esistenti.

| Sorgente reale | API / responsabilità confermata | Direzione v2 |
|---|---|---|
| `app/src/main/java/app/pulse/data/Scores.kt` | `object Scores`; `sleepScore(asleepMin: Int, inBedMin: Int, deepMin: Int, remMin: Int, hasStages: Boolean, targetMin: Int): Int`; `recovery(hrv: Double?, hrvBase: Double?, rhr: Double?, rhrBase: Double?, sleepScore: Int?, hrvLogStdDev: Double? = null): Int?`; `trimp(samples: List<Pair<Instant, Int>>, maxHr: Int): Double`; `strain(trimp: Double): Double`; `strainGoal(recovery: Int?): StrainGoal`; `recoveryLabel(r: Int): String`; utilità `median`, `standardDeviation`, `estimatedMaxHr`. | Conservare output compatibili; aggiungere tipi risultato con sufficienza/confidenza senza cambiare l'unità del calcolo. Centralizzare soglie. Aggiungere TRIMP ibrido senza rompere overload esistente durante la migrazione. |
| `.../SleepPlanner.kt` | `data class SleepPlan`; `object SleepPlanner`; `debt(minutes: Map<LocalDate, Int>, today: LocalDate, targetMin: Int, days: Int = 7): Pair<Int, Int>`; `plan(debtMin: Int, nights: Int, targetMin: Int, usualWakeMin: Int?, firstEventMin: Int?): SleepPlan`; `firstEventMinute(...)`, `fmt`, `debtText`. | Mantenere firma legacy; introdurre result metadata/campi additivi con default. Rendere il calcolo spiegabile e testabile.
| `.../TrainingLoad.kt` | `WeekLoad`, `LoadSummary`, `object TrainingLoad`; `summarize(workouts: List<WorkoutItem>, today: LocalDate, warnPct: Int, zone: ZoneId = ZoneId.systemDefault()): LoadSummary`. | Definire rapporto acuto/cronico come semplice indicatore descrittivo; aggiungere trend settimanale coerente, dati mancanti e qualità copertura.
| `.../GoalCalc.kt` | `SetupInput`, `SetupResult`, `object GoalCalc`; `activityFactor(level: String)`, `bmr(i: SetupInput)`, `dailyDelta(direction: String, pace: String)`, `suggestedTarget`, `sleepTarget`, `compute(i: SetupInput): SetupResult`. | Separare TDEE adattabile dai goals fissi, correggere doppio conteggio e introdurre trend peso OLS più gate completezza diario.
| `.../GoalAdjust.kt` | `DayGoals`, `object GoalAdjust`; `compute(kcal, protein, carbs, fat, workoutKcal, strength, enabled): DayGoals`. | Non aggiungere bonus se esercizio già contato nel TDEE. Marcare input energetico lordo/netto e non sommare Fitbit a stima sessioni duplicate.
| `.../MuscleRecovery.kt` | `MuscleLoad`, `MuscleState`, `BodyReport`, `object MuscleRecovery`; `all` (16 gruppi), `baseHours`, `readinessFactor`, `sportMuscles`, `loadFor`, `build`, `compute`, `sessionMuscles`, `blockedFrom`, `statusText`. | Conservare mappa di 16 muscoli; Hevy RIR/volume e DOMS vanno aggiunti soltanto con sufficienza/calibrazione prudente; mai mostrare ore residue come precisione falsa.
| `.../Calibration.kt` | `WorkoutSample`, `MorningSample`, `CalibrationState`, `object Calibration`; `strainFactor(samples)`, `recoveryShift(samples)`, `state(workouts, mornings)`, `personalStrain(standard, factor)`, `personalRecovery(standard, shift)`. | Trasformare gradualmente in engine Bayesiano/EWMA distinto per categoria: standard baseline resta disponibile, il personale viene sovrapposto solo da 5 voti efficaci.
| `.../Insights.kt` | sorgente e oggetto `Insights` esistenti nel pacchetto dati; dossier conferma avvisi, correlazioni e trend. | Conservare comportamenti/contratti chiamanti; passare correlazioni descrittive a Cohen's *d* con numerosità, incertezza e linguaggio non causale. Aggiungere anomalia multisensore solo sui sensori effettivamente disponibili.
| `.../NutritionStore.kt` | `PulseDatabase` è `RoomDatabase`, versione **10**, `exportSchema = false`; contiene le entità/DAO nutrizionali e altre entità già registrate. | Incrementare versione per nuova schema; migrazione esplicita da 10 alla nuova versione (es. 11) senza destructive migration. Verificare la versione effettiva corrente prima di codificare: se il branch è avanzato, scegliere `version + 1` e migrare da ciascuna versione supportata.
| `.../Prefs.kt` | preferenze attuali per profilo/opzioni/calendario; non è il posto per la coda relazionale o lo storico dei voti. | Usare preferenze solo per opt-in/out, budget e presentazione; dati feedback/taratura/versionamento in Room.
| `.../RatingStore.kt` | `class RatingStore(context: Context)` usa `PulseDatabaseProvider.get(...).ratingDao()`; `observeWorkout(): Flow<List<WorkoutRating>>`, `observeMorning(): Flow<List<MorningRating>>`, `rateWorkout`, `rateMorning`, `removeWorkout`, `clearAll`. I voti attuali sono già dietro DAO Room. | Riutilizzare/mappare i record esistenti preservando timestamp, valore standard associato e ID origine; nessuna migrazione da store non-Room va presunta. Import idempotente solo se servono righe normalizzate; evitare duplicati.
| `.../HevyStats.kt`, `.../HevyModels.kt` | derivazione del volume e modelli Hevy, muscoli da template. | Riutilizzare set effettivi e gruppo primario/secondari; evitare di inferire RIR se Hevy non lo fornisce.
| `app/src/main/java/app/pulse/MainViewModel.kt` | view model d'integrazione e dati calcolati; `MainActivity.kt`, UI Compose in `app/src/main/java/app/pulse/ui/`. | Inserire qui coordinamento repository/coda, non matematica. Pagina unica feedback in `ui` seguendo navigazione corrente.

**Nota schema:** è verificato il nome `PulseDatabase`, file `NutritionStore.kt`, versione 10, ma non si deve indovinare l'elenco completo delle entità o delle migration registrate senza riaprire la sorgente prima di implementare. Nessun export schema esistente (`exportSchema = false`): per il nuovo schema valutare di abilitarlo e committare gli snapshot Room se il progetto è già configurato. Non alterare o rimuovere tabelle esistenti.

## 2. Tipi comuni: sufficienza, confidenza e presentazione

Aggiungere (proposta, nel package `app.pulse.data`) un involucro immutabile comune. I campi numerici di `Scores` restano la risposta matematica standard; UI/VM convertono al nuovo envelope.

```kotlin
enum class Sufficiency { INSUFFICIENT, STANDARD, CALIBRATING, CALIBRATED }
enum class Confidence { LOW, MEDIUM, HIGH }

data class EstimateMetadata(
    val sufficiency: Sufficiency,
    val confidence: Confidence,
    val contributingDays: Int,
    val requiredDays: Int,
    val effectiveVotes: Double = 0.0,
    val requiredVotes: Int = 5,
    val sourceSummary: String,
    val displayMessage: String,
)

data class ScoredValue<T>(val value: T?, val metadata: EstimateMetadata)
```

Regole:
- `INSUFFICIENT` se l'input essenziale o la baseline minima non è disponibile; mostrare `value = null` quando non c'è un calcolo legittimo, non lo zero.
- `STANDARD` se si può calcolare la regola generica ma non sono ancora stati accumulati 5 voti efficaci nella categoria. Trazione zero, cioè **calibrato = standard** prima dei 5 voti.
- `CALIBRATING` da 5 voti efficaci; `CALIBRATED` solo quando l'informazione supera il prior (e.g. ESS ≥ 8) e la confidenza non è bassa. Non far credere che 5 voti bastino per validazione forte.
- Confidenza deriva da copertura, qualità e quantità, non dal valore score. Per esempio: HRV/RHR e sonno presenti → meglio del solo sonno; baseline ≥14 giorni e almeno 5 voti effettivi → media; copertura stabile ≥21/28 giorni e dati coerenti → alta. La formula deve restare conservativa.
- Tradurre sempre `sourceSummary` in italiano semplice: «sonno e durata», «HRV, FC a riposo e sonno»; dichiarare sensori mancanti.
- Sonno/Sforzo possono essere visualizzati con punteggio standard se i dati giornalieri bastano; il messaggio specifico dei sensori scarsi va mostrato comunque. Recupero che richiede baseline: sotto 7 giorni si può mostrare solo la stima standard parziale se il calcolo ha input utili, con `Dati non ancora sufficienti (X/7) — stima standard` e valore di confidenza bassa; se nessun componente valido, mostrare solo stato senza numero.

`PulseThresholds` deve anche esporre funzioni pure di etichettatura. I confini hanno test inclusivi/esclusivi (33 Basso; 34 e 66 Discreto; 67 Ottimo).

## 3. Formule e decisioni per area (4.1–4.11)

### 4.1 Sonno — `Scores.sleepScore`

**Input attuali:** minuti sonno effettivo, a letto, profondo/REM (se disponibili), target personale. La formula attuale è mantenuta come baseline standard per non introdurre una discontinuità immotivata:

```text
D = clamp(asleepMin / max(targetMin, 1), 0, 1)
E = clamp(((asleepMin / inBedMin) - 0.60) / 0.30, 0, 1)  # se inBedMin > 0
R = clamp((deepMin + remMin) / (0.40 * asleepMin), 0, 1) # solo se fasi valide
Con fasi:    S = round(100 * (0.50 D + 0.20 E + 0.30 R))
Senza fasi:  S = round(100 * (0.75 D + 0.25 E))
S ∈ [0,100]
```

Modifiche/guardrail:
- Invalidare fasi negative, sonno non positivo o tempi impossibili; `asleepMin` superiore a `inBedMin` non deve gonfiare l'efficienza, clamp a 1 e marcare dato anomalo.
- Il sonno senza fasi è calcolabile, ma l'assenza di fasi va dichiarata e non abbassare fiducia come se fosse un voto scarso.
- Mostrare l'intero `S`; voto serale/mattutino sulla qualità sonno serve a testare l'associazione, non a cambiare i pesi finché non ci sono almeno 5 risposte valide e osservazioni distribuite su più settimane. Prima calibrare al massimo una correzione di bias additiva limitata a ±5 punti; mantenere formula standard come riferimento e non imparare separatamente pesi correlati da poche notti.
- Dormire più del target non accumula score oltre 100. Target configurabile resta nelle preferenze, con fonte visibile.
- Fasi Fitbit sono stime da polso, non misura clinica. Nessun dato resp./temperatura/SpO2 viene inserito nel punteggio sonno senza rilevazione e studio/validazione.

### 4.2 Recupero — `Scores.recovery`, `Baselines`

**Standard attuale da preservare:** finestra personale trailing di 28 giorni, escluso il giorno in valutazione. HRV baseline = esponenziale della mediana dei log-RMSSD; RHR baseline = mediana; si stima deviazione standard dei log HRV. HRV/RHR giornalieri secondo definizione dossier: mediana RMSSD nella sessione sonno (ripiego mediana giornaliera), FC riposo mediana giorno (ripiego 5° percentile di almeno 10 battiti durante il sonno). Ogni baseline necessita almeno 3 giorni della relativa misura; il Recupero non viene considerato sufficiente senza almeno 7 giorni complessivi con uno o più segnali (HRV, RHR o sonno).

```text
C_HRV = clamp(0.5 + (ln(HRV) - ln(HRV_base)) / (4 σ_logHRV), 0, 1)
         se σ valida; altrimenti clamp(0.5 + (HRV / HRV_base - 1) * 1.67, 0, 1)
C_RHR = clamp(0.5 + 5 * (RHR_base - RHR) / RHR_base, 0, 1)
C_S   = sleepScore / 100
Rec   = round(100 * Σ(w_j C_j) / Σ(w_j disponibili))
w_HRV=0.50, w_RHR=0.25, w_S=0.25
```

Il punto 50 indica circa il livello personale standard, non una valutazione medica. Rimuovere valore `sleepScore == 0` come proxy di dato mancante: il sonno valido a zero è un valore, assenza è `null`.

**Feedback/calibrazione:** il voto mattutino resta target outcome, ma influenzerà la correzione personale di Recupero solo dopo 5 voti efficaci; limitare lo shift personale a ±10 punti (più stretto del vecchio ±15), EWMA/winsorization sez. 4.4. Conservare `standardRecovery` e calcolare `personalRecovery` dopo la base; mai applicare il voto al valore salvato come target del successivo aggiornamento. Se i voti non arrivano, il risultato resta standard.

**Metadata obbligatori:** giorni validi `X/7`; baseline HRV/RHR disponibili e numerosità. Sotto 7 sensori: messaggio `Dati non ancora sufficienti (X/7) — stima standard`. Baseline ≥7 ma <5 voti: messaggio esatto `Baseline sensori attiva · Dati feedback non ancora sufficienti (X/5) per calibrazione personale`. Rendere accessibili da dettaglio sorgenti e date.

### 4.3 Sforzo — `Scores.trimp`, `Scores.strain`, unificazione zone e TRIMP ibrido

**Zone unificate:** definire un unico `HeartRateZones`/helper nel package dati, adoperato sia per l'etichetta minuti-zone allenamento che TRIMP. Limiti in percentuale FCmax: `<50%`, `[50,60)`, `[60,70)`, `[70,80)`, `[80,90)`, `>=90%`; categoria sotto 50 produce peso 0, successive peso Edwards 1..5. UI dettaglio può mostrarne 5 zone operative (50–60 fino a ≥90), dichiarando separatamente la fascia <50%/riposo, senza discrepanza di confini. Percentuali calcolate su FCmax inserita oppure Tanaka `208 - 0.7 × age`; la FCmax manuale ha precedenza.

```text
TRIMP_cardio = Σ_i weight(zone(hr_i / maxHr)) * deltaMinutes_i
              delta = max(0, min(minutesUntilNext, 5)); ultimo campione = 1 min
strain_cardio = 21 * (1 - exp(-TRIMP_cardio / 200))
```

Non usare tutti i campioni da mezzanotte per dichiarare strain allenamento. Separare `workoutStrain` dall'esposizione giornaliera: totale giornaliero da intervalli HR validi del giorno, allenamento da intervalli associati all'attività; deduplicare finestre sovrapposte. Output UI a un decimale, clamp `0..21`.

**Hevy e ibrido meccanico+cardio:** FC sottostima spesso i pesi. Non aggiungere kg grezzi a TRIMP cardio: sono unità incompatibili. Introdurre due segnali normalizzati, poi una combinazione vincolata:
- `mechanicalLoad` Hevy per sessione = somma set di lavoro `sets × reps × kg` per esercizio; separare gruppi muscolari, normalizzare rispetto a baseline personale per sessione/gruppo con mediana e MAD su 28 giorni. Volume grezzo è indicatore di esposizione, non fatica fisiologica; set senza carico si conteggiano come set ma non come kg.
- `cardioLoad` = TRIMP già definito. `sessionRpe` (1–10, derivato dal voto esistente 1–5 solo in modo separato/non forzare equivalenze) dà anchor soggettivo di sessione.
- Proposta v2 conservativa: per sport con Hevy e HR valido, convertire entrambi in z robusto limitato `[-2,+2]`, quindi `L = 0.6 * z(cardio) + 0.4 * z(meccanico)`; per solo Hevy usare `z(meccanico)`; per solo cardio usare `z(cardio)`. Questi pesi **non sono evidenza**, sono transitori e non devono creare un valore “strain clinico”. Fino a baseline 14 sessioni valide complessive o 5 voti RPE effettivi, mantenere il strain da cardio standard e mostrare metadato di copertura; il carico meccanico resta una scheda separata. Non apprendere i pesi 0.6/0.4 online da un campione minuscolo.
- Calibrazione soggettiva separata per categoria `PESI`, `CARDIO`, `ALTRO`; minimo 5 voti effettivi ciascuna. Un voto dei pesi non deve aumentare il coefficiente corsa.

Resta la trasformazione non lineare costante 200 (euristica scelta): documentarla, valutare errore contro voti futuri. Non suggerire un'attività difficile come sicura basandosi sul solo punteggio.

### 4.4 Calibration — motore Bayesiano / EWMA con categorie

Sostituire l'aggregazione globale di `Calibration.strainFactor` e `recoveryShift` con motore versionato e deterministico. Conservare l'API esistente durante rollout e migrare i sample storici senza mutare i loro `standard` snapshot.

**Categorie minime:** `PESI`, `CARDIO`, `ALTRO` per strain percepito; `RECUPERO` per mattino/sera; `SONNO`; `MUSCOLO:<id>`; `NUTRIZIONE`. Un evento entra in una sola categoria primaria salvo i target esplicitamente indipendenti. Non condividere prior posteriori tra categorie. L'assenza di dati categoria-specifici dà fattore 1/shift 0.

**Aggiornamento robusto:** ogni campione conserva predizione standard al tempo dell'evento `x`, risposta `y`, timestamp e versione formula. Si calcola residuo rispetto al mapping del rating; prima winsorize il residuo a ±2 MAD robusti (con MAD minimo specifico per scala), poi peso temporale `a = exp(-ln(2) * ageDays / 90)` (emivita 90 giorni). Effective sample size `ESS = (Σa)^2 / Σ(a^2)`; la stessa giornata per ripetizione/spam conta una volta per dimensione/giorno o riceve un peso massimo 1. Non contare risposte duplicate.

Per un bias additivo in unità dello score, prior `b ~ Normal(0, τ²)`, varianza osservazione `σ²`; posterior gaussiano (residui winsorizzati pesati):

```text
precision = 1/τ² + Σ(a_i / σ²)
mu = (Σ(a_i * residual_i / σ²)) / precision
posteriorSD = sqrt(1 / precision)
correction = clamp(mu, -limit, +limit)
```

Per strain moltiplicativo operare in log: `r_i = ln(expectedStrain / max(standard, 1))`, aggiornare il bias log, fattore `exp(clamp(mu, ln(0.8), ln(1.25)))`; limite globale finale legacy 0..21. Per le correzioni al Recupero usare additivo ±10. `τ` e `σ` dichiarati in un oggetto di configurazione (nessun valore magico nascosto), conservativi e congelati per prima versione; sono prior tecnici scelti, non studi. Non mostrare “Bayesiano” come sinonimo di certezza.

**Soglia di attivazione e ramp:** prima di ESS 5 non applicare alcuna correzione: `calibratedValue = standardValue`. Da ESS 5 la correzione è smorzata `ramp = clamp((ESS - 4) / 8, 0, 1)` e `final = standard + ramp * posteriorCorrection`; per moltiplicativo interpolare in log. L'interfaccia può dire “calibrazione iniziale” fra ESS 5 e 8; solo oltre ESS 8 “calibrazione personale”. Questa regola prevale su qualsiasi shift ereditato dal vecchio algoritmo: i vecchi rating possono alimentare ESS solo dopo verifica validità e appartenenza categoria.

**Ritmo e reversibilità:** ricalcolare deterministically dal set attivo dei voti, non aggiornare in modo irreversibile stato accumulato. Ogni feedback correggibile/disattivabile; reset categoria rimuove soltanto i parametri/posterior di quella categoria o ne esclude i campioni; “azzera tutta la calibrazione” conserva il log richiesto dalle preferenze? Default: reset archivia/esclude e mostra conferma, opzione separata elimina. Dopo reset sempre standard. Aggiungere `formulaVersion`, `calibrationVersion` e provenance.

**Spiegazione:** schermata “Cosa ho imparato” mostra categoria, voti effettivi/ESS, baseline standard vs correzione personale in differenza arrotondata, intervallo d'incertezza e data dell'ultimo aggiornamento, quali risposte l'hanno influenzata e pulsanti modifica/annulla/reset. Mai presentare posterior SD come intervallo clinico.

### 4.5 Target di sforzo e consiglio — `Scores.strainGoal`, `TodayAdvice`

Mantenere fasce attuali come guida informativa e soglie centralizzate:

| Recupero personale (se disponibile) | Fascia target | Testo |
|---|---:|---|
| `<34` | 4–8 | leggera |
| `34..66` | 8–13 | moderata |
| `>=67` | 13–18 | impegnativa |
| assente/insufficiente | 8–13 | moderata, stima standard |

Non personalizzare i confini né interpretare questo suggerimento come prescrizione. Il testo Oggi dichiara driver, include sonno <6h come nota informativa, disponibilità muscolare e blocchi infortuni; non nascondere un valore insufficiente. Il consiglio non va omesso solo perché insufficiente: fornire un contenuto neutro/standard non personalizzato. Calendario/carico/infortuni non entrano nel punteggio recupero. Nessuna promozione automatica di stretching o recupero attivo come acceleratore del recupero.

### 4.6 Muscoli — `MuscleRecovery`, Hevy, DOMS

Conservare gli attuali **16 gruppi** (ID persistenti esistenti: `chest`, `shoulders`, `biceps`, `triceps`, `forearms`, `abdominals`, `quadriceps`, `adductors`, `abductors`, `calves`, `traps`, `upper_back`, `lats`, `lower_back`, `glutes`, `hamstrings`). Conservare injury blocking e interventi manuali `overrides`; nessuna sessione di stretching/yoga/foam roller cambia il modello senza evidenza.

**Hevy:** usare `HevyStats.workoutMuscles(w, templates)` come volume set-equivalenti esistente: set lavoro 1.0 per principale, 0.5 secondario; si implementi solo dopo aver verificato come `HevyStats` distingue warm-up, set completati e mapping. Nuova metrica accessoria di volume `volume = Σ reps × kg` per esercizio muscolo, distinta dalle serie efficaci; il carico non va ignorato nei grafici, ma non convertire direttamente il tonnellaggio in ore di recupero.

**Sport Fitbit/manuali:** mantenere mappe `sportMuscles(type)` e `loadFor(...)` come prior. Formula corrente `eff = min(10, minutes/10 × clamp(strain/10,0.6,1.4))`, moltiplicata per pesi muscolo della tabella. Se tipo ignoto e allenamento ≥10 minuti, domanda contestuale gruppi affaticati; la risposta vale per quell'evento e può allenare la mappa solo dopo feedback ripetuto sufficiente, non mutare retroattivamente tutti gli sport.

**Recupero standard per gruppo:** la formula attuale è conservata come stato iniziale: `H` = 60 ore muscoli grandi, 36 piccoli, 48 altri; `T = H × clamp(0.6 + sets/10, 0.6, 1.6) × F_rec`, con `F_rec = 1.25` se recupero <34, 1.0 se 34..66, 0.9 se ≥67, altrimenti 1.0. Per ogni carico `rest_i = clamp(elapsedHours_i/T_i, 0, 1)` e aggregare fatigue con la logica di combinazione esistente (verificare algebra rispetto alla semantica attuale `fatigue = 1 - Π(1 - fatigue_i)`). Stati: `<0.25` riposato, `<0.6` in recupero, altrimenti affaticato; fasce e H sono euristiche, perciò **non** mostrare ore residue (`MuscleState.hoursLeft` può restare per compatibilità interna/test ma rimuoverlo dal testo UI). “Pronto” richiede non bloccato, fatigue <.25 e volume 7 giorni <10 set equivalenti; 10 è un filtro euristico, non una soglia sicura universale.

**DOMS (domande nuove):** follow-up 24–48h dopo sessione; chiedere gruppo/i con scala 0–5 e “non so/non applicabile”. Massimo un prompt per allenamento e massimo due follow-up DOMS al giorno. Dato primario = feedback diretto muscolo/giorno, non una diagnosi. Calibrare per muscolo e tipo allenamento solo quando ≥5 risposte effettive distribuite su ≥3 sessioni in quella categoria; update soft del `H` in log space con limiti ±20% per release e prior globale H attuale. Apprendere `H` prima dei coefficienti sport o del moltiplicatore set (non tutti contemporaneamente). Il DOMS è proxy soggettivo di indolenzimento e non misura la riparazione/recupero; non implica che dolore sia necessario per una seduta efficace. Non chiedere se ci sono dolore acuto/infortunio registrato: indirizzare alle funzioni Salute, non adattare la formula clinicamente.

**Sufficienza:** se nessun dato recente, «Nessun carico muscolare registrato di recente» invece di “riposato”. Il badge “Riposato” richiede sensori allenamento sufficienti; mostrare fonte: Hevy, sport stimato o gruppo scelto. Infortuni hanno sempre precedenza e bloccano il suggerimento.

### 4.7 Carico settimanale — `TrainingLoad`

Esistente: quattro finestre consecutive da 7 giorni, ultima finisce oggi, carico somma sforzi allenamenti; baseline media delle tre precedenti; rapporto `current/baseline`; warning se `warnPct > 0`, rapporto `> 1 + warnPct/100` e current ≥6. Conservare per compatibilità iniziale, ma correggere presentazione e interpretazione:
- non chiamare l'ACWR una misura validata di rischio infortunio; letteratura e metodi sono dibattuti. Etichetta «variazione del carico recente rispetto alle tre settimane precedenti».
- trend settimanale esplicito: delta assoluto e percentuale, giorni/sessioni e copertura, confronto con media 3 settimane; baseline zero → `ratio = null`, niente divisione; settimane parziali (se manca storico/sync) segnalate e non usate come confronti pieni.
- facoltativo volume pesi, in unità kg·ripetizioni e set equivalenti, separato dal carico cardio. La soglia corrente 1000 kg non è generalizzabile; non attivare alert universale. Mostrare variazione e campioni, non allarme se mancano unità/volume.
- variare `warnPct` è consentito come preferenza locale (0 disabilita), default 50% come euristica. RPE può correggere strain categoria per categoria e quindi trend, non sostituire i dati grezzi.
- confrontare le stesse definizioni e finestre con `ZoneId` coerente; test del bordo inclusivo date.

### 4.8 Avvisi, correlazioni, trend — `Insights`

Mantenere regole storiche come indicatori esplorativi, ma abbassarne la pretesa: recupero basso (almeno 2/3 sotto 50), poco sonno (3 notti sotto target−60m), combinazione RHR/HRV alta/bassa, inattività, caffeina, trend passi/peso. Tutte etichette devono dire periodo, dati validi e fonte; avvisi sanitari non diagnostici. Con dati insufficienti non emettere “tutto bene”: usare «dati insufficienti per un riepilogo affidabile».

**Cohen's d per correlazioni binarie (non causalità):** per ogni confronto già definito (caffeina ieri sopra mediana vs sonno; allenamento serale vs sonno; strain alto vs Recupero giorno dopo), produrre dimensione effetto standardizzata e intervallo, con minimo di campione almeno `n1 >= 5 && n2 >= 5` (preferibile ≥8); altrimenti non mostrare risultato o dire campione ridotto. Formula pooled:

```text
d = (mean(group1) - mean(group0)) / s_pooled
s_pooled = sqrt(((n1-1)*s1^2 + (n0-1)*s0^2) / (n1+n0-2))
g = d * (1 - 3/(4*(n1+n0)-9))  # correzione Hedges per piccoli campioni
```

Mostrare differenza originale (es. minuti) accanto a `g` arrotondato al massimo 2 decimali, numerosità e IC bootstrap locale (resampling per giorno a blocchi, almeno 1000 replicati seeded nei test). Se s_pooled è zero/null, nessun effetto standardizzato. Evitare la dicitura “correlazione provata”; scrivere «nei giorni osservati, il gruppo X era associato a…; non dimostra causa».

**Allarmi multisensore secondari (solo se sensore effettivamente presente):** frequenza respiratoria, temperatura cutanea, SpO2, RHR, HRV e sonno sono feature candidate, non promesse diagnostiche. Per ogni feature normalizzare contro mediana personale rolling 28 giorni e MAD; servono 14 giorni osservati per segnale, min 7 per baseline preliminare. Segnale anomalo se robust z `abs(0.6745*(x-mediana)/MAD) >= 3`, con MAD=0 gestito e plausibility range per sensore. Alert di app solo se ≥2 feature non duplicate anomale nello stesso intervallo (es. 24h) o un singolo segnale persistente 3 giorni; notificare «variazione rispetto alla tua baseline, verifica il dato/come ti senti», non «malattia» o rischio. Non fondere sensori mancanti, wearable confidence bassa o misure spot in baseline notturna. Se il dispositivo non ha fornito la feature, nessun alert e metadata dice non disponibile.

Trend peso: non equiparare variazione breve a grasso; mostra media/OLS e range, gate diario. Caffeina 400mg è impostazione informativa/euristica e non una raccomandazione personalizzata. Nessun alert d'infortunio automatizzato da correlazioni.

### 4.9 Piano sonno — `SleepPlanner`

Mantenere la formula esistente e le firme per il momento:

```text
debt = max(0, Σ_{ultimi 7 giorni con dato} (targetMin - asleepMin))
extra = clamp(floor((debt/4)/5)*5, 0, 45)  # minuti a incrementi di 5
need = targetMin + extra
usualWake = clamp(ultima/abituale sveglia, 05:00, 10:00), default 07:00
wake = min(usualWake, firstEventTomorrow - 90 min), con limite minimo evento 04:30
bedtime = (wake - need - 15 min addormentamento) mod 24h
```

Nota implementativa: l'attuale Kotlin esegue divisioni intere; `debt/4/5*5` arrotonda per difetto, non al multiplo di 5 più vicino. Specificare che il v2 arrotonda **per difetto** (no aumento ottimistico) e testarlo. Debito può compensare notti lunghe ma non va interpretato come “sonno recuperabile” scientificamente. Se `nights == 0`, non mostrare piano debito personalizzato; piano orario standard può essere fornito marcato tale. Gestire eventi a cavallo mezzanotte e primo evento locale/domani con fuso coerente; non anticipare sveglia oltre limite minimo. Messaggio: «stima basata su obiettivo, sonno registrato e primo evento; la compensazione è indicativa».

### 4.10 Nutrizione — `GoalCalc`, `GoalAdjust`: TDEE non doppio, OLS peso, completezza diario

**BMR standard:** `Mifflin–St Jeor = 10*kg + 6.25*cm - 5*anni + sesso_termine`, dove codice attuale usa `+5` male, `-161` female, `-78` unspecified. Usarlo come stima energetica, non calorimetria individuale. TDEE iniziale continua dalla stima di attività, con sesso/peso/altezza validati.

**Eliminare il doppio conteggio:** attualmente `GoalCalc.compute` include `sessionsPerWeek * 300 / 7` dopo fattore attività e `GoalAdjust.compute` può aggiungere `60% workoutKcal` fino a 600 nei giorni attività. Non applicare entrambi alla stessa spesa. Politica v2:
1. `baseTdee = BMR * activityFactor` definito esplicitamente come attività quotidiana **escludendo allenamenti strutturati**; non aggiungere `sessionsPerWeek * 300/7` se l'aggiustamento giornaliero usa energia allenamento.
2. Quando aggiustamento giornaliero abilitato e calorie attive Fitbit sono di qualità sufficiente, `exerciseBonus = min(600, 0.60 * max(0, activeWorkoutKcal))`, arrotondato a 10; escludere i minuti e le calorie della sessione se non attribuibili/duplicati. Altrimenti valore base e avviso stima standard, non sommare anche le 300 kcal/seduta.
3. Se il fattore di attività non esclude gli allenamenti in modo affidabile, disabilitare bonus Fitbit per quel profilo fino a correzione setup. Non inferire `activeWorkoutKcal` da calorie attive giornaliere se sono già comprese nel TDEE.
4. `GoalAdjust` applica variazione ai carboidrati/proteine come impostazione attuale (bonus +15g proteine pesi resta scelta), ma le somme macro devono corrispondere alle kcal; non aggiungere 60 kcal extra indipendentemente senza che `bonusKcal` lo dichiari. Testare i bilanci 4/4/9 e i casi strength con workoutKcal sotto soglia.

Fattori attività attuali 1.2/1.35/1.5, delta perdita −275/−550/−750 con cap 20%, surplus +150/+300/+450, floor 1500/1200/1350, proteine 2.0/1.8/1.6 g/kg, grassi 25%, acqua 35 ml/kg clamped 1.5–4L e 7700 kcal/kg restano valori di partenza configurati, non stime esatte. I floor calorici non sono garanzia di sicurezza individuale: conservare disclaimer e chiedere consulenza in presenza di condizioni rilevanti. Non personalizzare micronutrienti da feedback generici.

**Peso: trend OLS.** Usare pesate valide quotidiane o quasi (non inserire pesate mancanti imputate), trasformate in date in giorni; fit lineare sui 28–42 giorni:

```text
slopeKgPerDay = Σ((day-meanDay)*(kg-meanKg)) / Σ((day-meanDay)^2)
trendKgPerWeek = 7 * slopeKgPerDay
```

Calcolare solo se ≥14 pesate valide e ≥10 giorni distinti coperti in 28 giorni, robustificare outlier (mediana/MAD o robust regression; mai eliminare senza marcare). Un OLS semplice risente dei liquidi; mostrare linea/tendenza e non peso previsto al grammo. Per tarare fabbisogno usare bilancio energetico osservato su finestra ≥28 giorni: calorie diario, trend kg e coerenza input.

**Gate completezza diario:** stimare `loggedDays / eligibleDays` su 28 giorni, dove giorno è completo solo se l'utente lo marca “completo” oppure le voci coprono colazione/pranzo/cena e snack dichiarati; l'assenza di registrazione non è zero kcal. Richiedere almeno 21/28 giorni completi e ≥14 pesate valide prima di proporre delta TDEE personale. Se manca gate, mantenere formula standard e messaggio «Dati diario non ancora sufficienti (X/21 giorni completi) — obiettivo standard».

**Adattamento obiettivo energetico:** inferire `TDEE_observed = meanLoggedKcal - 7700/7 * trendKgPerWeek` (segno: trend peso positivo implica consumo inferito inferiore all'introito). Il numero 7700 è approssimativo. Non aggiornare direttamente da una sola finestra: mediana dei periodi 28gg non sovrapposti, prior sul TDEE setup, passo massimo ±100 kcal/settimana, range massimo ±300 dal setup in 4 settimane, richiedere 2 finestre complete coerenti. Feedback appetito/energia forniscono contesto, non calorie metaboliche. Mantieni obiettivo calorico richiesto dal target/direzione con delta desiderato separato dal TDEE appreso.

### 4.11 Salute e sessioni recupero — `HealthRules`, `RecoveryRules`

Confermare il perimetro: malanni, infortuni, dolore, durata e recupero sono registri/decisioni dell'utente, non predittori numerici salvo gli usi già definiti: infortunio blocca gruppi in `MuscleRecovery.blockedFrom`, malessere può aggiungere annotazione contestuale, workout mostra etichetta. Non apprendere diagnosi o gravità da effetti su score. Coach può proporre una data/durata, ma accettazione obbligatoria; non chiudere mai un malanno automaticamente. Sessioni stretching/yoga/pilates restano informative e non riducono ore/fatigue. Feedback “dolore” non deve addestrare un modello di diagnosi.

## 4.12 Feedback e coda unificata: schema Room e regole UI

### Esperienza e quota

Un'unica schermata «Feedback» con contatori `X aperte · circa Y min`, ordinate: scadenza più vicina, qualità/valore informativo, poi data. Raggruppare domande dello stesso evento (RPE e gruppi muscolari) ma ogni risposta conta sul tetto giornaliero. Nessun obbligo: «Salta»/«Non ricordo» e snooze; non interpretare skip come voto zero. Domande scadute non ricompaiono. Riepilogo, conferma Coach e notifica rimandano alla stessa coda (Deep link interno), senza creare duplicati.

| Momento/tipo | Trigger e scadenza | Domanda e uso |
|---|---|---|
| Mattino | una volta al giorno, al primo momento utile; scade a fine giornata | «Come ti senti oggi?» rating 1–5, snapshot Recupero standard e componenti disponibili; categoria recupero. |
| Post allenamento | appena rilevato o terminato; scade entro 48h | RPE/fatica 1–5 coerente con rating corrente, sport/category, strain standard, HR/TRIMP/Hevy. Uno per sessione, no duplicati per fonte. |
| Sera | slot serale, massimo 1/die; scade a mezzanotte | «Quanto ti senti recuperato?» 1–5 opzionale; evitare se voto mattina già raccolto e nessun nuovo dato. «Com'è stato il sonno?» invece si chiede solo al mattino dopo una notte registrata; non duplicare. |
| DOMS | 24–48h da attività muscolare; scade 72h | seleziona muscoli, 0–5, oppure nessuno/non ricordo; per massimo due eventi/giorno. |
| Sport ignoto | subito dopo import, scade 4 giorni | gruppi muscolari coinvolti, una volta per sessione ≥10min; salva override dell'evento. |
| Nutrizione | solo se l'utente usa diario/peso; opzionale settimanale | completezza del diario (sì/parziale/no), trend percepito; calorie solo da diario e pesate, non chiedere stima retrospettiva lunga. |

Limiti: massimo 10 item e budget stimato massimo 5 minuti/locale giorno. Se coda supera limite, rimandare/rinunciare in ordine di informazione; slot post-workout e morning di nuovo giorno hanno priorità, DOMS scade prima. Evitare interrogatorio: mai più di 3 richieste consecutive senza un'azione esplicita; permette “rispondi dopo”. Non mostrare richieste non pertinenti o già coperte da dati automatici.

### Schema Room proposto

Aggiungere entità in `app/src/main/java/app/pulse/data/FeedbackStore.kt` (nome nuovo) o file dedicato analogo, DAO e repository; `PulseDatabase` e migrator in `NutritionStore.kt` (collocazione confermata). Schema normalizzato minimo:

```kotlin
@Entity(tableName = "feedback_items", indices = [Index(value = ["status", "expiresAt"]), Index(value = ["dedupeKey"], unique = true)])
data class FeedbackItemEntity(
  @PrimaryKey val id: String, val kind: String, val category: String,
  val sourceId: String?, val createdAt: Long, val dueAt: Long, val expiresAt: Long,
  val status: String, val priority: Int, val estimatedSeconds: Int,
  val dedupeKey: String, val formulaVersion: Int, val calibrationVersion: Int,
  val contextJson: String, val answeredAt: Long? = null,
  val answerJson: String? = null, val skipReason: String? = null,
  val coachProposalId: String? = null
)

@Entity(tableName = "feedback_daily_budget", primaryKeys = ["localDate"])
data class FeedbackDailyBudgetEntity(
  val localDate: String, val answeredCount: Int, val reservedCount: Int,
  val estimatedSeconds: Int, val updatedAt: Long
)

@Entity(tableName = "calibration_parameters", primaryKeys = ["category", "parameter"])
data class CalibrationParameterEntity(
  val category: String, val parameter: String, val priorMean: Double,
  val priorVariance: Double, val posteriorMean: Double, val posteriorVariance: Double,
  val effectiveN: Double, val sampleCount: Int, val updatedAt: Long,
  val formulaVersion: Int, val isEnabled: Boolean
)
```

Le classi qui sono proposta, non sono già presenti. Risposte/contesto JSON tipizzati via codec/versione; vietato serializzare oggetti arbitrari o valori sensibili non indispensabili. `contextJson` conserva snapshot score standard, componenti/sensori validi, workout ID, data, categoria e versione; non conservare dati grezzi di salute interi se bastano le feature coinvolte. Le date DB sono epoch millis UTC; budget applica `LocalDate` nel fuso dispositivo e aggiorna atomically con timezone. Unicità `dedupeKey` impede duplicate prompt per tipo+sorgente+finestra.

DAO necessari: query pending (status OPEN e expiry > now), insert-ignore dedupe, answer transaction che aggiorna item+budget, expire batch, undo entro finestra supportata, set stato per cancellazione/reset, export/backup conforme policy. Non usare `REPLACE` che cancella il riferimento. Evitare lock/IO nel main thread.

**Migrazione:** schema corrente Room v10 → v11 (o successiva se ramo è avanzato), `Migration(10, 11)` `CREATE TABLE` per nuove tabelle e indici; tutte colonne required con default compatibile. Registrare migration nel builder esistente di `PulseDatabase`; nessuna `fallbackToDestructiveMigration`. Backfill rating da `RatingStore` in transazione/idempotente con mapping fonte e `dedupeKey`, preservando originali; se mappatura perde contesto, lasciare storico read-only e importare solo casi verificati. Se migration multi-versione, costruire catena da ciascuna versione supportata. Testare migrazione con fixture Room v10/DB reale esportato prima del rilascio. `Prefs` contiene soltanto opt-in, impostazioni e stato UI, non entità/risposte aggregate.

### Coach e protezione dati

Coach propone `FeedbackAnswer` con ID item, risposta e riepilogo motivo; applicazione solo dopo conferma esplicita, idem con voto dalla UI. Azione confermata passa dallo stesso use case transactionale, non scrive direttamente in Room. Per dati salute disabilitati: il prompt al Coach non include context snapshot sanitario; l'utente può rispondere localmente alla stessa domanda. Nessun segreto/API key nei payload. Registro trasparente locale degli aggiornamenti e rollback.

## 5. Test unitari JUnit e verifiche automatiche

Implementare i test in `app/src/test/java/app/pulse/data/` (stile dei test già presenti, es. `SleepPlannerTest.kt`, `InsightsTest.kt`). Tutta la matematica deterministica testabile senza Android/Health Connect e senza rete. Nomi proposti:

- `PulseThresholdsTest`: valori 0,33,34,66,67,100; tutte le chiamate usano costanti centrali.
- `ScoresTest`: sonno con/senza fasi, clamp/invalidi, target zero, fase assente; Recupero con tutti i segnali, segnali mancanti/rinormalizzazione, HRV non positivo, SD nulla, baseline minima; punteggio int; TRIMP zone boundary e intervallo >5m, timestamp non ordinati, sample duplicati, ultimo minuto; strain monotona e range 0..21/1 decimale solo formatter.
- `BaselineCoverageTest`: esclusione giorno stesso, 3 misure per singola baseline, 7 giorni aggregati, conteggio unique days e messaggi italiani esatti; no dati → null e non zero.
- `CalibrationEngineTest`: nessuna modifica ESS<5 (standard uguale); 5 in categoria non propaga a un'altra; ESS e half-life; outlier winsorization; duplicate/day max weight; clamp fattore/shift; ordine input non cambia risultato; retraction/reset ripristina standard; snapshot immutato; aggiornamento storico deterministico.
- `SleepPlannerTest`: mantenere test correnti (`debtIsNetAndNeverNegative`, wake/bedtime) e aggiungere divisione intera, incrementi 5, cap 45, fuso/eventi limite, zero nights.
- `TrainingLoadTest`: date/fuso settimana, baseline=0 ratio null, settimane parziali, warnPct 0 e confine soglia, nessuna doppia sessione Hevy/HC.
- `MuscleRecoveryTest`: lista esattamente 16 ID; serie 1/0.5, map sport, ore/fattori a 33/34/66/67, fatigue confini 0.25/0.6, nessun recovery session modifica fatigue, blocco injury, readiness non mostra `hoursLeft`; DOMS sotto 5 voti non cambia H, categoria muscolo isolata.
- `InsightsEffectTest`: media/SD, Cohen's d e Hedges g per gruppi piccoli/uguali/varianza zero, minimum n, bootstrap seed e no claim causale; signal anomaly missing, MAD zero, 2 segnali vs 1, persistenza, plausibility.
- `GoalCalcTest` / `GoalAdjustTest`: Mifflin per sesso e unspecified, activity factors e cap, floor, proteine/macros/water; conteggio workout una volta sola in ogni combinazione; strength kcal <150, enabled false, massimali; nessuna energia attiva mancante interpretata zero vero.
- `WeightTrendTest`: OLS noto, outlier, pesate duplicate/data missing, soglia ≥14/10 giorni; diario completo gate 20/21/28; 2 finestre e limitatore ≤100 kcal/settimana.
- `FeedbackQueueTest`: TTL, dedupe univoco, limite 10/giorno e stima <=300 secondi, timezone cambio giorno, priorità scadenza, skip/undo, atomicità answer+budget e Coach idempotente.
- `PulseDatabaseMigrationTest`: v10→v11 preserva dati già presenti, nuove tabelle/indici, upgrade ripetuto, nessun destructive migration; fixture controllata del DB precedente.

Test di proprietà: punteggi sempre nei range; più HRV a baseline invariata non riduce contributo; maggiore sonno fino al target non riduce score; strain monotono rispetto TRIMP; più tempo dall'allenamento non aumenta fatigue, salvo nuovo carico; calorie aggiustate non contengono due volte la stessa sessione. Aggiungere regression tests con esempi prima/dopo e note di formula version.

**Valutazione nel tempo, non solo test:** loggare localmente previsioni standard e personali separatamente e il target successivo. Report per categoria: MAE e bias per voto/target, calibrazione per intervalli, numerosità/ESS. Usare split temporale (previsione di oggi vs feedback futuro), non ricalcolare outcome usando risposta stessa. Con N<10 mostrare “campione esplorativo”, non proclamare miglioramento; confrontare rolling MAE del modello personale e standard, regressione verso la media e tasso di missing. Non ottimizzare pesi sulla stessa osservazione usata per valutare.

## 6. Piano d'implementazione incrementale e rilascio

Ogni passaggio deve compilare, essere rilasciabile indipendentemente, non cambiare più aree in un unico salto e conservare dati.

1. **Baseline/test e audit dipendenze.** Fissare revisioni e firme dei file; fotografare schema Room v10, lista Migration e store feedback esistente; aggiungere test di regressione delle formule attuali prima del refactor.
2. **Sufficienza e soglie.** Aggiungere `PulseThresholds`, result metadata e messaggi italiani; uniformare `Scores.recoveryLabel`, strain goals e MuscleRecovery; test boundary. Nessuna formula aggiornata ancora.
3. **Zone e qualità dati cardio.** Unificare helper zone e deduplicazione; distinguere score allenamento/quotidiano; aggiungere coverage. Test zone; non ancora Hevy hybrid.
4. **Feedback queue locale.** Nuove entity/DAO/repository e pagina unica Compose, quota 5 min/10 domande, trigger morning/post-workout/evening, scadenza/dedup; Room Migration 10→11. Test migration e budget. Il vecchio rating continua a funzionare.
5. **Migrazione rating idempotente e calibrazione v2.** Categoria PESI/CARDIO/ALTRO/RECUPERO; motore posterior/EWMA ricalcolabile; soglia ESS 5, UI explanatory, undo/reset per categoria; modalità shadow (calcola, non applica) prima del rollout.
6. **Attivazione calibrazione strain/Recovery.** Dopo shadow QA attivare correzioni bounded; standard e personal sempre entrambi disponibili. Alert di insufficient feedback fino a cinque voti; nessun salto retroattivo nel grafico senza indicare versione.
7. **SleepPlanner e sonno/sufficienza.** Aggiungere metadata e messaggi; edge cases / eventi calendario; raccogliere qualità percepita solo dentro budget, inizialmente analytics locale shadow.
8. **Muscoli e DOMS.** Consolidare Hevy set/volume, mantenere baseHours come standard; introdurre prompt DOMS, posterior per muscolo solo dopo 5 voti efficaci/3 sedute; niente ore residue UI.
9. **TDEE, peso e gate diario.** Prima rimuovere doppio conteggio in ogni path (feature flag se necessario), poi implementare OLS, completezza, stimatore TDEE in modalità shadow per due finestre; abilitare aggiornamento limitato successivamente. Non modificare target senza mostrare spiegazione.
10. **Insights statistici.** Aggiungere effect size, numerosità e intervalli; avvisi secondari multisensore dietro guardia disponibilità/qualità/opt-in locale. Nessuna conclusione causale o sanitaria.
11. **Hardening e Coach.** Tutte le azioni dei nuovi prompt via use case di conferma; test consenso health; export/backup e privacy; testi italiani non troncati e accessibilità; validare installazione/dispositivo/permessi e telemetria locale di coverage, non inviare dati.

**Criteri di accettazione globale:** nessun test regressivo rotto; migration v10 dati preservati; nessun percorso conteggia due volte kcal/allenamento; etichette soglie identiche nell'intera app; score formattati correttamente e sempre affiancati da metadata; fino a 4 voti effettivi calibration standard esatta; 5 minuti/10 domande inderogabili; ogni nuovo elemento può essere saltato/annullato; Coach non vede dati salute senza consenso; nessuna attività di recupero non provata altera calcoli.

## 7. Fonti e dichiarazione delle basi

Le formule e gli attuali parametri selezionati sopra sono estratti dal dossier Pulse del 13 dicembre 2026 e verificati contro i file sorgente del repository. Le attribuzioni di letteratura riportate nel dossier (Mifflin–St Jeor, Edwards TRIMP, Tanaka, linee generiche HRV e range proteico) indicano soltanto origini generali, non una validazione del modello combinato Pulse. ACWR è discusso e non va presentato come predittore individuale d'infortunio. Il resto dei numeri marcati nel dossier come scelti (pesi, finestre, rate di aggiornamento, soglie, multipli e coefficienti) va etichettato **euristica/configurazione**, con fonte/versione e data. Non attribuire a uno studio il modello v2 proposto in questa specifica.

