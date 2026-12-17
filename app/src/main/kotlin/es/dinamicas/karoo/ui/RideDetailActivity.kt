package es.dinamicas.karoo.ui

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import es.dinamicas.karoo.data.LogRow
import es.dinamicas.karoo.data.RideStore
import es.dinamicas.karoo.data.RideSummary
import es.dinamicas.karoo.data.SegmentSummary
import es.dinamicas.karoo.data.Snapshot
import es.dinamicas.karoo.render.DynamicsPainter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DetailSection {
    PHASE,
    PCO,
    POSITION,
    EVOL_PP_ARC,
    EVOL_PPP_ARC,
    EVOL_PCO,
}

/** Análisis de una actividad: navegación por botones entre apartados y evoluciones. */
class RideDetailActivity : Activity() {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private lateinit var scrollView: ScrollView
    private var summary: RideSummary? = null
    private var rows: List<LogRow> = emptyList()
    private var loadingRows: Boolean = true
    private var selectedSection: DetailSection = DetailSection.PHASE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scrollView = ScrollView(this)
        setContentView(scrollView)

        val id = intent.getLongExtra(EXTRA_ID, 0L)
        val store = RideStore(this)
        summary = store.load(id)
        if (summary == null) {
            val root = vertical()
            root.addFull(titleText("Actividad no encontrada"))
            scrollView.removeAllViews()
            scrollView.addView(root)
            return
        }

        rebuildUi()
        scope.launch {
            val loadedRows = withContext(Dispatchers.IO) { store.readRows(id) }
            rows = loadedRows
            loadingRows = false
            rebuildUi()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun f0(v: Double?, unit: String = ""): String = v?.let { String.format(Locale.US, "%.0f%s", it, unit) } ?: "—"
    private fun pco(v: Double?): String = v?.let { String.format(Locale.US, "%+.1f mm", it) } ?: "—"

    private fun rebuildUi() {
        val r = summary ?: return
        val fmt = SimpleDateFormat("EEEE d 'de' MMMM yyyy, HH:mm", Locale.forLanguageTag("es-ES"))
        val a = r.activity
        val cyan = Color.rgb(0, 229, 255)
        val amber = Color.rgb(255, 145, 0)
        val green = Color.rgb(0, 230, 118)

        val root = vertical()

        val headerCard = cardContainer(accentBorder = true).apply {
            addFull(titleText(fmt.format(Date(r.startMs)).replaceFirstChar { it.uppercase() }))
            addFull(
                bodyText(
                    "Grabado ${DynamicsPainter.duration(a.recordedS)} · pedaleando ${DynamicsPainter.duration(a.pedalingS)}" +
                        " · potencia media ${f0(a.avgPower, " W")}",
                    quiet = true,
                ).apply { setPadding(0, dpi(1), 0, dpi(1)) },
            )
            if (!a.hasDynamics) {
                addFull(
                    bodyText(
                        "Sin datos de dinámicas. Revisa la vinculación por Bluetooth y el medidor elegido.",
                        quiet = true,
                    ).apply { setPadding(0, dpi(2), 0, 0) },
                )
            }
        }
        root.addCard(headerCard, bottomMarginDp = 6)

        val navCard = cardContainer(accentBorder = false)
        navCard.addFull(sectionText("SECCIONES Y EVOLUCIÓN"))

        val btnH = dpi(44)
        val gap = dpi(4)

        fun sectionButton(section: DetailSection, label: String, accent: Int) =
            modernButton(
                text = label,
                selected = selectedSection == section,
                accent = accent,
                onClick = {
                    selectedSection = section
                    rebuildUi()
                },
            ).apply {
                minWidth = 0
                minimumWidth = 0
                minHeight = btnH
                minimumHeight = btnH
                maxLines = 2
                ellipsize = null
                textSize = 12.5f
                gravity = Gravity.CENTER
                setPadding(dpi(4), dpi(3), dpi(4), dpi(3))
            }

        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, gap)
        }
        row1.addView(
            sectionButton(DetailSection.PHASE, "Fase potencia", cyan),
            LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap },
        )
        row1.addView(
            sectionButton(DetailSection.PCO, "PCO", cyan),
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap; rightMargin = gap },
        )
        row1.addView(
            sectionButton(DetailSection.POSITION, "Sentado / pie", green),
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap },
        )
        navCard.addFull(row1)

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        row2.addView(
            sectionButton(DetailSection.EVOL_PP_ARC, "Evol. FP", amber),
            LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap },
        )
        row2.addView(
            sectionButton(DetailSection.EVOL_PPP_ARC, "Evol. Pico", amber),
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap; rightMargin = gap },
        )
        row2.addView(
            sectionButton(DetailSection.EVOL_PCO, "Evol. PCO", amber),
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap },
        )
        navCard.addFull(row2)

        root.addCard(navCard, bottomMarginDp = 6)

        val contentCard = cardContainer(accentBorder = true)
        when (selectedSection) {
            DetailSection.PHASE -> renderPhaseSection(contentCard, a)
            DetailSection.PCO -> renderPcoSection(contentCard, a)
            DetailSection.POSITION -> renderPositionSection(contentCard, a)
            DetailSection.EVOL_PP_ARC -> renderEvolutionSection(contentCard, kind = DetailSection.EVOL_PP_ARC)
            DetailSection.EVOL_PPP_ARC -> renderEvolutionSection(contentCard, kind = DetailSection.EVOL_PPP_ARC)
            DetailSection.EVOL_PCO -> renderEvolutionSection(contentCard, kind = DetailSection.EVOL_PCO)
        }
        root.addCard(contentCard, bottomMarginDp = 8)

        if (r.laps.size >= 2) {
            val lapsCard = cardContainer(accentBorder = false)
            lapsCard.addFull(sectionText("Vueltas"))
            r.laps.forEachIndexed { i, s ->
                lapsCard.addFull(
                    bodyText(lapLine(i, s)).apply { setPadding(0, dpi(1), 0, dpi(1)) },
                )
            }
            root.addCard(lapsCard, bottomMarginDp = 8)
        }

        scrollView.removeAllViews()
        scrollView.setBackgroundColor(uiTheme().background)
        scrollView.addView(root)
    }

    private fun renderPhaseSection(card: LinearLayout, a: SegmentSummary) {
        card.addFull(
            sectionText("Fase de potencia (media)").apply {
                setPadding(0, 0, 0, 0)
            },
        )
        val cranks = CranksView(this).apply {
            data = Snapshot(0L, ppLeft = a.ppLeft, pppLeft = a.pppLeft, ppRight = a.ppRight, pppRight = a.pppRight)
            setPadding(0, 0, 0, 0)
        }
        card.addView(
            cranks,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpi(182)).apply {
                topMargin = 0
                bottomMargin = 0
            },
        )
        card.addFull(
            bodyText(
                "Izquierda: ${DynamicsPainter.anglesText(a.ppLeft)} (${DynamicsPainter.deg(a.ppLeft?.arc)}) · " +
                    "pico ${DynamicsPainter.anglesText(a.pppLeft)} (${DynamicsPainter.deg(a.pppLeft?.arc)})\n" +
                    "Derecha: ${DynamicsPainter.anglesText(a.ppRight)} (${DynamicsPainter.deg(a.ppRight?.arc)}) · " +
                    "pico ${DynamicsPainter.anglesText(a.pppRight)} (${DynamicsPainter.deg(a.pppRight?.arc)})",
            ).apply { setPadding(0, dpi(1), 0, 0) },
        )
    }

    private fun renderPcoSection(card: LinearLayout, a: SegmentSummary) {
        card.addFull(
            sectionText("Desplazamiento del centro de la plataforma").apply {
                setPadding(0, 0, 0, 0)
            },
        )
        val pedals = PedalsView(this).apply {
            left = a.pcoLeft
            right = a.pcoRight
            setPadding(0, 0, 0, 0)
        }
        card.addView(
            pedals,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpi(96)).apply {
                topMargin = 0
                bottomMargin = dpi(2)
            },
        )
        card.addFull(
            bodyText(
                "Izquierdo ${pco(a.pcoLeft)} (dispersión ${a.pcoLeftSd?.let { String.format(Locale.US, "%.1f mm", it) } ?: "—"}) · " +
                    "derecho ${pco(a.pcoRight)} (dispersión ${a.pcoRightSd?.let { String.format(Locale.US, "%.1f mm", it) } ?: "—"})",
            ).apply { setPadding(0, dpi(1), 0, 0) },
        )
    }

    private fun renderPositionSection(card: LinearLayout, a: SegmentSummary) {
        card.addFull(sectionText("Sentado / de pie"))
        card.addFull(SplitBarView(this).apply { seatedS = a.seatedS; standingS = a.standingS }, dpi(16))
        card.addFull(
            bodyText(
                "Sentado ${DynamicsPainter.duration(a.seatedS)} · ${f0(a.avgPowerSeated, " W")} de media · " +
                    "máx. ${a.maxPowerSeated?.let { "$it W" } ?: "—"} · ${f0(a.avgCadenceSeated, " rpm")}\n" +
                    "De pie ${DynamicsPainter.duration(a.standingS)} · ${f0(a.avgPowerStanding, " W")} de media · " +
                    "máx. ${a.maxPowerStanding?.let { "$it W" } ?: "—"} · ${f0(a.avgCadenceStanding, " rpm")}\n" +
                    "Veces de pie: ${a.standCount}" + (a.standingPct?.let { String.format(Locale.US, " · %.0f %% del tiempo", it) } ?: ""),
            ).apply { setPadding(0, dpi(2), 0, 0) },
        )
    }

    private fun renderEvolutionSection(card: LinearLayout, kind: DetailSection) {
        if (loadingRows) {
            card.addFull(bodyText("Cargando el registro…", quiet = true))
            return
        }
        if (rows.isEmpty()) {
            card.addFull(bodyText("Sin registro segundo a segundo.", quiet = true))
            return
        }

        val t = uiTheme()
        val buckets = 300
        val duration = rows.last().elapsedS
        fun seriesOf(sel: (Snapshot) -> Float?): FloatArray =
            TimeSeriesView.downsample(
                rows.map { r -> if (r.snap.pedaling) sel(r.snap) ?: Float.NaN else Float.NaN },
                buckets,
            )

        when (kind) {
            DetailSection.EVOL_PP_ARC -> {
                card.addFull(sectionText("Evolución amplitud FP"))
                card.addFull(
                    TimeSeriesView(this).apply {
                        title = "Amplitud FP"; unit = "°"
                        series = listOf(
                            TimeSeriesView.Series("izq.", seriesOf { it.ppLeft?.arc?.toFloat() }, t.phase),
                            TimeSeriesView.Series("der.", seriesOf { it.ppRight?.arc?.toFloat() }, t.peak),
                        )
                        durationS = duration
                    },
                    dpi(165),
                )
            }

            DetailSection.EVOL_PPP_ARC -> {
                card.addFull(sectionText("Evolución amplitud pico"))
                card.addFull(
                    TimeSeriesView(this).apply {
                        title = "Amplitud FP pico"; unit = "°"
                        series = listOf(
                            TimeSeriesView.Series("izq.", seriesOf { it.pppLeft?.arc?.toFloat() }, t.phase),
                            TimeSeriesView.Series("der.", seriesOf { it.pppRight?.arc?.toFloat() }, t.peak),
                        )
                        durationS = duration
                    },
                    dpi(165),
                )
            }

            DetailSection.EVOL_PCO -> {
                card.addFull(sectionText("Evolución PCO"))
                card.addFull(
                    TimeSeriesView(this).apply {
                        title = "PCO"; unit = ""
                        series = listOf(
                            TimeSeriesView.Series("izq. mm", seriesOf { it.pcoLeftMm?.toFloat() }, t.phase),
                            TimeSeriesView.Series("der. mm", seriesOf { it.pcoRightMm?.toFloat() }, t.peak),
                        )
                        durationS = duration
                    },
                    dpi(165),
                )
            }

            else -> Unit
        }
    }

    private fun lapLine(i: Int, s: SegmentSummary): String {
        val pp = "FP ${DynamicsPainter.deg(s.ppLeft?.arc)}/${DynamicsPainter.deg(s.ppRight?.arc)}"
        val pco = "PCO ${s.pcoLeft?.let { String.format(Locale.US, "%+.0f", it) } ?: "—"}/${s.pcoRight?.let { String.format(Locale.US, "%+.0f", it) } ?: "—"}"
        val stand = s.standingPct?.let { String.format(Locale.US, "de pie %.0f %%", it) } ?: "de pie —"
        return "Vuelta ${i + 1} · ${DynamicsPainter.duration(s.recordedS)} · ${f0(s.avgPower, " W")} · $pp · $pco · $stand"
    }

    companion object {
        const val EXTRA_ID = "ride_id"
    }
}