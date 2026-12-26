# Karoo Biomech

[English](#english) · [Español](#español)

---

<a id="english"></a>
# English

Third-party Android extension for **Hammerhead Karoo** (`karoo-ext 1.1.9`) —not part of Hammerhead's stock firmware or official system— designed to display **Garmin-style advanced cycling dynamics** in real time that Hammerhead Karoo does not expose natively (**PCO**, **Power Phase**, **Peak Power Phase**, and **Seated / Standing position**) via direct **ANT+** reading, integrating them in the same view alongside the bilateral metrics Karoo already provides (**L/R Balance**, **Pedaling Smoothness**, and **Torque Effectiveness**), with customizable graphic fields, rotating pages, local/FIT logging, and visual/audio alerts.

The app is configured so that **both the settings menu and on-ride screens support night mode and day mode**, adapting backgrounds, borders, tab hierarchy, and contrast palettes in both environments.

This repository also includes a **companion web utility** (**Karoo Biomech Web**) to transform exports and simplify importing into **Garmin Connect** while preserving and expanding training metrics (excluding internal health-tracking metrics and features exclusive to the Garmin ecosystem).

> **Package:** `es.dinamicas.karoo.v2` · **Min / Target SDK:** Android 8.0 (API 26) / API 34

---

## Downloads, Web Utility & Support

- **Ready-to-install APK (Hammerhead Karoo):** download it from the [**Releases**](https://github.com/Javiuchi/karoo-dinamicas/releases) section of the repository (artifact built at `app/build/outputs/apk/final/Karoo-Biomech.apk`).
- **Web utility (Karoo Biomech — Garmin Connect converter):**
  - **Repository folder:** [`web-karoo-garmin-converter/`](web-karoo-garmin-converter/)
  - **Direct link (`main` branch):** `https://github.com/Javiuchi/karoo-dinamicas/tree/main/web-karoo-garmin-converter`
  - **How to download:** open the folder on GitHub or download the full repository via **Code → Download ZIP** and open the files inside `web-karoo-garmin-converter/`.
- **Support the project:** if this extension or converter saves you time on your rides, you can support development on [**Buy Me a Coffee**](https://buymeacoffee.com/Javiuchi).

---

## Home Screen & Day / Night Modes

<p align="center">
  <img src="docs/images/menu-principal-noche-en.png" width="46%" alt="Karoo Biomech main menu in night mode" />
  <img src="docs/images/menu-principal-dia-en.png" width="46%" alt="Karoo Biomech main menu in day mode" />
</p>

*Left: home screen in **night mode** · Right: home screen in **day mode** (`Language`, `Device pairing`, `Bilateral dynamics`, `Dynamic Cycle`, `Alerts`, and `Rides`).*

---

## Tested Hardware, ANT+ Compatibility & Acknowledgments

- **Reference hardware:** the app was initially tested and developed against all metrics provided by **Favero Assioma PRO** dual-sided power meter pedals.
- **Compatibility with other ANT+ power meters:** it is expected to work with other power meters operating over **ANT+**, not exclusively Favero Assioma PRO duals. However, displayed metrics always depend on the pages/frames actually broadcast by the meter: for example, a **crank-arm** or **hub** power meter cannot report **PCO** (or other bilateral/angular dynamics it does not transmit).
- **Key connection requirement (Bluetooth vs. ANT+):** so Karoo Biomech can open its ANT+ channel without collisions or locks (`NO_CHANNEL`), **pair the power meter to Karoo via Bluetooth** and **leave the ANT+ port free** for the extension to capture.
- **Inspiration & special thanks to Karoo-KPower:** the visual and workflow approach builds on [**Karoo-KPower**](https://github.com/lockevod/Karoo-KPower). **Special thanks** to its developer, **lockevod**, for the idea and reference that inspired this project.
- **Origin & AI iteration:** initial development started from a baseline built with **Claude** via iterative programming; from that starting point, roughly **2.5% of total development** (UI/UX refinements, day/night contrast, *round-robin* alert arbitration, metric integration, and documentation) was carried out with **Gemini**.

---

## Cycling Dynamics (Garmin Style) in Karoo Biomech

### Metrics Hammerhead Karoo does NOT expose natively (core value)
1. **PCO (Platform Center Offset):** lateral displacement of the force application point on the pedal platform in millimeters (`mm`), inward or outward.
2. **Power Phase — PP:** start angle (`°`) and end angle (`°`) of the effective propulsive arc on each crank, plus its total span.
3. **Peak Power Phase — PPP:** angular range (`°`) where the core of peak force is concentrated inside the power phase.
4. **Position on the bike (Seated / Standing):** seated vs. standing detection, cumulative times, and standing counts, together with lap and activity summaries.

### Native Karoo bilateral metrics also integrated in the app
To centralize all biomechanics in one place and enable on-ride alerts/comparisons, Karoo Biomech also includes:
- **L/R Balance (Left/Right Power Balance):** percentage power split between left and right legs.
- **Pedaling Smoothness:** uniformity of torque delivery across the 360° revolution.
- **Torque Effectiveness:** ratio of useful positive torque to total torque applied during the cycle.

---

## Detailed Features

### 1. ANT+ Connection & Sensor Filtering
- **Pairing modes:**
  - **Auto (`ID 0`):** locks onto the first available ANT+ power transmitter in range.
  - **ID Filter (`1–65535`):** restricts listening to a specific serial/ID number (with `−` / `+` step controls and quick actions to lock the last detected meter or return to Auto).
- **ANT+ transmitter scanner:** scans nearby sensors and indicates whether they advertise full dynamics (`Dynamics OK`) or power only.
- **Live diagnostics:** displays link status (`Starting ANT+`, `Scanning meter`, `Connected`, `No free ANT+ channels`, `No ANT+ service`, `Channel closed`), dynamics availability (`YES`/`NO`), current power/cadence, and page counters (`p10`, `E0`, `E1`, `E2`, `otr`).
- **Lifecycle & battery:** the ANT+ channel is acquired only while a ride is recording or a field is visible on screen, with a **30-second** grace period before closing when no consumers remain.

<p align="center">
  <img src="docs/images/filtro-ant-vinculacion-dia-en.png" width="58%" alt="ANT+ power meter filter in day mode" />
</p>

### 2. Dynamic Cycle (On-Ride L/R Dials)
Main graphical screen with two independent dials (**L** and **R**) framed by **two configurable rows of up to 4 metrics each** (top and bottom, no duplicates across rows), with full **day mode and night mode** support:

- **Dial chart styles:**
  - **Minimal arc:** clean rings for PP and PPP.
  - **Filled sector:** translucent wedges over active ranges for rapid glanceability.
  - **Concentric halo:** distinct concentric rings to visually separate power phase and peak power phase without overlapping strokes.
  - *(Palette tuned for **Day** and **Night** modes with contrast halos around angular callouts `°`; in day mode cobalt blue is used for PP and dark magenta/fuchsia for PPP to avoid confusion with OK/alert semantics or background blue; in night mode cyan and neon yellow are prioritized.)*
- **Degree modes:** `Both (PP & PPP)`, `PP only`, `PPP only`, or `No degrees`.
- **Selectable metrics per row (4 slots top / 4 bottom):**

| Group | Available metrics |
| --- | --- |
| **Power** | Instant power (`PWR`, W) · 3s power (`P3S`, W) · Average power (`PAVG`, W) · Max power (`PMAX`, W) · Normalized power (`NP`, W) · % FTP (`FTP`, %) |
| **Cadence** | Instant cadence (`CAD`, rpm) · Average cadence (`CAVG`, rpm) · Max cadence (`CMAX`, rpm) · Min cadence (`CMIN`, rpm) |
| **Position** | % Standing / seated (`STD/SIT`, %) · Standing count (`STANDS`) |
| **Heart rate** | Instant HR (`HR`, bpm) · Average HR (`HRAVG`, bpm) · Max HR (`HRMAX`, bpm) |
| **Speed** | Instant speed (`SPD`, km/h) · Average speed (`ASPD`, km/h) |
| **Distance** | Distance (`DIST`, km) |
| **Grade & elevation** | Grade (`GRD`, %) · Elevation gain (`ELEV`, m) |
| **Other** | Temperature (`TEMP`, °C) · Ride time (`TIME`) |

- **Threshold highlighting:** power, HR, and cadence tiles switch to warning styling when configured limits are exceeded.

<p align="center">
  <img src="docs/images/ciclo-grafico-sector-dia-en.png" width="46%" alt="Filled sector chart style in day mode" />
  <img src="docs/images/ciclo-grados-dia-en.png" width="46%" alt="PP and PPP angular callouts preview in day mode" />
</p>

### 3. Bilateral Dynamics (Rotating L/R Fields)
Two-column comparison view (**LEFT / RIGHT**) covering the 6 core dynamics, engineered as a **rotating field** so you can cycle through them without crowding a single screen:

- **Selection & ordering:** enable/disable pages and reorder them (`↑` / `↓`).
- **Per-field settings:**
  - **Balance:** option to show the bottom average `%`.
  - **PCO:** directional `±15 mm` bar with center marker and reference values.
  - **Smoothness & Torque Effectiveness:** option to show cumulative average.
  - **PP & PPP:** secondary data selector (`Only`, `+ Avg`, `+ Span`, `+ Both`).
- **Field rotation modes:**
  - **On tap (`MANUAL`):** advance manually across enabled pages by tapping the field.
  - **Auto-loop (`AUTO`):** automatic cyclic rotation across active pages. Its **update/rotation rate** is the time each page stays visible before jumping to the next, configurable from the **Advance** menu between **2 and 60 seconds** (6 s default) via slider or `− 1s` / `+ 1s` fine-tuning buttons.
- **`AUDIO` indicator:** high-contrast header badge reflecting live whether the channel has an active rule (`Green` ON, `Red` OFF, `Gray` no rule).

<p align="center">
  <img src="docs/images/dinamica-seleccion-noche-en.png" width="31%" alt="Page selection and ordering in night mode" />
  <img src="docs/images/dinamica-avance-dia-en.png" width="31%" alt="Auto-loop advance settings in day mode" />
  <img src="docs/images/vivo-balance-noche-en.png" width="31%" alt="Live L/R Balance rotating field in night mode" />
</p>

<p align="center">
  <img src="docs/images/vivo-pco-dia-en.png" width="46%" alt="Live PCO rotating field in day mode" />
  <img src="docs/images/vivo-pico-dia-en.png" width="46%" alt="Live Peak Power rotating field in day mode" />
</p>

### 4. Visual, Audio & *Round-Robin* Alert System
Organized into three tabs (**Effort**, **Symmetry**, and **Phases**) with consistent visual criteria across both the settings menu and on-ride day/night views:

- **Multiple & live toggling:** keep **multiple alerts active at once** and **enable or disable them live** (mid-ride) without losing configured thresholds or tones, both from each alert switch and via per-channel or session-wide muting.
- **Effort:**
  - **Power (W):** trigger above max (`50–1500 W`).
  - **HR (bpm):** trigger above max (`80–230 bpm`).
- **Symmetry:**
  - **PCO (mm):** independent left/right threshold (`0–20 mm`).
  - **L/R Balance:** max percentage skew (`0–25 %`).
  - **Cadence (rpm):** outside min/max range (`0–130` / `50–180 rpm`).
- **Phases (PP & PPP):**
  - **Arc:** percentage tolerance (`±%`) relative to reference arcs.
  - **Limits:** max angular deviation at start or end (`°`).
  - **L/R Imbalance:** difference between legs at start, end, or span (`°`).
- **Tones & *round-robin* alternation:**
  - **10 tone profiles** (`Tone A`–`Tone J`, plus `No tone`) with preview (`▶ Test tone`) via `PlayBeepPattern` and `ToneGenerator` fallback.
  - When two or more active, unmuted alerts coincide, they **rotate in alternation** respecting a minimum cooldown of **1.5 seconds** (`1500 ms`) to prevent overlap.
  - **Granular muting:** per-channel mute (`AlertMuteChannel`) or session-wide mute (`RideMuteSession`).

<p align="center">
  <img src="docs/images/alertas-esfuerzo-noche-en.png" width="31%" alt="Effort alerts in night mode" />
  <img src="docs/images/alertas-simetria-dia-en.png" width="31%" alt="Symmetry alerts in day mode" />
  <img src="docs/images/vivo-sonido-grid-dia-en.png" width="31%" alt="Live alert audio controls in day mode" />
</p>

### 5. Local Recording, Recovery & FIT Export
- **Private per-ride storage:**
  - `ride_<id>.csv`: second-by-second time series of power, cadence, balance, position, PCO, and PP/PPP angles.
  - `ride_<id>.json`: activity and lap summaries (circular angular means, PCO means and spread, histograms, durations, and posture changes).
- **Automatic resume:** recovers unclosed sessions after an extension restart (if the gap does not exceed 30 minutes).
- **FIT integration:** emits dynamics fields, session summaries, and posture events (`SEATED` / `STANDING`).

<p align="center">
  <img src="docs/images/actividades-detalle-dia-en.png" width="58%" alt="Ride detail and trend sections in day mode" />
</p>

---

## Web Utility: Karoo Biomech Web (Garmin Connect Converter)

Alongside the extension, the repository includes a **file transformation web page** designed to adapt exported feeds so **Garmin Connect** recognizes and imports them cleanly:

- **Telemetry preservation & expansion:** keeps standard ride data (track, times, laps, power, cadence, speed, distance, elevation/grade, and HR) and adds or normalizes extra performance/analysis metrics when supported by the source file.
- **Scope & explicit exclusions:** does not attempt to synthesize or replicate Garmin's **internal health-tracking system** (e.g., *Body Battery*, sleep, physiological stress, internal recovery/HRV) or hardware/ecosystem features absent from the source.
- **Advisory usage:** because this is a third-party file transformation, validate a test activity after every format update.

---

## Repository Structure (Summary)

- `app/` — Kotlin source code for Karoo Biomech (`ui`, `data`, `ant`, `render`, `extension`), `libs/android_antlib_4-16-0.aar`, and `build.gradle.kts`.
- `web-karoo-garmin-converter/` — **Karoo Biomech** web app to transform exported feeds into a Garmin Connect-compatible format.
- `docs/images/` — Cropped system screenshots (no duplicates: each image illustrates a specific feature or contrast).

---

## Build

- **Requirements:** JDK 17, Android SDK (`compileSdk 34`, `minSdk 26`), `io.hammerhead:karoo-ext:1.1.9`, and `libs/android_antlib_4-16-0.aar`.

```bash
./gradlew assembleDebug
# or
./gradlew assembleRelease