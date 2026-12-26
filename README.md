# Karoo Biomech

[English](#english) · [Español](#espanol)

---

<a id="english"></a>
# English

Third-party Android extension for **Hammerhead Karoo** (`karoo-ext 1.1.9`) —not part of Hammerhead's stock firmware or official system— designed to display **Garmin-style advanced cycling dynamics** in real time that Hammerhead Karoo does not expose natively (**PCO**, **Power Phase**, **Peak Power Phase**, and **Seated / Standing position**) via direct **ANT+** reading, integrating them in the same view alongside the bilateral metrics Karoo already provides (**L/R Balance**, **Pedaling Smoothness**, and **Torque Effectiveness**), with customizable graphic fields, rotating pages, local/FIT logging, and visual/audio alerts.

The app is configured so that **both the settings menu and on-ride screens support night mode and day mode**, adapting backgrounds, borders, tab hierarchy, and contrast palettes in both environments.

This repository also includes a **companion web utility** (**Karoo Biomech Web**) to transform exports and simplify importing into **Garmin Connect** while preserving and expanding training metrics (excluding internal health-tracking metrics and features exclusive to the Garmin ecosystem).

> **Package:** `es.dinamicas.karoo.v2` · **Min / Target SDK:** Android 8.0 (API 26) / API 34

[![Buy Me a Coffee](https://img.shields.io/badge/Buy%20Me%20a%20Coffee-FFDD00?style=for-the-badge&logo=buy-me-a-coffee&logoColor=black)](https://buymeacoffee.com/Javiuchi)

---

## Downloads, Web Utility & Support

- **Ready-to-install APK (Hammerhead Karoo):** download it from the [**Releases**](https://github.com/Javiuchi/karoo-dinamicas/releases) section of the repository (artifact built at `app/build/outputs/apk/final/Karoo-Biomech.apk`).
- **Web utility (Karoo Biomech — Garmin Connect converter):**
  - **Repository folder:** [`web-karoo-garmin-converter/`](web-karoo-garmin-converter/)
  - **Direct link (`main` branch):** `https://github.com/Javiuchi/karoo-dinamicas/tree/main/web-karoo-garmin-converter`
  - **How to download:** open the folder on GitHub or download the full repository via **Code → Download ZIP** and open the files inside `web-karoo-garmin-converter/`.
- **Support the project:** if this extension or converter saves you time on your rides, you can support development via the badge above or on [**Buy Me a Coffee**](https://buymeacoffee.com/Javiuchi).

---

## Home Screen & Day / Night Modes

<p align="center">
  <img src="docs/images/menu-principal-noche-en.png" width="52%" alt="Karoo Biomech main menu in night mode" />
</p>

*Karoo Biomech main menu in **night mode** (`Language: English`, `Bilateral dynamics`, `Dynamic Cycle`, `Alerts`, `Rides`, `Device pairing`).*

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
```

---

<a id="espanol"></a>
# Español

Extensión (aplicación Android de terceros) para **Hammerhead Karoo** (`karoo-ext 1.1.9`) —no forma parte del firmware ni del sistema oficial de fábrica de Hammerhead— orientada a mostrar en tiempo real las **dinámicas avanzadas de ciclismo propias del ecosistema Garmin** que el Hammerhead Karoo no expone de forma nativa (**PCO**, **Fase de potencia**, **Pico de potencia** y **Posición sentado/de pie**) mediante lectura directa por **ANT+**, integrándolas además en una misma vista junto con las métricas bilaterales que el Karoo sí ofrece de serie (**Balance I/D**, **Suavidad de pedaleo** y **Eficiencia del par**), con campos gráficos personalizables, pantallas rotativas, registro local/FIT y sistema de alertas visuales y sonoras.

La aplicación está configurada para que **tanto el menú de configuración como la visualización de las pantallas en ruta admitan modo de noche y modo de día**, ajustando fondos, bordes, jerarquía de pestañas y paletas de contraste en ambos entornos.

Este repositorio incluye también una **utilidad web complementaria** (**Karoo Biomech Web**) para transformar exportaciones y facilitar su importación en **Garmin Connect** conservando y ampliando métricas de entrenamiento (excluyendo las métricas internas de seguimiento de salud y funciones exclusivas del ecosistema Garmin).

> **Paquete:** `es.dinamicas.karoo.v2` · **SDK mínimo / objetivo:** Android 8.0 (API 26) / API 34

[![Invítame a un café](https://img.shields.io/badge/Inv%C3%ADtame%20a%20un%20caf%C3%A9-FFDD00?style=for-the-badge&logo=buy-me-a-coffee&logoColor=black)](https://buymeacoffee.com/Javiuchi)

---

## Descargas, utilidad web y apoyo

- **APK listo para instalar (Hammerhead Karoo):** descárgalo desde la sección [**Releases**](https://github.com/Javiuchi/karoo-dinamicas/releases) del repositorio (artefacto compilado en `app/build/outputs/apk/final/Karoo-Biomech.apk`).
- **Utilidad web (Karoo Biomech — conversor para Garmin Connect):**
  - **Carpeta en el repositorio:** [`web-karoo-garmin-converter/`](web-karoo-garmin-converter/)
  - **Enlace directo (rama `main`):** `https://github.com/Javiuchi/karoo-dinamicas/tree/main/web-karoo-garmin-converter`
  - **Cómo descargarla:** abre la carpeta en GitHub o descarga el repositorio completo desde **Code → Download ZIP** y ejecuta/abre los archivos de `web-karoo-garmin-converter/`.
- **Apoyo al proyecto:** si la extensión o el conversor te resultan útiles en tus salidas, puedes invitarme a un café con el botón de arriba o en [**Buy Me a Coffee**](https://buymeacoffee.com/Javiuchi).

---

## Portada y modos día / noche

<p align="center">
  <img src="docs/images/menu-principal-noche.png" width="52%" alt="Menú principal de Karoo Biomech en modo noche" />
</p>

*Menú principal de Karoo Biomech en **modo noche** (`Idioma: Auto`, `Dinámica bilateral`, `Ciclo Dinámico`, `Alertas`, `Actividades`, `Vinculación dispositivo`).*

---

## Hardware probado, compatibilidad ANT+ y agradecimientos

- **Hardware de referencia:** la aplicación ha sido probada y desarrollada inicialmente sobre todas las métricas que aportan los pedales con potenciómetro dual **Favero Assioma PRO** (dual-sided).
- **Compatibilidad con otros potenciómetros ANT+:** previsiblemente funcionará también con otros potenciómetros que operen por el canal **ANT+** sin limitarse en exclusiva a los Favero Assioma PRO duales. No obstante, las métricas mostradas dependerán siempre de las tramas y páginas que el potenciómetro de referencia emita realmente: por ejemplo, un potenciómetro de **biela** o de **buje** no podrá mostrar **PCO** (ni otras dinámicas bilaterales/angulares que no transmita).
- **Requisito clave de conexión (Bluetooth vs. ANT+):** para que Karoo Biomech pueda abrir su canal ANT+ sin colisiones ni bloqueos (`NO_CHANNEL`), es necesario **vincular el potenciómetro al Karoo por Bluetooth** y **dejar el puerto ANT+ libre** para que lo capture la extensión.
- **Inspiración y mención especial a Karoo-KPower:** el planteamiento visual y de flujo se basa en el diseño de [**Karoo-KPower**](https://github.com/lockevod/Karoo-KPower). **Mención especial y agradecimiento** a su desarrollador, **lockevod**, por la idea y el referente que han servido de base para este proyecto.
- **Origen e iteración con IA:** el desarrollo inicial partió de una base construida con **Claude** mediante programación iterativa; sobre ese punto de partida, aproximadamente un **2,5 % del desarrollo total** (refinamientos de UI/UX, contraste día/noche, arbitraje *round-robin* de alertas, integración de métricas y documentación) se ha llevado a cabo a través de **Gemini**.

---

## Dinámicas de ciclismo (estilo Garmin) en Karoo Biomech

### Métricas que Hammerhead Karoo NO muestra de forma nativa (aporte principal)
1. **PCO (Platform Center Offset):** desplazamiento lateral del punto de apoyo sobre la plataforma del pedal en milímetros (`mm`), hacia el interior o el exterior.
2. **Fase de potencia — FP (Power Phase):** ángulo de inicio (`°`) y fin (`°`) del arco efectivo de empuje en cada biela, así como su amplitud.
3. **Pico de potencia — PPP (Peak Power Phase):** tramo angular (`°`) donde se concentra el núcleo de máxima fuerza dentro de la fase de potencia.
4. **Posición sobre la bicicleta (Seated / Standing):** detección de pedaleo sentado o de pie, tiempos acumulados y conteo de levantadas, junto con resúmenes por vuelta y actividad.

### Métricas bilaterales nativas del Karoo también integradas en la app
Para centralizar toda la biomecánica en un solo sitio y permitir alertas/comparativas en ruta, Karoo Biomech incluye también:
- **Balance I/D (Left/Right Power Balance):** reparto porcentual de fuerza entre pierna izquierda y derecha.
- **Suavidad de pedaleo (Pedaling Smoothness):** uniformidad de entrega de par a lo largo de los 360° del giro.
- **Eficiencia del par (Torque Effectiveness):** relación entre el par positivo útil y el par total aplicado en el ciclo.

---

## Funciones detalladas

### 1. Conexión ANT+ y filtrado de sensor
- **Modos de enlace:**
  - **Automático (`ID 0`):** engancha el primer emisor ANT+ de potencia disponible en el entorno.
  - **Filtro por ID (`1–65535`):** restringe la escucha a un número de serie/ID concreto (con controles paso a paso `−` / `+` y acceso rápido para fijar el último medidor detectado o volver a automático).
- **Escáner de emisores ANT+:** busca sensores cercanos e indica si anuncian dinámicas completas (`Dinámicas OK`) o solo potencia.
- **Diagnóstico en vivo:** muestra el estado del enlace (`Iniciando ANT+`, `Buscando medidor`, `Conectado`, `Sin canales ANT+ libres`, `Sin servicio ANT+`, `Canal cerrado`), disponibilidad de dinámicas (`SI`/`NO`), potencia/cadencia actuales y contadores de páginas (`p10`, `E0`, `E1`, `E2`, `otr`).
- **Ciclo de vida y batería:** el canal ANT+ se adquiere solo cuando hay una grabación activa o un campo visible en pantalla, con un margen de gracia de **30 segundos** antes de cerrarlo al quedar sin consumidores.

<p align="center">
  <img src="docs/images/filtro-ant-vinculacion-dia.png" width="58%" alt="Filtro de potenciómetro ANT+ en modo día" />
</p>

### 2. Ciclo dinámico (diales I/D en ruta)
Pantalla gráfica principal con dos diales independientes (**I** y **D**) enmarcados por **dos filas configurables de hasta 4 métricas cada una** (superior e inferior, sin duplicados entre filas), con soporte completo para **modo día y modo noche**:

- **Estilos gráficos del dial:**
  - **Arco minimal:** anillos limpios para FP y PPP.
  - **Sector relleno:** cuñas translúcidas sobre los tramos activos para mejorar la lectura rápida.
  - **Halo concéntrico:** anillos concéntricos diferenciados para separar visualmente la fase de potencia y el pico de potencia sin solapar trazos.
  - *(Paleta ajustada para modo **Día** y **Noche** con halo de contraste en las cotas angulares `°`; en día se emplea azul cobalto para FP y magenta/fucsia oscuro para PPP para evitar confusiones con semántica de OK/alerta o con el azul de fondo; en noche se priorizan cian y amarillo neón.)*
- **Modos de grados:** `Ambos (FP y PPP)`, `Solo FP`, `Solo PPP` o `Sin grados`.
- **Métricas seleccionables por fila (4 huecos arriba / 4 abajo):**

| Grupo | Métricas disponibles |
| --- | --- |
| **Potencia** | Potencia instantánea (`POT`, W) · Potencia 3 s (`P3S`, W) · Potencia media (`PMED`, W) · Potencia máxima (`PMAX`, W) · Potencia normalizada (`NP`, W) · % FTP (`FTP`, %) |
| **Cadencia** | Cadencia instantánea (`CAD`, rpm) · Cadencia media (`CMED`, rpm) · Cadencia máxima (`CMAX`, rpm) · Cadencia mínima (`CMIN`, rpm) |
| **Posición** | % de pie / sentado (`PIE/SEN`, %) · Veces de pie (`DE PIE`) |
| **Frecuencia cardíaca** | FC instantánea (`FC`, bpm) · FC media (`FCMED`, bpm) · FC máxima (`FCMAX`, bpm) |
| **Velocidad** | Velocidad instantánea (`VEL`, km/h) · Velocidad media (`VMED`, km/h) |
| **Distancia** | Distancia (`DIST`, km) |
| **Pendiente y altitud** | Pendiente (`PEND`, %) · Desnivel (`ALT`, m) |
| **Otros** | Temperatura (`TEMP`, °C) · Tiempo de actividad (`TIEMPO`) |

- **Resaltado por umbral:** las tarjetas de potencia, FC y cadencia cambian a estética de aviso cuando se exceden los límites configurados.

<p align="center">
  <img src="docs/images/ciclo-grafico-sector-dia.png" width="46%" alt="Estilo de gráfico Sector relleno en modo día" />
  <img src="docs/images/ciclo-grados-dia.png" width="46%" alt="Vista previa de cotas angulares FP y PPP en modo día" />
</p>

### 3. Dinámica bilateral (campos rotatorios I/D)
Vista comparativa en dos columnas (**IZQ / DER**) con las 6 dinámicas principales, diseñada como **campo rotatorio** para recorrerlas sin saturar una sola pantalla:

- **Selección y orden:** activar/desactivar páginas y reordenarlas (`↑` / `↓`).
- **Configuración por campo:**
  - **Balance:** opción de mostrar el `%` medio inferior.
  - **PCO:** representación direccional `±15 mm` con marca central y valores de referencia.
  - **Suavidad y Eficiencia del par:** opción de mostrar media acumulada.
  - **FP y PPP:** selector de dato secundario (`Solo`, `+ Media`, `+ Longitud`, `+ Ambos`).
- **Modos de rotación del campo:**
  - **Por toque (`MANUAL`):** el ciclista avanza manualmente entre las páginas habilitadas pulsando el campo.
  - **Auto-loop (`AUTO`):** rotación automática cíclica entre las páginas activas. Su **frecuencia de actualización** es el intervalo de tiempo que permanece visible cada página antes de saltar a la siguiente, configurable desde el menú **Avance** entre **2 y 60 segundos** (6 s por defecto), mediante control deslizante o botones de ajuste fino `− 1s` / `+ 1s`.
- **Indicador `SONIDO`:** badge de alto contraste en la cabecera que refleja en vivo si el canal tiene regla activa (`Verde` ON, `Rojo` OFF, `Gris` sin regla).

<p align="center">
  <img src="docs/images/dinamica-seleccion-noche.png" width="31%" alt="Selección y orden de páginas en modo noche" />
  <img src="docs/images/dinamica-avance-dia.png" width="31%" alt="Configuración de avance Auto-loop en modo día" />
  <img src="docs/images/vivo-balance-noche.png" width="31%" alt="Campo rotatorio Balance I/D en vivo en modo noche" />
</p>

<p align="center">
  <img src="docs/images/vivo-pco-dia.png" width="46%" alt="Campo rotatorio PCO en vivo en modo día" />
  <img src="docs/images/vivo-pico-dia.png" width="46%" alt="Campo rotatorio Pico de potencia en vivo en modo día" />
</p>

### 4. Sistema de alertas visuales, sonoras y despacho *round-robin*
Organizado en tres pestañas (**Esfuerzo**, **Simetría** y **Fases**) con criterios visuales coherentes tanto en el menú de configuración como en ruta en modo día y noche:

- **Activación múltiple y en vivo:** se pueden tener **varias alertas activas a la vez** y **activarlas o desactivarlas en vivo** (en medio de la salida) sin perder los umbrales ni el tono ya configurados, tanto desde el interruptor de cada alerta como mediante el silenciado por canal o global de la sesión.
- **Esfuerzo:**
  - **Potencia (W):** aviso al superar el máximo (`50–1500 W`).
  - **FC (ppm):** aviso al superar el máximo (`80–230 ppm`).
- **Simetría:**
  - **PCO (mm):** umbral independiente izquierdo/derecho (`0–20 mm`).
  - **Balance I/D:** desvío máximo porcentual (`0–25 %`).
  - **Cadencia (rpm):** fuera de rango mín./máx. (`0–130` / `50–180 rpm`).
- **Fases (FP y PPP):**
  - **Arco:** tolerancia porcentual (`±%`) respecto a los arcos de referencia.
  - **Límites:** desviación angular máxima en inicio o fin (`°`).
  - **Desfase I/D:** diferencia entre piernas en inicio, fin o amplitud (`°`).
- **Tonos y alternancia (*round-robin*):**
  - **10 perfiles de tono** (`Tono A`–`Tono J`, además de `Sin tono`) con preescucha (`▶ Probar tono`) vía `PlayBeepPattern` y respaldo `ToneGenerator`.
  - Cuando coinciden dos o más alertas activas y no silenciadas, se **alternan en rotación** respetando un enfriamiento mínimo de **1,5 segundos** (`1500 ms`) para evitar solapamientos.
  - **Silenciado granular:** mute por canal (`AlertMuteChannel`) o global de la sesión (`RideMuteSession`).

<p align="center">
  <img src="docs/images/alertas-esfuerzo-noche.png" width="31%" alt="Alertas de esfuerzo en modo noche" />
  <img src="docs/images/alertas-simetria-dia.png" width="31%" alt="Alertas de simetría en modo día" />
  <img src="docs/images/vivo-sonido-grid-dia.png" width="31%" alt="Control de sonido de alertas en vivo en modo día" />
</p>

### 5. Grabación local, recuperación y exportación FIT
- **Almacenamiento privado por salida:**
  - `ride_<id>.csv`: serie temporal segundo a segundo de potencia, cadencia, balance, posición, PCO y ángulos FP/PPP.
  - `ride_<id>.json`: resumen de actividad y vueltas (medias circulares angulares, medias y dispersión de PCO, histogramas, tiempos y cambios de postura).
- **Reanudación automática:** recupera sesiones no cerradas tras un reinicio de la extensión (si el corte no supera los 30 minutos).
- **Integración FIT:** emisión de campos de dinámicas, resúmenes de sesión y eventos de postura (`SEATED` / `STANDING`).

<p align="center">
  <img src="docs/images/actividades-detalle-dia.png" width="58%" alt="Detalle de actividad y secciones de evolución en modo día" />
</p>

---

## Utilidad web: Karoo Biomech Web (conversor para Garmin Connect)

Junto con la extensión, el repositorio incluye una **página web de transformación de archivos** pensada para adaptar los feeds exportados y lograr que **Garmin Connect** los reconozca e importe de forma limpia:

- **Conservación y ampliación de telemetría:** mantiene los datos de salida habituales (trazado, tiempos, vueltas, potencia, cadencia, velocidad, distancia, altimetría/pendiente y FC) e incorpora o normaliza métricas adicionales de rendimiento/análisis cuando el fichero de origen lo permite.
- **Alcance y exclusiones explícitas:** no intenta sintetizar ni replicar métricas del **sistema interno de seguimiento de salud** de Garmin (p. ej. *Body Battery*, sueño, estrés fisiológico, recuperación/HRV interna) ni funciones exclusivas de hardware/ecosistema Garmin que no existan en el origen.
- **Uso orientativo:** al tratarse de una transformación de ficheros de terceros, conviene validar una actividad de prueba tras cada actualización de formato.

---

## Estructura del repositorio (resumen)

- `app/` — Código Kotlin de la extensión Karoo Biomech (`ui`, `data`, `ant`, `render`, `extension`), `libs/android_antlib_4-16-0.aar` y `build.gradle.kts`.
- `web-karoo-garmin-converter/` — Aplicación web **Karoo Biomech** para transformar feeds exportados a un formato compatible con Garmin Connect.
- `docs/images/` — Capturas de pantalla recortadas del sistema (sin duplicados: cada imagen ilustra una función o contraste concreto).

---

## Compilación

- **Requisitos:** JDK 17, Android SDK (`compileSdk 34`, `minSdk 26`), `io.hammerhead:karoo-ext:1.1.9` y `libs/android_antlib_4-16-0.aar`.

```bash
./gradlew assembleDebug
# o
./gradlew assembleRelease
```