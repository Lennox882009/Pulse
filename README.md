# Pulse

App Android ispirata ai tracker di recupero/sforzo/sonno. Kotlin + Jetpack Compose, minSdk 34 (Android 14+).

## Funzioni
- **Oggi**: Recupero (0-100), Sforzo (0-21), Sonno (0-100), HRV, FC a riposo, passi, calorie attive
- **Sonno**: fasi (profondo/REM/leggero), efficienza, ultimi 7 giorni
- **Sport**: sessioni degli ultimi 30 giorni con FC e sforzo
- **Cibo**: diario calorie e macro con obiettivi
- **Coach**: chat con Gemini (chiave gratuita) che conosce i tuoi dati

I dati arrivano da Health Connect (Samsung Health, Garmin, Fitbit, Oura, Pixel Watch...). Restano sul telefono; solo i messaggi al Coach vanno a Google.

## Come ottenere l'APK (GitHub Actions)
1. Crea un repository su GitHub e carica tutto il contenuto di questa cartella (compresa `.github`).
2. Apri la scheda **Actions** > **Build APK** > **Run workflow** (parte anche a ogni push).
3. A fine build scarica l'artifact **pulse-apk** (zip con `app-debug.apk`).
4. Copia l'APK sul telefono e installalo (abilita "Installa app sconosciute").

In alternativa: apri la cartella in Android Studio e usa Build > Build APK(s).

## Coach AI
Crea una chiave su https://aistudio.google.com/apikey e incollala in Impostazioni. Il modello predefinito e `gemini-flash-latest`; puoi cambiarlo nelle Impostazioni.

## Nota sui punteggi
Recupero, Sforzo e Sonno usano formule semplici e trasparenti (vedi `data/Scores.kt`): sono stime, non dispositivi medici.
