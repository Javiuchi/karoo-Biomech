package es.dinamicas.karoo.ui

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import es.dinamicas.karoo.ant.AntLinkStatus
import es.dinamicas.karoo.ant.AntScanner
import es.dinamicas.karoo.ant.FoundMeter
import es.dinamicas.karoo.data.AntController
import es.dinamicas.karoo.data.DynamicsHub
import es.dinamicas.karoo.data.LiveState
import es.dinamicas.karoo.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

private enum class PedalSettingsSection {
    LINK_AND_ID,
    LIVE_TEST,
}

/** Filtro de ID ANT+ (Auto / Fijado) y prueba/diagnóstico en vivo. */
class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var scrollView: ScrollView
    private var activeTab: PedalSettingsSection = PedalSettingsSection.LINK_AND_ID
    private var expandedSection: PedalSettingsSection? = PedalSettingsSection.LINK_AND_ID

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var liveJob: Job? = null
    private var scanActive = false
    private var deviceScanner: AntScanner? = null
    private var scanningDevices = false
    private var foundMeters: List<FoundMeter> = emptyList()
    private var scanErrorMsg: String? = null

    private var scanListContainer: LinearLayout? = null
    private var diagView: TextView? = null
    private var previewView: PedalLinkPreviewView? = null
    private var liveFieldView: LiveFieldView? = null

    private var currentState: LiveState = AntController.live.value

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        scrollView = ScrollView(this)
        rebuildUi(savedScrollY = 0)
        setContentView(scrollView)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        stopDeviceDiscovery(updateUi = false)
        stopLiveScan(updateUi = false)
        finish()
    }

    override fun onPause() {
        stopDeviceDiscovery(updateUi = false)
        stopLiveScan(updateUi = false)
        super.onPause()
    }

    override fun onDestroy() {
        stopDeviceDiscovery(updateUi = false)
        stopLiveScan(updateUi = false)
        scope.cancel()
        super.onDestroy()
    }

    private fun refreshKeepingScroll() {
        val currentY = if (::scrollView.isInitialized) scrollView.scrollY else 0
        rebuildUi(savedScrollY = currentY)
    }

    private fun channelStatusLabel(status: AntLinkStatus): String = when (status) {
        AntLinkStatus.STARTING -> "Iniciando ANT+"
        AntLinkStatus.SEARCHING -> "Buscando medidor"
        AntLinkStatus.TRACKING -> "Conectado"
        AntLinkStatus.NO_CHANNEL -> "Sin canales ANT+ libres"
        AntLinkStatus.NO_ANT_SERVICE -> "Sin servicio ANT+"
        AntLinkStatus.STOPPED -> "Canal cerrado"
    }

    private fun filterLabel(deviceNumber: Int): String =
        if (deviceNumber > 0) "Filtro #$deviceNumber" else "Auto (ID 0)"

    private fun renderScanList(container: LinearLayout) {
        val cyan = Color.rgb(21, 78, 138)
        val green = Color.rgb(15, 118, 110)
        container.removeAllViews()

        if (!scanErrorMsg.isNullOrBlank()) {
            container.addFull(
                bodyText(scanErrorMsg ?: "", quiet = false).apply {
                    setTextColor(Color.rgb(198, 40, 40))
                    setPadding(0, dpi(6), 0, dpi(2))
                },
            )
        }

        if (scanningDevices && foundMeters.isEmpty()) {
            container.addFull(
                bodyText("Buscando emisores ANT+ de potencia… pedalea un momento si no aparece.", quiet = true)
                    .apply {
                        textSize = 11.5f
                        setPadding(0, dpi(6), 0, dpi(4))
                    },
            )
        }

        if (foundMeters.isNotEmpty()) {
            container.addFull(
                bodyText("Emisores detectados (pulsa para fijar filtro):", quiet = false).apply {
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(0, dpi(8), 0, dpi(4))
                },
            )
            foundMeters.forEach { meter ->
                val isFiltered = prefs.deviceNumber == meter.deviceNumber
                val dynTag = if (meter.sendsDynamics) " · Dinámicas OK" else " · Solo potencia"
                container.addFull(
                    modernButton(
                        text = if (isFiltered) "✓ ${meter.label}$dynTag (Filtro activo)" else "Fijar ${meter.label}$dynTag",
                        selected = isFiltered,
                        accent = if (isFiltered) green else cyan,
                    ) {
                        selectMeter(meter.deviceNumber)
                    }.apply {
                        minHeight = dpi(48)
                        maxLines = 2
                        ellipsize = null
                        gravity = Gravity.START or Gravity.CENTER_VERTICAL
                        setPadding(dpi(10), dpi(6), dpi(10), dpi(6))
                    },
                )
            }
        }
    }

    private fun startDeviceDiscovery() {
        if (scanningDevices) return
        stopLiveScan(updateUi = false)
        scanningDevices = true
        scanErrorMsg = null
        foundMeters = emptyList()
        refreshKeepingScroll()

        val scanner = AntScanner(
            context = applicationContext,
            onUpdate = { map ->
                runOnUiThread {
                    if (!scanningDevices) return@runOnUiThread
                    foundMeters = map.values.sortedBy { it.deviceNumber }
                    val listBox = scanListContainer
                    if (listBox != null) {
                        renderScanList(listBox)
                    } else {
                        refreshKeepingScroll()
                    }
                }
            },
            onError = { msg ->
                runOnUiThread {
                    scanErrorMsg = msg
                    scanningDevices = false
                    refreshKeepingScroll()
                }
            },
        )
        deviceScanner = scanner
        scanner.start()
    }

    private fun stopDeviceDiscovery(updateUi: Boolean = true) {
        val sc = deviceScanner
        deviceScanner = null
        scanningDevices = false
        sc?.stop()
        if (updateUi) {
            refreshKeepingScroll()
        }
    }

    private fun selectMeter(deviceNumber: Int) {
        prefs.deviceNumber = deviceNumber
        if (deviceNumber == 0) {
            AntController.clearDetectedDevice()
        }
        stopDeviceDiscovery(updateUi = false)
        AntController.restart(this)
        refreshKeepingScroll()
    }

    private fun startLiveScan() {
        if (scanActive) return
        scanActive = true
        AntController.acquire(this, HOLDER)
        liveJob?.cancel()
        liveJob = scope.launch {
            AntController.live.collect { st ->
                currentState = st
                val n = st.now
                val dn = prefs.deviceNumber
                val stTxt = channelStatusLabel(st.status)
                diagView?.text =
                    "ANT: $stTxt · din:${if (n.hasDynamics) "SI" else "NO"}\n" +
                        DynamicsHub.pageCountsSummary()
                previewView?.updateTelemetry(
                    deviceNumber = dn,
                    status = st.status,
                    powerW = n.powerW,
                    cadenceRpm = n.cadenceRpm,
                    hasDynamics = n.hasDynamics,
                )
                liveFieldView?.state = st
            }
        }
    }

    private fun stopLiveScan(updateUi: Boolean = true) {
        if (!scanActive && liveJob == null) return
        scanActive = false
        liveJob?.cancel()
        liveJob = null
        AntController.release(HOLDER)
        currentState = AntController.live.value
        if (updateUi) {
            refreshKeepingScroll()
        }
    }

    private fun activeBlockBg(accent: Int): Int {
        val night = isNight()
        if (!night) {
            return when (accent) {
                Color.rgb(0, 230, 118) -> Color.rgb(209, 236, 224)
                Color.rgb(255, 145, 0) -> Color.rgb(245, 226, 200)
                else -> Color.rgb(212, 228, 244)
            }
        }
        return when (accent) {
            Color.rgb(0, 230, 118) -> Color.rgb(18, 66, 46)
            Color.rgb(255, 145, 0) -> Color.rgb(78, 46, 12)
            else -> Color.rgb(18, 60, 88)
        }
    }

    private fun rebuildUi(savedScrollY: Int) {
        val root = vertical()
        val night = isNight()
        val cyan = if (night) Color.rgb(74, 188, 245) else Color.rgb(21, 78, 138)
        val headerBorder = if (night) Color.rgb(104, 152, 204) else Color.rgb(66, 114, 166)
        val amber = Color.rgb(166, 86, 12)
        val green = Color.rgb(15, 118, 110)
        val liveNow = AntController.live.value
        val detectedId = AntController.lastDetectedDeviceNumber
        val tracking = liveNow.status == AntLinkStatus.TRACKING

        val topCard = cardContainer(accentBorder = true).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10f)
                setColor(if (night) Color.rgb(16, 22, 34) else Color.rgb(234, 240, 247))
                setStroke(max(2, dpi(2)), headerBorder)
            }
            addFull(titleText("FILTRO DE POTENCIÓMETRO ANT+"))
            val tabRow = LinearLayout(this@SettingsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dpi(6), 0, 0)
            }
            tabRow.addView(
                modernButton(
                    text = "Vinculación",
                    selected = activeTab == PedalSettingsSection.LINK_AND_ID,
                    accent = cyan,
                ) {
                    activeTab = PedalSettingsSection.LINK_AND_ID
                    expandedSection = PedalSettingsSection.LINK_AND_ID
                    refreshKeepingScroll()
                }.apply {
                    minHeight = dpi(42)
                    maxLines = 1
                },
                LinearLayout.LayoutParams(0, dpi(42), 1f).apply { rightMargin = dpi(4) },
            )
            tabRow.addView(
                modernButton(
                    text = "Diagnóstico en vivo",
                    selected = activeTab == PedalSettingsSection.LIVE_TEST,
                    accent = cyan,
                ) {
                    activeTab = PedalSettingsSection.LIVE_TEST
                    expandedSection = PedalSettingsSection.LIVE_TEST
                    refreshKeepingScroll()
                }.apply {
                    minHeight = dpi(42)
                    maxLines = 1
                },
                LinearLayout.LayoutParams(0, dpi(42), 1f).apply { leftMargin = dpi(4) },
            )
            addFull(tabRow)
        }
        root.addCard(topCard)

        val linkSummary = if (prefs.deviceNumber > 0) {
            "Filtro #${prefs.deviceNumber} · ${if (tracking) "Conectado" else "Buscando"}"
        } else {
            "Auto (ID 0) · ${if (tracking) "Enganchado" else "Sin señal"}"
        }

        if (activeTab == PedalSettingsSection.LINK_AND_ID) {
            addSectionBlock(
                root = root,
                section = PedalSettingsSection.LINK_AND_ID,
                title = "Paso 1 · Filtro ID",
                summary = linkSummary,
                accent = cyan,
                hasActiveOption = prefs.deviceNumber > 0,
            ) { box ->
                box.addFull(
                    bodyText(
                        "En ANT+ no hay sesión bloqueada: Auto (0) engancha cualquier medidor cercano y Fijar ID filtra solo ese número. Volver a Auto no corta el ANT+ (para cerrar el canal usa Detener prueba).",
                        quiet = true,
                    ).apply {
                        textSize = 11.5f
                        setPadding(0, dpi(2), 0, dpi(6))
                    },
                )

                if (prefs.deviceNumber == 0 && detectedId > 0) {
                    box.addFull(
                        modernButton(
                            text = "Fijar filtro al medidor detectado (#$detectedId)",
                            selected = false,
                            accent = green,
                        ) {
                            selectMeter(detectedId)
                        }.apply {
                            minHeight = dpi(48)
                            maxLines = 2
                            ellipsize = null
                            gravity = Gravity.START or Gravity.CENTER_VERTICAL
                            setPadding(dpi(10), dpi(6), dpi(10), dpi(6))
                        },
                    )
                }

                box.addFull(
                    modernButton(
                        text = if (scanningDevices) "Detener búsqueda" else "Buscar sensores ANT+",
                        selected = scanningDevices,
                        accent = if (scanningDevices) amber else cyan,
                    ) {
                        if (scanningDevices) stopDeviceDiscovery(updateUi = true)
                        else startDeviceDiscovery()
                    },
                )

                val listContainer = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                }
                scanListContainer = listContainer
                renderScanList(listContainer)
                box.addFull(listContainer)

                if (prefs.deviceNumber > 0) {
                    box.addFull(
                        modernButton(
                            text = "Volver a Automático\n(quitar filtro #${prefs.deviceNumber})",
                            selected = false,
                            accent = amber,
                        ) {
                            selectMeter(0)
                        }.apply {
                            minHeight = dpi(50)
                            maxLines = 2
                            ellipsize = null
                            gravity = Gravity.CENTER
                            textAlignment = TextView.TEXT_ALIGNMENT_CENTER
                            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
                        },
                    )
                }

                box.addFull(
                    stepperCard(
                        title = if (prefs.deviceNumber == 0) "Filtro: Auto (0)" else "Filtro: #${prefs.deviceNumber}",
                        subtitle = "0 = automático\n1–65535 = filtrar ID concreto",
                        onMinus = {
                            selectMeter((prefs.deviceNumber - 1).coerceAtLeast(0))
                        },
                        onPlus = {
                            selectMeter((prefs.deviceNumber + 1).coerceAtMost(65535))
                        },
                    ),
                )
            }
        }

        val testSummary = when {
            scanActive && tracking -> "Paso 2 (requiere vinculación) · Prueba activa · Conectado"
            scanActive -> "Paso 2 (requiere vinculación) · Prueba activa · Buscando"
            tracking -> "Paso 2 (requiere vinculación) · Enlace activo (Auto)"
            else -> "Paso 2 (requiere vinculación) · En espera"
        }

        if (activeTab == PedalSettingsSection.LIVE_TEST) {
            addSectionBlock(
                root = root,
                section = PedalSettingsSection.LIVE_TEST,
                title = "Prueba y diagnóstico en vivo",
                summary = testSummary,
                accent = cyan,
                hasActiveOption = scanActive,
            ) { box ->
                box.addFull(
                    bodyText(
                        "Depende de la vinculación o filtro previo (Paso 1). Abre el canal de prueba para verificar señal, dinámicas y contadores. Al detenerla se libera este bloque de prueba.",
                        quiet = true,
                    ).apply {
                        textSize = 11.5f
                        setPadding(0, 0, 0, dpi(6))
                    },
                )
                box.addFull(
                    modernButton(
                        text = if (scanActive) "Detener prueba\n(cerrar canal)" else "Iniciar prueba",
                        selected = scanActive,
                        accent = if (scanActive) amber else green,
                    ) {
                        if (scanActive) {
                            stopLiveScan(updateUi = true)
                        } else {
                            startLiveScan()
                            refreshKeepingScroll()
                        }
                    }.apply {
                        maxLines = 2
                        gravity = Gravity.CENTER
                        textAlignment = TextView.TEXT_ALIGNMENT_CENTER
                    },
                )

                val pv = PedalLinkPreviewView(this).apply {
                    val n = currentState.now
                    updateTelemetry(
                        deviceNumber = prefs.deviceNumber,
                        status = currentState.status,
                        powerW = n.powerW,
                        cadenceRpm = n.cadenceRpm,
                        hasDynamics = n.hasDynamics,
                    )
                }
                previewView = pv
                box.addFull(pv, heightPx = dpi(64))

                if (scanActive) {
                    val lfv = LiveFieldView(this).apply {
                        state = currentState
                    }
                    liveFieldView = lfv
                    box.addFull(lfv, heightPx = dpi(205))

                    val diagBox = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(8f)
                            setColor(if (night) Color.rgb(10, 14, 22) else Color.rgb(20, 26, 36))
                            setStroke(max(1, dpi(1)), if (night) Color.rgb(110, 168, 224) else Color.rgb(52, 68, 92))
                        }
                        setPadding(dpi(10), dpi(8), dpi(10), dpi(8))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                        ).apply {
                            topMargin = dpi(8)
                            bottomMargin = dpi(6)
                        }
                    }
                    val dTv = TextView(this).apply {
                        text = "ANT: iniciando\n" + DynamicsHub.pageCountsSummary()
                        textSize = 12.5f
                        maxLines = 2
                        setTextColor(Color.rgb(232, 238, 248))
                    }
                    diagView = dTv
                    diagBox.addView(dTv)
                    box.addFull(diagBox)

                    box.addFull(
                        bodyText(
                            "ANT: enlace, W y rpm\n" +
                                "din: páginas dinámicas\n" +
                                "p10/E0/E1/E2/otr: tramas ANT+",
                            quiet = true,
                        ).apply {
                            textSize = 11.5f
                            setPadding(0, dpi(2), 0, dpi(2))
                        },
                    )
                } else {
                    box.addFull(
                        bodyText("Sin prueba en curso.", quiet = true).apply {
                            textSize = 11.5f
                            setPadding(0, dpi(8), 0, dpi(4))
                        },
                    )
                }
            }
        }

        scanListContainer = null
        scrollView.removeAllViews()
        scrollView.setBackgroundColor(uiTheme().background)
        scrollView.addView(root)
        if (savedScrollY > 0) {
            scrollView.post { scrollView.scrollTo(0, savedScrollY) }
        }
    }

    private fun addSectionBlock(
        root: LinearLayout,
        section: PedalSettingsSection,
        title: String,
        summary: String,
        accent: Int,
        hasActiveOption: Boolean = false,
        buildContent: (LinearLayout) -> Unit,
    ) {
        val isOpen = expandedSection == section
        val night = isNight()
        val secCard = cardContainer(accentBorder = true).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10f)
                setColor(if (isOpen) activeBlockBg(accent) else uiTheme().surface)
                setStroke(max(1, dpi(1)), if (night) Color.rgb(108, 136, 172) else Color.rgb(142, 158, 180))
            }
        }

        val headerBtn = modernButton(
            text = "$title\n$summary",
            selected = isOpen || hasActiveOption,
            accent = if (hasActiveOption && !isOpen) Color.rgb(15, 118, 110) else accent,
        ) {
            val closingThis = expandedSection == section
            if (closingThis && section == PedalSettingsSection.LIVE_TEST) {
                stopLiveScan(updateUi = false)
            }
            expandedSection = if (closingThis) null else section
            refreshKeepingScroll()
        }.apply {
            textSize = 14f
            maxLines = 3
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            minHeight = dpi(54)
            setPadding(dpi(10), dpi(8), dpi(10), dpi(8))
        }
        secCard.addFull(headerBtn)

        if (isOpen) {
            val content = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpi(2), dpi(6), dpi(2), dpi(2))
            }
            buildContent(content)
            secCard.addFull(content)
        }

        root.addCard(secCard)
    }

    private fun stepperCard(
        title: String,
        subtitle: String,
        onMinus: () -> Unit,
        onPlus: () -> Unit,
    ): LinearLayout {
        val night = isNight()
        val boxBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(8f)
            setColor(if (night) Color.rgb(18, 25, 38) else Color.rgb(220, 227, 236))
            setStroke(max(1, dpi(1)), if (night) Color.rgb(104, 132, 168) else Color.rgb(138, 154, 176))
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = boxBg
            setPadding(dpi(8), dpi(6), dpi(8), dpi(8))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dpi(4)
                bottomMargin = dpi(4)
            }
            layoutParams = lp

            addView(
                bodyText(title).apply {
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                },
            )
            addView(
                bodyText(subtitle, quiet = true).apply {
                    textSize = 11.5f
                    maxLines = 2
                    gravity = Gravity.CENTER
                    setPadding(0, 0, 0, dpi(6))
                },
            )
            val row = LinearLayout(this@SettingsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(
                modernButton("−", selected = false, accent = Color.rgb(21, 78, 138), onClick = onMinus).apply {
                    textSize = 16f
                    minWidth = 0
                    minimumWidth = 0
                },
                LinearLayout.LayoutParams(0, dpi(42), 1f).apply { rightMargin = dpi(6) },
            )
            row.addView(
                modernButton("+", selected = false, accent = Color.rgb(21, 78, 138), onClick = onPlus).apply {
                    textSize = 16f
                    minWidth = 0
                    minimumWidth = 0
                },
                LinearLayout.LayoutParams(0, dpi(42), 1f).apply { leftMargin = dpi(6) },
            )
            addView(row)
        }
    }

    private inner class PedalLinkPreviewView(context: Context) : View(context) {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rectF = RectF()

        private var deviceNumber: Int = 0
        private var status: AntLinkStatus = AntLinkStatus.STOPPED
        private var powerW: Int? = null
        private var cadenceRpm: Int? = null
        private var hasDynamics: Boolean = false

        fun updateTelemetry(
            deviceNumber: Int,
            status: AntLinkStatus,
            powerW: Int?,
            cadenceRpm: Int?,
            hasDynamics: Boolean,
        ) {
            this.deviceNumber = deviceNumber
            this.status = status
            this.powerW = powerW
            this.cadenceRpm = cadenceRpm
            this.hasDynamics = hasDynamics
            invalidate()
        }

        private fun fitTextSize(text: String, maxWidth: Float, preferredSize: Float, minSize: Float): Float {
            if (maxWidth <= 4f) return minSize
            var sz = preferredSize
            textPaint.textSize = sz
            while (sz > minSize && textPaint.measureText(text) > maxWidth) {
                sz -= 0.5f
                textPaint.textSize = sz
            }
            return sz
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 8f || h <= 8f) return

            val theme = uiTheme()
            val pad = max(4f, w * 0.02f)
            rectF.set(pad, pad, w - pad, h - pad)
            val r = dp(10f)
            fillPaint.color = if (theme.night) Color.rgb(22, 30, 44) else theme.surface
            canvas.drawRoundRect(rectF, r, r, fillPaint)

            val accent = when (status) {
                AntLinkStatus.TRACKING -> Color.rgb(15, 118, 110)
                AntLinkStatus.SEARCHING, AntLinkStatus.STARTING -> if (theme.night) Color.rgb(92, 176, 236) else Color.rgb(21, 78, 138)
                AntLinkStatus.NO_CHANNEL, AntLinkStatus.NO_ANT_SERVICE -> theme.warning
                AntLinkStatus.STOPPED -> if (theme.night) Color.rgb(138, 162, 194) else theme.grid
            }
            strokePaint.color = accent
            strokePaint.strokeWidth = max(1.5f, dp(1.8f))
            canvas.drawRoundRect(rectF, r, r, strokePaint)

            val dotR = min(h * 0.14f, dp(6f))
            val dotCx = rectF.left + dp(14f)
            val cy = rectF.centerY()
            fillPaint.color = accent
            canvas.drawCircle(dotCx, cy, dotR, fillPaint)

            val leftX = dotCx + dp(12f)
            val rightMargin = dp(12f)
            val availW = max(20f, rectF.right - leftX - rightMargin)

            val filterTxt = if (deviceNumber > 0) "FILTRO #$deviceNumber" else "AUTO (0)"
            val stateLabel = when (status) {
                AntLinkStatus.TRACKING -> "CANAL CONECTADO"
                AntLinkStatus.SEARCHING -> "BUSCANDO"
                AntLinkStatus.STARTING -> "INICIANDO"
                AntLinkStatus.NO_CHANNEL -> "SIN CANAL"
                AntLinkStatus.NO_ANT_SERVICE -> "SIN ANT+"
                AntLinkStatus.STOPPED -> "CANAL CERRADO"
            }
            val titleLine = "$filterTxt · $stateLabel"
            val dynTxt = if (hasDynamics) "FP/PICO/PCO OK" else "SIN DINÁMICAS"
            val subLine = "${powerW?.let { "${it}W" } ?: "—W"} · ${cadenceRpm?.let { "${it}rpm" } ?: "—rpm"} · $dynTxt"

            textPaint.typeface = Typeface.DEFAULT_BOLD
            val titleSz = fitTextSize(titleLine, availW, min(h * 0.28f, dp(14f)), dp(10f))
            textPaint.textSize = titleSz
            textPaint.color = theme.text
            textPaint.textAlign = Paint.Align.LEFT

            textPaint.typeface = Typeface.DEFAULT
            val subSz = fitTextSize(subLine, availW, min(h * 0.23f, dp(12f)), dp(9.5f))
            textPaint.textSize = subSz

            val gap = dp(3f)
            val totalTextH = titleSz + gap + subSz
            val topY = cy - totalTextH * 0.5f + titleSz * 0.85f
            val bottomY = topY + gap + subSz

            textPaint.typeface = Typeface.DEFAULT_BOLD
            textPaint.textSize = titleSz
            textPaint.color = theme.text
            canvas.drawText(titleLine, leftX, topY, textPaint)

            textPaint.typeface = Typeface.DEFAULT
            textPaint.textSize = subSz
            textPaint.color = theme.quiet
            canvas.drawText(subLine, leftX, bottomY, textPaint)
        }
    }

    companion object {
        private const val HOLDER = "pedal-settings-scan"
    }
}