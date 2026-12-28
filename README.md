# Tesla Messages Manager (TMM)

An independent, unofficial Android app that bridges your phone's messages to a Tesla's
infotainment over Bluetooth MAP — and adds an in-car **Grok** (xAI) voice assistant you can talk
to hands-free while driving.

> **Disclaimer:** Not affiliated with, endorsed by, or sponsored by Tesla, Inc. or xAI. "Tesla"
> and "Grok" are trademarks of their respective owners. Use at your own risk.

The app's UI is available in **English** and **German**. Pick a language under **Settings → Language** (System default / Deutsch / English); the Android per-app language picker (**Settings → Apps → TMM → Language**) works too and stays in sync.

## What it does

- **Message bridge** — forwards notifications from messengers (WhatsApp, Telegram, Signal, …) to your
  Tesla so the car reads them aloud, and routes your dictated replies back to the original app.
- **In-car Grok assistant** — start a chat, dictate a question via the car's built-in "reply to
  message" function; the question goes to the xAI Grok API and the answer is injected back as a
  message that the Tesla reads aloud. The default system prompt is tuned for short, TTS-friendly,
  hands-free answers, and you can set your name + edit the prompt in the app.

## How the Grok assistant works

```
Tap "AI chat"  ──►  app injects a "Grok" message  ──►  Tesla reads it aloud
You dictate a question (car reply function)        ──►  app captures it
        ──►  xAI Grok Responses API  ──►  answer cleaned for TTS  ──►  injected back  ──►  read aloud
```

The LLM conversation context is in-memory only and expires after ~120 s of inactivity.

### Voice-addressable contacts

When the Grok assistant is set up, TMM adds a hidden, Tesla-visible **“Grok”** contact so the car
can message it by name. It can also add one optional **voice-address contact** (default
**“xAI Grok”**) — Tesla's voice control recognises a full name more reliably; talking to it is
routed to Grok, which still answers as **“Grok.”** Both contacts exist only while the assistant is
enabled and disappear when you turn it off or remove the API key. Pick a preset, set a custom name,
or disable the extra contact under **Settings → Grok assistant**.

## Requirements

- Android 13+ (minSdk 33).
- A Tesla that exposes messaging over Bluetooth MAP (e.g. MCU2).
- An xAI API key (for the Grok assistant; the bridge works without one).
- Permissions granted in-app: Default SMS app role, Notification access, POST_NOTIFICATIONS, Contacts.

## Install

Download the latest signed APK from the upstream
[Releases](https://github.com/LycheeAPPF/TMM-App/releases) page (upstream project) and install it (you may need to
allow installing from unknown sources). On first launch, complete the setup cards.

## Fork-Build: Debug-APK aus GitHub Actions

Dieser Fork ([janhartje/TMM-App](https://github.com/janhartje/TMM-App)) baut bei jedem Push auf
`main` und `audit/actions-delivery` (oder manuell über **Actions → Debug-APK bauen → Run workflow**)
eine Debug-APK. Der Workflow führt zuerst die JVM-Unit-Tests aus, baut dann die APK, prüft sie mit
`apksigner verify` und legt `app-debug.apk` zusammen mit `SHA256SUMS` als Artefakt
`tmm-debug-apk` ab. Es entsteht kein GitHub Release und keine signierte Produktionsversion.

1. Im Fork unter **Actions** den neuesten erfolgreichen Lauf „Debug-APK bauen“ öffnen.
2. Unten bei **Artifacts** `tmm-debug-apk` herunterladen (GitHub-Login nötig) und die ZIP entpacken.
3. Optional die Prüfsumme vergleichen: `sha256sum --check SHA256SUMS`.
4. `app-debug.apk` auf ein Android-13+-Gerät kopieren und installieren (Installation aus
   unbekannten Quellen für die verwendete App erlauben).
5. App öffnen und die Einrichtungskarten abarbeiten: Standard-SMS-App-Rolle, Benachrichtigungszugriff,
   Benachrichtigungen, Kontakte. Danach das Telefon im Tesla per Bluetooth koppeln (Nachrichtenzugriff
   und Kontaktfreigabe am Fahrzeug erlauben) und in den App-Einstellungen das Tesla-Bluetooth-Gerät auswählen (ohne Auswahl wird ohne Verbindungsprüfung weitergeleitet).

Hinweise:

- Das Artefakt wird 30 Tage aufbewahrt, danach löscht GitHub es; ein neuer Lauf erzeugt es neu.
- Die Debug-APK hat die Paketkennung `io.github.lycheeappf.tmm.debug` und ist **kein Update** der
  Upstream-Release-App; beide lassen sich parallel installieren.
- Debug-Builds werden mit einem Debug-Schlüssel signiert, der sich zwischen Läufen ändern kann.
  Lässt sich eine neuere Debug-APK nicht über die vorherige installieren, die alte Debug-Version
  deinstallieren (App-Daten vorher sichern, sie gehen dabei verloren).
- Der Workflow führt vor Unit-Tests und APK-Bau `:app:lintDebug` aus. Schlägt Lint fehl, entsteht
  kein Artefakt. Er läuft auf `main`, `audit/actions-delivery` und dem temporären Branch
  `ci/android-lint`. Toolchain: AGP 8.10.1, Gradle 8.11.1 (per SHA-256 gepinnt), JDK 17,
  Android-Plattform 36, Build-tools 35.0.0. Unter AGP 8.7.2 stürzte Lint im Compose-Detektor
  `FrequentlyChangingValue` ab.
- Nach dem Bau prüft der Workflow `dist/app-debug.apk` mit `zipalign -c -P 16 4` (Build-tools 35.0.0),
  ohne die APK zu verändern. Das belegt nur die ZIP-Ausrichtung für 16-KB-Speicherseiten, keinen
  Test auf einem Gerät.

## Get an xAI API key

The app never ships an API key. Create one at <https://console.x.ai> and paste it into
**Settings → AI Assistant → xAI API key**. It is stored **encrypted in the Android Keystore**
(AES-256-GCM) and excluded from device backups. Tap **“Test key”** to verify it works right on
the phone — no car or Bluetooth needed; a colour-coded result shows whether the key is valid,
rejected, or the request hit a network/timeout issue.

## Build from source

Requirements: JDK 17 and the Android SDK (API 36).

```bash
./gradlew :app:assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk
```

Maintainers building a **signed release** APK: see [docs/RELEASING.md](docs/RELEASING.md).

## Tests

```bash
./gradlew :app:test     # JVM unit tests
./gradlew :app:lint     # Android lint
```

## Privacy

- Your xAI API key is stored **encrypted** (Android Keystore, AES-256-GCM) and excluded from backups.
- The Grok **conversation context** is kept **in memory only** and discarded after ~120 s of inactivity.
- **Reply attempts** (including dictated text) are logged to a local on-device table
  (`reply_history`) used for diagnostics and retry, and are included in diagnostics exports. This
  data never leaves your device except for the messages you send to your chosen LLM provider (xAI).
- All LLM traffic is HTTPS-only.

## Tech stack

Kotlin · Jetpack Compose · Hilt · Room · DataStore · WorkManager · Retrofit/OkHttp ·
kotlinx.serialization · xAI Responses API.

## License

[GPLv3](LICENSE). Shares conceptual lineage with QKSMS and notification-forwarder patterns; no code
was directly forked.
