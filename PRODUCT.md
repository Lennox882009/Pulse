# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Chi sviluppa l'app e alcuni amici, ognuno con i propri dati e la propria chiave Gemini, in italiano. Tre momenti d'uso confermati:
- **Mattina**: «come sto?» Recupero e sonno della notte per decidere quanto spingere nella giornata.
- **Durante il giorno**: registrare i pasti e vedere calorie e macro rimaste.
- **Sera e settimana**: l'andamento nel tempo per capire se si sta migliorando.

Non è emerso l'uso dopo l'allenamento come momento principale (non confermato).

## Product Purpose

Pulse trasforma i dati di salute già presenti sul telefono in tre numeri leggibili ogni giorno: Recupero, Sforzo e Sonno, più allenamenti e nutrizione, con un coach AI che spiega i dati. Riferimento di prodotto: Bevel. Successo: aprire l'app la mattina e sapere in pochi secondi come regolare la giornata, senza interpretare grafici.

## Positioning

App personale e privata: i dati restano sul telefono (Health Connect e database locale), nessun account, nessun server proprio. L'AI usa la chiave Gemini di ciascun utente.

## Operating Context

- Dati da **Fitbit** sincronizzato con **Health Connect** (Android, minSdk 34); Pulse non parla con Fitbit direttamente.
- Importazione dello storico a blocchi e sincronizzazione incrementale in background.
- Aggiornamento tramite APK installato a mano da GitHub (release firmate); nessuno store.
- Interfaccia in italiano.

## Capabilities and Constraints

- Punteggi Recupero, Sforzo e Sonno con obiettivi e giorno selezionabile; dettaglio con grafici e ipogramma del sonno.
- Nutrizione: inserimento manuale, ricerca Open Food Facts e scansione del codice a barre.
- Coach AI (Gemini), widget, temi (chiaro/scuro/AMOLED, colori).
- Dati sanitari sensibili: nessuna diagnosi medica; i messaggi restano sobri.
- Non deciso: pubblicazione sullo store (oggi solo cerchia privata); sincronizzazione tra più dispositivi.

## Evidence on Hand

Dati reali dell'autore via Health Connect e uno screenshot delle schermate nell'emulatore di prova. Nessun utente esterno né feedback raccolto: non inventarne.

## Product Principles

1. Un solo sguardo risponde a «come sto oggi?» prima di mostrare qualunque dettaglio.
2. I dati dell'utente restano suoi: nessun invio senza una scelta esplicita.
3. Un numero senza origine non si mostra: ogni punteggio si può aprire e spiegare.
4. Meno passaggi possibile per registrare un pasto.
5. Quando mancano dati, dirlo chiaramente invece di riempire.

## Accessibility & Inclusion

Rispettare il movimento ridotto del sistema (già fatto) e la trasparenza ridotta; testi leggibili in chiaro e in scuro. Altre esigenze non ancora raccolte.

## Principio: il coach può fare tutto ciò che può fare l'utente

Il coach AI può inserire, modificare ed eliminare qualunque dato o impostazione che l'utente può toccare nell'app (pasti, acqua, caffeina, peso, obiettivi, profilo, aspetto, e in futuro allenamenti manuali). Ogni azione arriva in chat come card che l'utente conferma con un tocco, o corregge prima di confermare: il coach non cambia nulla da solo. Resta fuori solo ciò che non è un dato dell'utente, come la chiave API di Gemini. Ogni nuova funzione che l'utente può usare a mano va resa disponibile anche al coach (nuovo tipo di azione in `CoachActions` e in `MainViewModel.applyCoachAction`).
