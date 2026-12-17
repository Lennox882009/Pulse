# Rendere pubblico il repository

Stato al 17 dicembre 2026. Il repository è privato. Lo scopo è renderlo pubblico senza esporre dati o segreti.

## Verificato

- Nessun file di chiavi nel codice o nella cronologia (keystore, `.env`, `local.properties`, `google-services`) e nessuna chiave API nel testo (ricerca per schemi comuni, non esaustiva).
- La chiave di firma e le password sono segreti di GitHub Actions; nei log compaiono solo come `***`.
- Gli ultimi 15 log della CI non contengono chiavi o dati personali.
- Autori dei commit: l'indirizzo «noreply» di GitHub e quello di Claude; nessun nome o email personale nei file.
- L'app non registra nulla nei log di Android (nessuna chiamata `Log.*`), non ha analisi d'uso né pubblicità, e le chiavi API sono cifrate ed escluse da backup e trasferimento.

## Aggiunto con questa preparazione

`LICENSE` (MIT), `SECURITY.md`, modello di segnalazione con avviso sui dati personali, sezioni «Coach Gemini» e «Privacy» del README con le condizioni di Google sul piano gratuito.

## Da fare a mano, nell'ordine

1. GitHub, Settings, Actions, General: «Fork pull request workflows from outside collaborators», scegliere «Require approval for all outside collaborators».
2. Settings, Code security: attivare «Private vulnerability reporting» (serve a `SECURITY.md`).
3. Facoltativo, Settings, General: togliere «Issues» se non vuoi segnalazioni di altri.
4. Facoltativo: cancellare le esecuzioni vecchie di Actions (Actions, esecuzione, menu a tre punti, Delete workflow run); i log di un repository pubblico sono visibili a tutti.
5. Settings, General, Danger zone: Change visibility, Public.

## Dopo la pubblicazione

- Le esecuzioni di Actions su repository pubblico non consumano i minuti inclusi.
- Con i minuti liberi, una PR separata sistema i testi dentro l'app: «Serve una chiave Gemini (gratuita)» nel Coach e la frase dell'onboarding, che oggi non dicono che la chiave gratuita permette a Google di usare i dati.

## Cosa resta pubblico e non si può togliere

- La cronologia dei commit, con i link alle sessioni di Claude nei messaggi (non apribili da altri, ma visibili).
- Copie e fork fatti da altri, anche se poi il repository tornasse privato.
