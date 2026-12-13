package es.dinamicas.karoo.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import es.dinamicas.karoo.ant.AntLinkStatus
import es.dinamicas.karoo.data.AntController
import es.dinamicas.karoo.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.max

private enum class PedalSettingsSection {
    SELECTION_MODE,
    MANUAL_ID,
    LIVE_SCAN,
}

/** Configuración desplegable de detección y enlace ANT+ de los pedales. */
class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var scrollView: ScrollView
    private var expandedSection: PedalSettingsSection? = null

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var liveJob: Job? = null
    private var scanActive = false
    private var liveStatusView: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        scrollView = ScrollView(this)
        rebuildUi(savedScrollY = 0)
        setContentView(scrollView)
    }

    override fun onPause() {
        stopLiveScan(updateUi = false)
        super.onPause()
    }

    override fun onDestroy() {
        stopLiveScan(updateUi = false)
        scope.cancel()
        super.onDestroy()
    }

    private fun refreshKeepingScroll() {
        val currentY = if (::scrollView.isInitialized) scrollView.scrollY else 0
        rebuildUi(savedScrollY = currentY)
    }

    private fun startLiveScan() {
        if (scanActive) return
        scanActive = true
        AntController.acquire(this, HOLDER)
        liveJob?.cancel()
        liveJob = scope.launch {
            AntController.live.collect { st ->
                val n = st.now
                val dn = prefs.deviceNumber
                val modeTxt = if (dn == 0) "Automático" else "ID ANT+ #$dn"
                val stTxt = when (st.status) {
                    AntLinkStatus.STARTING -> "Iniciando ANT+…"
                    AntLinkStatus.SEARCHING -> "Buscando medidor por ANT+…"
                    AntLinkStatus.TRACKING -> "Enganchado"
                    AntLinkStatus.NO_CHANNEL -> "Sin canales ANT+ libres"
                    AntLinkStatus.NO_ANT_SERVICE -> "Sin servicio ANT+"
                    AntLinkStatus.STOPPED -> "Detenido"
                }
                liveStatusView?.text =
                    "Modo: $modeTxt · Estado: $stTxt\n" +
                        "Potencia: ${n.powerW ?: "—"} W · Cadencia: ${n.cadenceRpm ?: "—"} rpm · Dinámicas: ${if (n.hasDynamics) "SI" else "NO"}"
            }
        }
    }

    private fun stopLiveScan(updateUi: Boolean = true) {
        if (!scanActive && liveJob == null) return
        scanActive = false
        liveJob?.cancel()
        liveJob = null
        AntController.release(HOLDER)
        if (updateUi) {
            refreshKeepingScroll()
        }
    }

    private fun rebuildUi(savedScrollY: Int) {
        val root = vertical()
        val cyan = Color.rgb(0, 229, 255)
        val amber = Color.rgb(255, 145, 0)
        val green = Color.rgb(0, 230, 118)

        val topCard = cardContainer(accentBorder = true).apply {
            addFull(titleText("DETECCIÓN DE PEDALES"))
            addFull(
                bodyText(
                    "Pulsa en cada bloque para desplegar u ocultar sus controles de enlace ANT+.",
                    quiet = true,
                ),
            )
        }
        root.addCard(topCard)

        val currentSummary = if (prefs.deviceNumber == 0) {
            if (prefs.deviceAutoLearned) "Automático (aprendido)" else "Automático (primer medidor)"
        } else {
            "Fijo · ID ANT+ #${prefs.deviceNumber}"
        }

        addSectionBlock(
            root = root,
            section = PedalSettingsSection.SELECTION_MODE,
            title = "Modo de detección",
            summary = currentSummary,
            accent = cyan,
        ) { box ->
            val isAuto = prefs.deviceNumber == 0
            box.addFull(
                LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, dpi(2), 0, dpi(4))
                    addView(
                        modernButton(
                            text = if (isAuto) "✓ Automático (primer medidor ANT+)" else "Automático (primer medidor ANT+)",
                            selected = isAuto,
                            accent = cyan,
                        ) {
                            prefs.deviceNumber = 0
                            prefs.deviceAutoLearned = false
                            refreshKeepingScroll()
                        }.apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL },
                    )
                },
            )
            box.addFull(
                bodyText(
                    "Con ID en 0 busca automáticamente el primer medidor de potencia / dinámicas ANT+ disponible.",
                    quiet = true,
                ).apply { setPadding(0, dpi(2), 0, dpi(4)) },
            )
        }

        addSectionBlock(
            root = root,
            section = PedalSettingsSection.MANUAL_ID,
            title = "ID manual del medidor ANT+",
            summary = if (prefs.deviceNumber == 0) "No fijado (0)" else "ID #${prefs.deviceNumber}",
            accent = amber,
        ) { box ->
            box.addFull(
                stepperCard(
                    title = if (prefs.deviceNumber == 0) "ID ANT+: Automático (0)" else "ID ANT+: #${prefs.deviceNumber}",
                    subtitle = "Ajusta el número de dispositivo ANT+ (0 = automático)",
                    onMinus = {
                        prefs.deviceNumber = (prefs.deviceNumber - 1).coerceAtLeast(0)
                        prefs.deviceAutoLearned = false
                        refreshKeepingScroll()
                    },
                    onPlus = {
                        prefs.deviceNumber = (prefs.deviceNumber + 1).coerceAtMost(65535)
                        prefs.deviceAutoLearned = false
                        refreshKeepingScroll()
                    },
                ),
            )
            box.addFull(
                LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, dpi(4), 0, dpi(2))
                    addView(
                        modernButton(
                            text = "Restablecer a automático (0)",
                            selected = false,
                            accent = cyan,
                        ) {
                            prefs.deviceNumber = 0
                            prefs.deviceAutoLearned = false
                            refreshKeepingScroll()
                        },
                    )
                },
            )
        }

        addSectionBlock(
            root = root,
            section = PedalSettingsSection.LIVE_SCAN,
            title = "Comprobación de enlace en vivo",
            summary = if (scanActive) "Escuchando ANT+…" else "Pulsar para probar señal",
            accent = green,
        ) { box ->
            val toggleBtn = modernButton(
                text = if (scanActive) "Detener comprobación ANT+" else "Iniciar comprobación ANT+",
                selected = scanActive,
                accent = if (scanActive) amber else green,
            ) {
                if (scanActive) {
                    stopLiveScan(updateUi = true)
                } else {
                    startLiveScan()
                    refreshKeepingScroll()
                }
            }
            box.addFull(toggleBtn)

            val infoTv = bodyText(
                if (scanActive) "Esperando tramas ANT+…" else "Activa la comprobación para ver potencia, cadencia y dinámicas.",
                quiet = true,
            ).apply {
                setPadding(0, dpi(8), 0, dpi(2))
            }
            liveStatusView = infoTv
            box.addFull(infoTv)
        }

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
        buildContent: (LinearLayout) -> Unit,
    ) {
        val isOpen = expandedSection == section
        val secCard = cardContainer(accentBorder = isOpen)

        val headerBtn = modernButton(
            text = "${if (isOpen) "▾ " else "▸ "}$title\n$summary",
            selected = isOpen,
            accent = accent,
        ) {
            val closingThis = expandedSection == section
            if (closingThis && section == PedalSettingsSection.LIVE_SCAN) {
                stopLiveScan(updateUi = false)
            }
            expandedSection = if (closingThis) null else section
            refreshKeepingScroll()
        }.apply {
            textSize = 14f
            maxLines = 3
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            minHeight = dpi(56)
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
            setColor(if (night) Color.rgb(13, 18, 26) else Color.rgb(224, 230, 238))
            setStroke(max(1, dpi(1)), if (night) Color.rgb(38, 52, 74) else Color.rgb(176, 188, 204))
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
                    textSize = 12.5f
                    gravity = Gravity.CENTER
                    setPadding(0, 0, 0, dpi(6))
                },
            )
            val row = LinearLayout(this@SettingsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(
                modernButton("−", selected = false, accent = Color.rgb(0, 229, 255), onClick = onMinus).apply {
                    textSize = 16f
                    minWidth = 0
                    minimumWidth = 0
                },
                LinearLayout.LayoutParams(0, dpi(42), 1f).apply { rightMargin = dpi(6) },
            )
            row.addView(
                modernButton("+", selected = false, accent = Color.rgb(0, 229, 255), onClick = onPlus).apply {
                    textSize = 16f
                    minWidth = 0
                    minimumWidth = 0
                },
                LinearLayout.LayoutParams(0, dpi(42), 1f).apply { leftMargin = dpi(6) },
            )
            addView(row)
        }
    }

    companion object {
        private const val HOLDER = "pedal-settings-scan"
    }
}