# Salute e Recupero — specifica

Nuova scheda dell'app per registrare infortuni e malesseri, tenerne conto nei consigli del coach e registrare le sessioni di recupero.

Regola di fondo: **il coach deve poter fare tutto ciò che fa l'utente**, sempre tramite card che l'utente conferma (`CoachActions` / `applyCoachAction`).

## 1. Struttura

Scheda nuova «Salute e Recupero», con una card riassuntiva in alto e due parti: **Salute** e **Recupero**. Nessun widget.

## 2. Salute

- Una sola lista per infortuni e malesseri. Ogni voce ha tipo, gravità da 1 a 5, data di inizio e note libere.
- Sagoma del corpo interattiva. Per gli infortuni si chiede anche il lato (dx/sx); negli altri casi i gruppi muscolari valgono per entrambi i lati.
- Durata inserita dall'utente. Il coach la stima **solo su richiesta**. Se esistono entrambe, l'app le mostra e l'utente sceglie quale usare.
- Il coach può proporre di allungare la durata in base ai dati (ad esempio HRV bassa), sempre con una card da confermare.
- Diario del dolore: promemoria giornaliero con notifica **senza elementi interattivi**; toccandola si apre la sezione Salute. L'orario si imposta nell'app.
- Chiusura: alla scadenza il malanno passa a «in verifica» e arriva una notifica (senza pulsanti) che apre l'app. L'utente sceglie Guarito, Altri giorni o Aggiorna. Se non risponde, la notifica si ripete ogni 2 ore (intervallo impostabile) con una pausa notturna impostabile. **Senza conferma dell'utente il malanno non si chiude mai.** Confermare la card di chiusura proposta dal coach conta come conferma.
- Ricaduta: un malanno concluso si può riaprire.
- Gli allenamenti fatti durante un infortunio ricevono un'etichetta, in Sport e nel contesto inviato al coach.
- Il punteggio Recupero non viene modificato dai malanni: compare solo un'annotazione («influenzato da: malessere»).

## 3. Recupero

- Le sessioni si registrano come gli allenamenti: inserimento manuale e lettura da Health Connect, con controllo dei doppioni.
- Tutti i tipi di recupero sono disponibili. Il coach consiglia **solo quelli scelti dall'utente** come preferiti.
- Stato dei muscoli: formula trasparente in `MuscleLoad.kt`. Il carico sale con gli allenamenti recenti e l'affaticamento scende con il tempo e con le sessioni di recupero. Le zone con infortunio attivo risultano bloccate. Toccando un muscolo si vede da cosa dipende il valore.
- Le sessioni di recupero non cambiano il punteggio Recupero: agiscono solo sull'affaticamento dei muscoli.
- Timer guidato: esercizi in sequenza con durata, generati dal coach; al termine la sessione si registra da sola.
- Consigli del coach mirati agli ultimi allenamenti e allo stato dei muscoli, anche nella schermata «Oggi» al mattino.

## 4. Azioni del coach

| Area | Azioni |
|---|---|
| Malanni | `ADD/EDIT/DELETE_HEALTH_ISSUE`, `CLOSE_HEALTH_ISSUE`, `REOPEN_HEALTH_ISSUE` |
| Durata | `SET_RECOVERY_ESTIMATE` (solo su richiesta), `EXTEND_HEALTH_ISSUE` |
| Diario | `ADD/EDIT/DELETE_PAIN_LOG` |
| Sessioni | `ADD/EDIT/DELETE_RECOVERY_SESSION`, `START_GUIDED_SESSION` |
| Impostazioni | `SET_PREFERRED_RECOVERY_TYPES`, `SET_HEALTH_NOTIFICATIONS` |

## 5. Stile

Si segue lo stile esistente (`Components.kt`, `TodayScreen.kt`), senza emoji:

- Card in vetro con angoli da 24 dp (`PCard`, `glass`), distanziate di 12 dp.
- Pallino colorato da 8 dp prima dei nomi; stati in maiuscolo piccolo e spaziato.
- `SectionHeader` con sottotitolo, `DataList`, `DataRow`, `RowDivider`.
- Colori del tema: `C.recovery` pronto, `C.warn` affaticato o in verifica, `C.bad` bloccato; poi `C.accent`, `C.dim`, `C.text`.
- Pulsante principale `Button` accent, secondario `OutlinedButton`, link `TextButton`.
- Gravità e dolore da 1 a 5 con `RatingButtons`.
- Dettagli in `DetailSheet` con `SheetHeader` e `SheetNote`.
- Testi brevi e sobri, spiegazione in grigio sotto il dato.

## 6. Mockup

### A. Scheda «Salute e Recupero»
```
+---------------------------------+
| (Ring giorni)  IN CORSO         |
|   4 / 10       Ginocchio dx     |
|   giorni       Dolore oggi 2    |
+---------------------------------+
| Stato muscoli                   |
| [sagoma fronte] [retro]         |
| . Pronti 8   . Affaticati 3     |
| . Bloccati 1                    |
+---------------------------------+
| Salute        tocca per i dettagli
| . Ginocchio dx    Gravita 3   > |
| . Influenza  Conclusa 12 nov  > |
|              [+ Nuovo malanno]  |
| Recupero      tocca per i dettagli
| CONSIGLIO DEL COACH             |
| Ieri 10 km di corsa. 10 min di  |
| foam roller sui polpacci.       |
|                      [Avvia]   |
| Stretching  15 min  Oggi      > |
| Yoga 30 min  Health Connect   > |
|             [+ Nuova sessione]  |
+---------------------------------+
```

### B. Nuovo malanno (foglio dal basso)
```
Nuovo malanno
Tipo     ( Infortunio | Malessere | Altro )
Zona     [sagoma: tocca le zone]
Lato     ( Sinistro | Destro )   solo per infortunio
Gravita  [1][2][3][4][5]
Inizio   [10 dic 2026]
Durata   [10] giorni
         Chiedi una stima al coach
Note     [                    ]
                         [Salva]
```

### C. Dettaglio malanno
```
Ginocchio dx - 4 / 10 giorni
[barra di avanzamento]
Durata scelta        10 giorni (tua)
Stima del coach      7-10 giorni
Allenamenti durante  1             >
[Usa la tua]  [Usa la stima]
Diario del dolore
  12 dic   2 / 5
  11 dic   3 / 5
[Aggiorna oggi]
Stima indicativa, non e una diagnosi.
```

### D. Verifica (si apre dalla notifica, senza pulsanti)
```
IN VERIFICA
Il ginocchio dx va meglio?
Il periodo previsto e finito ieri.
[Guarito]
[Altri giorni: 3]
Aggiorna i dettagli
```

### E. Sessione e timer guidato
```
Nuova sessione              Foam roller - 2 di 4
Tipo    [Foam roller]       Polpaccio sinistro
Durata  [15] min            (Ring grande)
Zone    [sagoma]                01:24
Note    [        ]          Prossimo: polpaccio destro
[Salva]                     [Pausa] [Salta] [Termina]
```

### F. Dettaglio muscolo
```
Quadricipiti - 62 % affaticati
Corsa 10 km, ieri          +55
Bici 40 min, 3 giorni fa   +20
Tempo trascorso            -10
Foam roller, oggi           -3
Stima da formula trasparente (MuscleLoad.kt).
```

### G. Impostazioni
```
Recuperi preferiti     [chip selezionabili]
Promemoria diario      20:00        >
Ripeti verifica ogni   2 ore        >
Pausa notturna         22:00-08:00  >
```

### H. Card del coach in chat
```
PROPOSTA
Allungare «Ginocchio dx» di 3 giorni.
HRV sotto la tua media da 4 giorni.
[Correggi]  [Conferma]
```

### Schermata «Oggi»
Sotto `MorningCard`, solo al mattino e solo se c'è un consiglio o un malanno attivo.
```
. Recupero consigliato
Foam roller sui polpacci, 10 min.   [Avvia]
```

## 7. Step di implementazione

Una PR per step, unita solo su autorizzazione dell'utente. Ogni PR include le azioni del coach delle funzioni che introduce.

| # | PR | Contenuto |
|---|---|---|
| 0 | Specifica | Questo documento |
| 1 | Dati | Entità Room (`HealthIssue`, `PainLog`, `RecoverySession`), DAO, migrazione, test |
| 2 | Salute: interfaccia | Scheda, lista, form con sagoma, dettaglio, ricaduta; azioni coach per malanni e diario |
| 3 | Notifiche | Promemoria diario, verifica ogni 2 ore con pausa notturna, apertura della schermata dalla notifica, chiusura solo con conferma |
| 4 | Coach e salute | Contesto per il coach, stima su richiesta, scelta durata, etichetta sugli allenamenti, annotazione sul punteggio Recupero, informativa privacy |
| 5 | Sessioni di recupero | Inserimento manuale, Health Connect con doppioni, preferiti |
| 6 | Stato dei muscoli | Formula in `MuscleLoad.kt` con test, sagoma colorata, dettaglio muscolo |
| 7 | Timer e consigli | Timer guidato, consigli sui preferiti, card in «Oggi» |
