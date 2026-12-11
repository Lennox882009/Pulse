# Agenti di revisione UI

Sette subagent di Claude Code, ognuno responsabile di una parte della UI in `app/src/main/java/app/pulse/ui/`.
Sono **di sola lettura** (`Read`, `Grep`, `Glob`): segnalano problemi, non modificano il codice.
Le correzioni si valutano dopo, leggendo i report.

| Agente | Area | File |
|---|---|---|
| `pulse-ui-design-system` | Tema e componenti condivisi | Theme, Glass, GlassField, Components, Motion, Skeleton, Markdown, Trend |
| `pulse-ui-today` | Home e navigazione temporale | TodayScreen, DayNav, HistoryNav |
| `pulse-ui-workouts` | Allenamenti | WorkoutsScreen, WorkoutExtras, HevyUi, HevyExercisesUi, Rating |
| `pulse-ui-body-nutrition` | Corpo, sonno, nutrizione | BodyUi, BodyLog, SleepScreen, Hypnogram, NutritionScreen, FoodSearch, GoalSetup |
| `pulse-ui-metrics` | Metriche, grafici, insight | MetricDetailScreen, Detail, Charts, InsightsUi, TrainingLoadUi |
| `pulse-ui-coach` | Coach, chat, voce | CoachScreen, CoachSettings, CoachStyleUi, ChatHistoryUi, VoiceUi |
| `pulse-ui-settings-onboarding` | Impostazioni, onboarding, backup | SettingsScreen, CalendarSettings, OnboardingScreen, BackupUi |

## Uso

In Claude Code: `usa pulse-ui-today per controllare la schermata Oggi`, oppure lancia tutti in parallelo e confronta i report.

## Regola di confine

Ogni agente analizza solo i propri file. Se trova un problema altrove lo elenca in una sezione "Fuori area" senza approfondirlo.
