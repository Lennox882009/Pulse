# Principi per le formule dell'app

Regola generale decisa dall'utente (12 dicembre 2026), da rispettare in ogni metrica:

1. Ogni metrica tiene conto del maggior numero possibile di dati disponibili (Fitbit, Hevy, calendario, diario, voti dell'utente).
2. Le formule si tarano nel tempo sull'utente e sui suoi feedback (voti sugli allenamenti, risposte alle domande, correzioni manuali). Il giudizio dell'utente pesa più delle regole generiche.
3. Quello che non ha una base verificabile (studio o dato) non va presentato come preciso: si mostrano fasce e stime, mai false precisioni (es. "ancora circa 33 h").
4. Ogni valore stimato dichiara da cosa dipende e che è una stima.
5. Gli effetti non supportati da studi (es. il recupero attivo che accelera il recupero muscolare) non entrano nel calcolo: al massimo sono note informative.

## Revisione finale (richiesta dell'utente)

Alla fine del lavoro sulle funzioni, rivedere tutte le formule insieme:

- Recupero muscolare: base 48 h, moltiplicatore sulle serie 0,6–1,6, pesi delle serie dure e correzione dal dolore (vedi `formule.md`). Sono valori scelti a mano; gli studi ne sostengono solo la direzione.
- Attribuzione dei muscoli per sport senza pesi.
- Sforzo allenamento, punteggio Recupero, carichi e le altre metriche.
- Come i voti dell'utente (oggi: "Com'è andata?" sugli allenamenti) tarano le formule nel tempo, e se estendere la taratura alle altre metriche.

## Idea da valutare: pagina dei feedback

Una pagina che raggruppa, quando l'app ne ha bisogno, tutte le richieste di feedback (anche decine): voti agli allenamenti, tipo di allenamento, muscoli affaticati, dolore, ecc. Solo su cose recenti. L'utente ha detto che rispondere non gli dà fastidio. Serve a tarare le formule (vedi sopra). Da progettare dopo la revisione delle formule.

## Dove sono i calcoli

Il catalogo aggiornato di tutte le formule è in `docs/formule.md` (da aggiornare a ogni modifica). Il piano di refactoring è in `docs/formule-spec-v2.md`.
