# Da fare

Elenco delle cose rimandate di proposito. Aggiornato il 14 dicembre 2026.

## Segnali extra negli avvisi sulla baseline

Salvare nello storico respirazione, temperatura cutanea e SpO2 (oggi non vengono salvati) e farli entrare nell'avviso «Variazione rispetto alla tua baseline».

- Prima da fare: dopo l'installazione, dare «Accesso aggiuntivo» alla cronologia in Health Connect e lanciare la diagnostica in Impostazioni, per sapere se il Fitbit Air passa davvero questi dati.
- Se arrivano: lettura da Health Connect, nuova tabella con migrazione del database, recupero dei giorni passati, poi collegamento a `BaselineAnomaly` tramite `InsightInput.extraSignals` (il motore li accetta già).
- Se non arrivano: lasciare com'è.

## Scartato di comune accordo (nessuna influenza sull'uso)

- Indicatore di copertura dei dati cardio.
- Test automatico sul consenso Salute del prompt del Coach (richiede di estrarre il prompt dal ViewModel).
