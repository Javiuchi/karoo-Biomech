# Karoo Biomech

Extensión (aplicación Android de terceros) para **Hammerhead Karoo** (`karoo-ext 1.1.9`) —no forma parte del firmware ni del sistema oficial de fábrica de Hammerhead— orientada a mostrar en tiempo real las **dinámicas avanzadas de ciclismo propias del ecosistema Garmin** que el Hammerhead Karoo no expone de forma nativa (**PCO**, **Fase de potencia**, **Pico de potencia** y **Posición sentado/de pie**) mediante lectura directa por **ANT+**, integrándolas además en una misma vista junto con las métricas bilaterales que el Karoo sí ofrece de serie (**Balance I/D**, **Suavidad de pedaleo** y **Eficiencia del par**), con campos gráficos personalizables, pantallas rotativas, registro local/FIT y sistema de alertas visuales y sonoras.

La aplicación está configurada para que **tanto el menú de configuración como la visualización de las pantallas en ruta admitan modo de noche y modo de día**, ajustando fondos, bordes, jerarquía de pestañas y paletas de contraste en ambos entornos.

Este repositorio incluye también una **utilidad web complementaria** (**Karoo Biomech Web**) para transformar exportaciones y facilitar su importación en **Garmin Connect** conservando y ampliando métricas de entrenamiento (excluyendo las métricas internas de seguimiento de salud y funciones exclusivas del ecosistema Garmin).

> **Paquete:** `es.dinamicas.karoo.v2` · **SDK mínimo / objetivo:** Android 8.0 (API 26) / API 34

---

## Descargas y utilidad web

- **APK listo para instalar (Hammerhead Karoo):** descárgalo desde la sección [**Releases**](https://github.com/Javiuchi/karoo-dinamicas/releases) del repositorio (artefacto compilado en `app/build/outputs/apk/final/Karoo-Biomech.apk`).
- **Utilidad web (Karoo Biomech — conversor para Garmin Connect):**
  - **Carpeta en el repositorio:** [`web-karoo-garmin-converter/`](web-karoo-garmin-converter/)
  - **Enlace directo (rama `main`):** `https://github.com/Javiuchi/karoo-dinamicas/tree/main/web-karoo-garmin-converter`
  - **Cómo descargarla:** abre la carpeta en GitHub o descarga el repositorio completo desde **Code → Download ZIP** y ejecuta/abre los archivos de `web-karoo-garmin-converter/`.

---

## Portada y modos día / noche

<p align="center">
  <img src="docs/images/menu-principal-noche.png" width="46%" alt="Menú principal de Karoo Biomech en modo noche" />
  <img src="docs/images/menu-principal-dia.png" width="46%" alt="Menú principal de Karoo Biomech en modo día" />
</p>

*Izquierda: portada en **modo noche** · Derecha: portada en **modo día** (`Vinculación dispositivo`, `Dinámica bilateral`, `Ciclo Dinámico`, `Alertas` y `Actividades`).*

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

## Apoyo al proyecto

**Karoo Biomech** es gratuita y de uso libre. Si te resulta útil en ruta o te ahorra tiempo con el flujo de Garmin Connect, puedes invitarme a un café de forma totalmente voluntaria:

[![Buy Me a Coffee](https://img.shields.io/badge/Buy%20Me%20a%20Coffee-inv%C3%ADtame%20a%20un%20caf%C3%A9-FFDD00?style=flat&logo=buy-me-a-coffee&logoColor=black)](https://buymeacoffee.com/javiuchi)

---

## Compilación

- **Requisitos:** JDK 17, Android SDK (`compileSdk 34`, `minSdk 26`), `io.hammerhead:karoo-ext:1.1.9` y `libs/android_antlib_4-16-0.aar`.

```bash
./gradlew assembleDebug
# o
./gradlew assembleRelease