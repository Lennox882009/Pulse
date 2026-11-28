# Pulse

Pulse è un'app Android personale per consultare dati di recupero, sonno, attività fisica e alimentazione. È sviluppata in Kotlin e Jetpack Compose e richiede Android 14 o successivo.

## Funzioni attuali

- **Oggi**: recupero (0–100), sforzo (0–21), sonno (0–100), HRV, frequenza cardiaca a riposo, passi e calorie attive.
- **Sonno**: fasi disponibili, efficienza e andamento degli ultimi 7 giorni.
- **Sport**: sessioni degli ultimi 30 giorni con frequenza cardiaca e stima dello sforzo.
- **Cibo**: diario locale di calorie e macronutrienti, salvato in Room.
- **Modalità demo**: dati di esempio esplicitamente etichettati, per provare le schermate senza permessi Health Connect.
- **Calendario facoltativo**: fino a 10 eventi delle successive 24 ore, in sola lettura e solo dopo averlo attivato e concesso il permesso Android.
- **Coach**: chat facoltativa con Google Gemini. Messaggi e contesto di salute/alimentazione inviati al Coach vengono trasmessi a Google.

Pulse legge i dati da Health Connect. Con Fitbit, i dati già sincronizzati in Health Connect possono essere concessi a Pulse tramite i relativi permessi; disponibilità e frequenza dipendono dalle app e dal dispositivo.

I dati di salute e il calendario vengono letti sul dispositivo. Il calendario è disattivato per impostazione predefinita e Pulse non modifica né invia gli eventi. La chat Gemini è opzionale: non inviare informazioni che non vuoi condividere con Google. La chiave Gemini viene cifrata con Android Keystore e non viene inclusa nei backup Android.

## Installazione

Scarica l'APK firmato dalla [pagina Releases](https://github.com/Lennox882009/Pulse/releases). Consenti l'installazione da questa fonte quando Android lo chiede, poi apri Pulse e concedi i permessi Health Connect desiderati.

Gli APK di debug sono disponibili come artifact delle esecuzioni GitHub Actions; non sono adatti a sostituire un'installazione firmata con la release.

## Sviluppo

Apri il repository in Android Studio con JDK 17. Per compilare, eseguire i test unitari e lint:

```powershell
gradle :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Ogni push su `main`/`master` e ogni pull request verso questi rami esegue test, lint e build. Le versioni dei plugin e delle librerie sono raccolte in `gradle/libs.versions.toml`. Per creare una release firmata, configura nei GitHub Actions secrets:

- `PULSE_KEYSTORE_BASE64`
- `PULSE_KEYSTORE_PASSWORD`
- `PULSE_KEY_ALIAS`
- `PULSE_KEY_PASSWORD`

La pubblicazione di un tag nel formato `vMAJOR.MINOR.PATCH` genera l'APK firmato della release.

## Coach Gemini

Crea una chiave API in Google AI Studio e inseriscila in Impostazioni. Il modello si configura lì. Un errore del Coach può dipendere da chiave, modello, quota o rete; non condividere la chiave nei report o negli screenshot.

## Punteggi

Recupero, sforzo e sonno sono stime basate su formule trasparenti in `app/src/main/java/app/pulse/data/Scores.kt`. Non sono misurazioni cliniche né dispositivi medici.
