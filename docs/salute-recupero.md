# Salute e Recupero — specifica

La scheda Sonno diventa la scheda **Salute** e raccoglie, oltre al sonno, infortuni, malesseri e sessioni di recupero. Serve a registrare infortuni e malesseri, tenerne conto nei consigli del coach e registrare le sessioni di recupero.

Regola di fondo: **il coach deve poter fare tutto ciò che fa l'utente**, sempre tramite card che l'utente conferma (`CoachActions` / `applyCoachAction`).

## 1. Struttura

La scheda **Sonno** esistente si chiama ora **Salute**. In cima c'è un selettore a tre voci (`PillSelector`, lo stesso usato in Sport):

- **Sonno**: la schermata attuale, invariata.
- **Malanni**: lista, form con sagoma, dettaglio, diario del dolore.
- **Recupero**: sessioni, timer guidato, consigli del coach (PR successive).

Le tre sezioni sono separate e si raggiungono solo dal selettore. Nessun widget. Il coach ha un'azione per aprire ciascuna sezione (`APRI_SALUTE`, con il campo `sezione`: sonno, malanni, recupero).

## 1 bis. Decisioni di integrazione con il codice esistente

- **Un solo modello dei muscoli.** Non si crea `MuscleLoad.kt`: si estende `MuscleRecovery` (sezione Corpo dello Sport). Un infortunio attivo su una zona blocca i muscoli corrispondenti. Le sessioni di recupero **non** modificano le ore di recupero residue: sono solo informative (vedi sezione 3). Il dettaglio del muscolo (Corpo) mostra da cosa dipende il valore.
- **Consigli.** I consigli del coach sul recupero entrano nel «Consiglio per oggi» (`TodayAdvice`, notifica del mattino e card Oggi), non in una card separata.
- **Sagoma.** La zona di un malanno si sceglie con le sagome di `BodyUi.kt` (`BodyShapes`), le stesse di Corpo.
- **Silenzio notturno.** Si usa l'orario di silenzio già presente nelle impostazioni delle notifiche (`quietStartMinute`, `quietEndMinute`), senza una seconda pausa.
- **Etichette.** Un allenamento fatto durante un infortunio riceve un'etichetta accanto al tipo (`KindTag`) in Sport e nel Calendario.
- **Backup.** Le tabelle nuove sono già nel backup (copia dell'intero database); `Backup.DB_VERSION` segue la versione del database, con un test che lo controlla.
- **Nomi delle azioni.** Come nel resto dell'app, i tag delle azioni del coach sono in italiano e vanno descritti anche nel prompt del coach (`MainViewModel`).

## 2. Salute

- Una sola lista per infortuni e malesseri. Ogni voce ha tipo, gravità da 1 a 5, data di inizio e note libere.
- Sagoma del corpo interattiva. Per gli infortuni si chiede anche il lato (dx/sx); negli altri casi i gruppi muscolari valgono per entrambi i lati.
- Durata inserita dall'utente. Il coach la stima **solo su richiesta**. Se esistono entrambe, l'app le mostra e l'utente sceglie quale usare.
- Il coach può proporre di allungare la durata in base ai dati (ad esempio HRV bassa), sempre con una card da confermare.
- Diario del dolore: promemoria giornaliero con notifica **senza elementi interattivi**; toccandola si apre la sezione Salute. L'orario si imposta nell'app.
- Chiusura: alla scadenza il malanno passa a «in verifica» e arriva una notifica (senza pulsanti) che apre l'app. L'utente sceglie Guarito, Altri giorni o Aggiorna. Se non risponde, la notifica si ripete ogni 2 ore (intervallo impostabile) (nel rispetto del silenzio notturno). **Senza conferma dell'utente il malanno non si chiude mai.** Confermare la card di chiusura proposta dal coach conta come conferma.
- Ricaduta: un malanno concluso si può riaprire.
- Gli allenamenti fatti durante un infortunio ricevono un'etichetta, in Sport e nel contesto inviato al coach.
- Il punteggio Recupero non viene modificato dai malanni: compare solo un'annotazione («influenzato da: malessere»).

## 3. Recupero

- Le sessioni si registrano come gli allenamenti: inserimento manuale e lettura da Health Connect, con controllo dei doppioni.
- Tutti i tipi di recupero sono disponibili. Il coach consiglia **solo quelli scelti dall'utente** come preferiti.
- Stato dei muscoli: modello `MuscleRecovery` già usato in Corpo. Il carico sale con gli allenamenti recenti e l'affaticamento scende con il tempo. Le zone con infortunio attivo risultano bloccate. Toccando un muscolo si vede da cosa dipende il valore.
- **Le sessioni di recupero sono solo informative.** Non cambiano il punteggio Recupero e non riducono l'affaticamento dei muscoli: gli studi non mostrano un effetto affidabile e misurabile. Compaiono nel dettaglio del muscolo come informazione, senza alcun valore numerico. Questo coincide con il comportamento di `MuscleRecovery` su `main` e con `docs/formule.md`.
- Timer guidato: esercizi in sequenza con durata, generati dal coach; al termine la sessione si registra da sola.
- Consigli del coach mirati agli ultimi allenamenti e allo stato dei muscoli, anche nella schermata «Oggi» al mattino.

## 4. Azioni del coach

Ogni azione dell'utente ha la sua; tutte passano da una card da confermare (`ActionSpec` in `CoachActions.kt`, gestore in `MainViewModel`).

| Area | Azioni |
|---|---|
| Apertura | `APRI_SALUTE` (sonno, malanni, recupero) |
| Malanni | `MALANNO_AGGIUNGI`, `MALANNO_MODIFICA`, `MALANNO_ELIMINA`, `MALANNO_CHIUDI`, `MALANNO_RIAPRI` |
| Durata | `MALANNO_STIMA` (solo su richiesta), `MALANNO_ESTENDI` |
| Diario | `DOLORE_AGGIUNGI`, `DOLORE_MODIFICA`, `DOLORE_ELIMINA` |
| Sessioni | `RECUPERO_AGGIUNGI`, `RECUPERO_MODIFICA`, `RECUPERO_ELIMINA`, `RECUPERO_GUIDATO` |
| Impostazioni | `RECUPERI_PREFERITI`, `NOTIFICHE` (campi nuovi: diario, verifica) |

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

### A. Scheda Salute, sezione Malanni (selettore in cima: Sonno | Malanni | Recupero)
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
Recupero: foam roller, oggi   (solo informativo, nessun effetto sul valore)
Stima da formula trasparente (MuscleRecovery).
```

### G. Impostazioni
```
Recuperi preferiti     [chip selezionabili]
Promemoria diario      20:00        >
Ripeti verifica ogni   2 ore        >
Silenzio notturno      come le notifiche  >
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

Il codice nuovo va accanto a quello esistente senza sovrascriverlo, in particolare in `CoachActions.kt`, `MainViewModel.kt`, `MainActivity.kt`, `SettingsScreen.kt`, `Notifier.kt`, `Prefs.kt` e `MuscleRecovery.kt`.

Una PR per step, unita solo su autorizzazione dell'utente. Ogni PR include le azioni del coach delle funzioni che introduce.

| # | PR | Contenuto |
|---|---|---|
| 0 | Specifica | Questo documento |
| 1 | Dati | Entità Room (`HealthIssue`, `PainLog`, `RecoverySession`), DAO, migrazione, test |
| 2 | Salute: interfaccia | Sonno rinominata Salute con selettore a tre voci; sezione Malanni (lista, form con sagoma, dettaglio, diario, ricaduta); azioni coach per apertura, malanni e diario |
| 3 | Notifiche | Promemoria diario, verifica ogni 2 ore nel rispetto del silenzio notturno, apertura della schermata dalla notifica, chiusura solo con conferma |
| 4 | Coach e salute | Contesto per il coach, stima su richiesta, scelta durata, etichetta sugli allenamenti, annotazione sul punteggio Recupero, informativa privacy |
| 5 | Sessioni di recupero | Inserimento manuale, Health Connect con doppioni, preferiti |
| 6 | Stato dei muscoli | Estensione di `MuscleRecovery`: zone bloccate dagli infortuni, dettaglio muscolo, test. Le sessioni di recupero restano solo informative |
| 7 | Timer e consigli | Timer guidato, consigli sui preferiti, card in «Oggi» |
