# Widget di Pulse

Cinque widget Glance, tutti ridimensionabili e tutti con il tasto **Live**.

| Widget | Contenuto |
|---|---|
| Pulse (esistente) | Recupero, Sforzo, Sonno di oggi + Live |
| Pulse Calendario | Prossimi impegni dai calendari scelti, più righe se si allarga in altezza + Live |
| Pulse Cibo | Calorie e macro del giorno (macro con altezza sufficiente), Foto piatto, Live |
| Pulse Generale | Tre cerchi, cibo, allenamenti di oggi, Live, Foto piatto |
| Pulse Completo | Tutto insieme: cerchi, cibo con macro, allenamenti, impegni, Live, Foto piatto |

## Comportamento dei tasti
- **Live** apre Pulse direttamente nella conversazione vocale con il Coach (chiede il permesso del microfono la prima volta).
- **Foto piatto** apre la fotocamera, manda la foto al Coach e mostra la card PASTO: il pasto entra nel diario solo dopo la tua conferma.

## Dati
- Recupero, Sforzo, Sonno e allenamenti: gli stessi valori dell'app (database locale).
- Cibo: pasti di oggi e obiettivi di Impostazioni.
- Calendario: solo i calendari spuntati in Impostazioni, Calendario, "Calendari nei widget" (nessuno finché non li scegli). Il Coach può cambiarli con la card CALENDARI_WIDGET.
- Nessuna frase del Coach e nessuna chiamata a Gemini: i widget non usano quota.
- Aggiornamento: a ogni sincronizzazione, a ogni pasto aggiunto o tolto, a ogni cambio dei calendari dei widget, e ogni 30 minuti dal sistema. Gli impegni già finiti spariscono al prossimo aggiornamento.

## Non verificato su telefono
Aspetto reale dei cerchi (sono disegnati come immagini), ridimensionamento sui vari launcher, apertura diretta della voce dal widget.
