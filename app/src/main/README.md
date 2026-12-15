# Karoo Biomech

Extensión para dispositivos **Hammerhead Karoo** enfocada en la visualización en tiempo real y el análisis de dinámicas de pedaleo y métricas de salida de forma clara, estable y configurable.

## Características principales

* **Ciclo Dinámico (`I` / `D`):** visualización circular para pierna izquierda (`I`) y derecha (`D`) con arcos de fase de potencia (FP) y pico de potencia (PPP), estilos configurables (`Arco Puro`, `Sector Relleno`, `Halo Concéntrico`) y **dos filas de 3 campos nativos** (superior e inferior) configurables por hueco (**Izquierda**, **Centro**, **Derecha**) con exclusión mutua para no repetir métricas entre filas.
* **Campo Dinámico / Bloque Rotatorio:** páginas dinámicas configurables (FP, Pico de potencia PPP, Balance IZQ/DER, Cadencia, PCO, Posición sentado/de pie, Tiempo sentado/de pie y Potencia instantánea / media / normalizada), con avance por toque o rotación automática (`Auto-loop`).
* **PCO (Platform Centre Offset):** lectura direccional (`EXT (+)` / `INT (−)`), valores medios y barra gráfica inferior para apreciar la desviación lateral del apoyo.
* **Posición sobre la bicicleta:** seguimiento de tiempo y porcentaje sentado / de pie y número de cambios de postura.
* **Alertas visuales y sonoras:** umbrales configurables y vista previa del tono al seleccionarlo para PCO, arcos de FP/PPP, balance, cadencia, potencia y frecuencia cardíaca.
* **Análisis de actividades:** consulta modular por botones de *Fase de potencia*, *PCO*, *Sentado / pie* y evoluciones (*Amplitud FP*, *Amplitud pico* y *PCO*).
* **Estabilidad de renderizado:** dibujado serializado por vista y tamaños estables para evitar saltos o marcos parásitos en marcha.

## Créditos y agradecimientos

* **Referencia inicial en GitHub:** tomada inicialmente como referencia de ecosistema de **KPower / Karoo Power Extension** (`lockevod` en GitHub), así como de los recursos y ejemplos de la comunidad de extensiones de Hammerhead Karoo (`timklge` y `karoo-ext`).
* **Diseño y desarrollo asistido:** desarrollada con apoyo iterativo de **Gemini**, tras una fase inicial con **Claude**.