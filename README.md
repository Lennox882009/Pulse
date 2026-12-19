# Pulse

Pulse è un'app Android personale per consultare dati di recupero, sonno, attività fisica e alimentazione. È sviluppata in Kotlin e Jetpack Compose e richiede Android 14 o successivo.

## Funzioni attuali

- **Oggi**: recupero (0–100), sforzo (0–21), sonno (0–100), HRV, frequenza cardiaca a riposo, passi e calorie attive.
- **Salute**: sonno (fasi disponibili, efficienza e andamento degli ultimi 7 giorni), malanni e sessioni di recupero.
- **Sport**: sessioni degli ultimi 30 giorni con frequenza cardiaca e stima dello sforzo.
- **Cibo**: diario locale di calorie e macronutrienti, salvato in Room.
- **Modalità demo**: dati di esempio esplicitamente etichettati, per provare le schermate senza permessi Health Connect.
- **Calendario facoltativo**: fino a 10 eventi delle successive 24 ore, solo dopo averlo attivato e concesso il permesso Android (può anche creare eventi su richiesta).
- **Coach**: chat facoltativa con Google Gemini. Messaggi e contesto di salute/alimentazione inviati al Coach vengono trasmessi a Google.

Pulse legge i dati da Health Connect (e può scrivere allenamenti, peso, idratazione e nutrizione se autorizzato). Con Fitbit, i dati già sincronizzati in Health Connect possono essere concessi a Pulse tramite i relativi permessi; disponibilità e frequenza dipendono dalle app e dal dispositivo.

I dati di salute e il calendario vengono letti sul dispositivo. Il calendario è disattivato per impostazione predefinita e Pulse non invia gli eventi all'esterno; può creare nuovi eventi solo su tua azione esplicita. La chat Gemini è opzionale: non inviare informazioni che non vuoi condividere con Google. La chiave Gemini viene cifrata con Android Keystore e non viene inclusa nei backup Android.

## Installazione

Scarica l'APK firmato dalla [pagina Releases](https://github.com/Lennox882009/Pulse/releases). Consenti l'installazione da questa fonte quando Android lo chiede, poi apri Pulse e concedi i permessi Health Connect desiderati.

Gli APK di debug possono essere generati come artifact avviando manualmente il workflow di GitHub Actions; non sono adatti a sostituire un'installazione firmata con la release.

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

**Chiave gratuita o a pagamento.** Secondo le [condizioni del Gemini API](https://ai.google.dev/gemini-api/terms-archive/terms_12_18_25) (versione del 18 dicembre 2025, da riverificare), con una chiave gratuita Google può usare ciò che invii per migliorare i suoi prodotti e revisori umani possono leggerlo; il testo chiede di non inviare informazioni personali o sensibili. Con una chiave collegata a un progetto Google Cloud con fatturazione attiva Google dichiara di non usare i prompt per migliorare i prodotti. Poiché il Coach riceve dati di salute, per un uso serio ti consigliamo una chiave a pagamento, oppure di non attivare il Coach.

**Spazio economico europeo, Svizzera, Regno Unito.** Le stesse condizioni prevedono che chi rende un'applicazione disponibile a utenti in queste aree usi solo il piano a pagamento. Pulse non distribuisce chiavi: ognuno usa la propria, ed è responsabile di rispettare le condizioni di Google.

**Età e consigli medici.** Le condizioni di Google richiedono almeno 18 anni per usare le API e vietano l'uso per consigli medici o in pratica clinica. Il Coach è informativo, non sostituisce un medico e non fa diagnosi.

## Privacy

- Nessun account, nessun server di Pulse, nessuna analisi d'uso né pubblicità.
- I dati di salute si leggono da Health Connect e si salvano in un database sul telefono. Il backup di Android può includere quel database (è una tua scelta di Android); le chiavi API sono cifrate con Android Keystore e escluse dai backup e dal trasferimento tra telefoni.
- Solo il Coach, se lo attivi, invia dati a Google (vedi sopra). Hevy, se lo colleghi, riceve solo ciò che serve a leggere e creare le schede, con la tua chiave.
- Non incollare mai chiavi, dati di salute o screenshot personali in issue o PR pubbliche. Per problemi di sicurezza vedi [SECURITY.md](SECURITY.md).

## Licenza

[MIT](LICENSE). Puoi copiare, modificare e distribuire il codice liberamente; il software è fornito così com'è, senza garanzie. Pulse non è un dispositivo medico.

## Punteggi

Recupero, sforzo e sonno sono stime basate su formule trasparenti in `app/src/main/java/app/pulse/data/Scores.kt`. Non sono misurazioni cliniche né dispositivi medici.
