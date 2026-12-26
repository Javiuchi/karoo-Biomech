package es.dinamicas.karoo.ui

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import es.dinamicas.karoo.data.LogRow
import es.dinamicas.karoo.data.Prefs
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

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Prefs.wrapContext(newBase))
    }

    private fun isSpanish(): Boolean =
        resources.configuration.locales[0]?.language == "es"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scrollView = ScrollView(this)
        setContentView(scrollView)

        val id = intent.getLongExtra(EXTRA_ID, 0L)
        val store = RideStore(this)
        summary = store.load(id)
        if (summary == null) {
            val root = vertical()
            root.addFull(titleText(if (isSpanish()) "Actividad no encontrada" else "Ride not found"))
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
        val es = isSpanish()
        val locale = if (es) Locale.forLanguageTag("es-ES") else Locale.US
        val pattern = if (es) "EEEE d 'de' MMMM yyyy, HH:mm" else "EEEE, MMMM d yyyy, HH:mm"
        val fmt = SimpleDateFormat(pattern, locale)
        val a = r.activity
        val cyan = Color.rgb(0, 229, 255)
        val amber = Color.rgb(255, 145, 0)
        val green = Color.rgb(0, 230, 118)

        val root = vertical()

        val headerCard = cardContainer(accentBorder = true).apply {
            addFull(titleText(fmt.format(Date(r.startMs)).replaceFirstChar { it.uppercase() }))
            val summaryText = if (es) {
                "Grabado ${DynamicsPainter.duration(a.recordedS)} · pedaleando ${DynamicsPainter.duration(a.pedalingS)}" +
                    " · potencia media ${f0(a.avgPower, " W")}"
            } else {
                "Recorded ${DynamicsPainter.duration(a.recordedS)} · pedaling ${DynamicsPainter.duration(a.pedalingS)}" +
                    " · avg power ${f0(a.avgPower, " W")}"
            }
            addFull(
                bodyText(summaryText, quiet = true).apply { setPadding(0, dpi(1), 0, dpi(1)) },
            )
            if (!a.hasDynamics) {
                addFull(
                    bodyText(
                        if (es) "Sin datos de dinámicas. Revisa la vinculación por Bluetooth y el medidor elegido."
                        else "No dynamics data. Check Bluetooth pairing and selected meter.",
                        quiet = true,
                    ).apply { setPadding(0, dpi(2), 0, 0) },
                )
            }
        }
        root.addCard(headerCard, bottomMarginDp = 6)

        val navCard = cardContainer(accentBorder = false)
        navCard.addFull(sectionText(if (es) "SECCIONES Y EVOLUCIÓN" else "SECTIONS & TRENDS"))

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
            sectionButton(DetailSection.PHASE, if (es) "Fase potencia" else "Power phase", cyan),
            LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap },
        )
        row1.addView(
            sectionButton(DetailSection.PCO, "PCO", cyan),
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap; rightMargin = gap },
        )
        row1.addView(
            sectionButton(DetailSection.POSITION, if (es) "Sentado / pie" else "Seated / stand", green),
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap },
        )
        navCard.addFull(row1)

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        row2.addView(
            sectionButton(DetailSection.EVOL_PP_ARC, if (es) "Evol. FP" else "PP trend", amber),
            LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap },
        )
        row2.addView(
            sectionButton(DetailSection.EVOL_PPP_ARC, if (es) "Evol. Pico" else "Peak trend", amber),
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap; rightMargin = gap },
        )
        row2.addView(
            sectionButton(DetailSection.EVOL_PCO, if (es) "Evol. PCO" else "PCO trend", amber),
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap },
        )
        navCard.addFull(row2)

        root.addCard(navCard, bottomMarginDp = 6)

        val contentCard = cardContainer(accentBorder = true)
        when (selectedSection) {
            DetailSection.PHASE -> renderPhaseSection(contentCard, a, es)
            DetailSection.PCO -> renderPcoSection(contentCard, a, es)
            DetailSection.POSITION -> renderPositionSection(contentCard, a, es)
            DetailSection.EVOL_PP_ARC -> renderEvolutionSection(contentCard, kind = DetailSection.EVOL_PP_ARC, es = es)
            DetailSection.EVOL_PPP_ARC -> renderEvolutionSection(contentCard, kind = DetailSection.EVOL_PPP_ARC, es = es)
            DetailSection.EVOL_PCO -> renderEvolutionSection(contentCard, kind = DetailSection.EVOL_PCO, es = es)
        }
        root.addCard(contentCard, bottomMarginDp = 8)

        if (r.laps.size >= 2) {
            val lapsCard = cardContainer(accentBorder = false)
            lapsCard.addFull(sectionText(if (es) "Vueltas" else "Laps"))
            r.laps.forEachIndexed { i, s ->
                lapsCard.addFull(
                    bodyText(lapLine(i, s, es)).apply { setPadding(0, dpi(1), 0, dpi(1)) },
                )
            }
            root.addCard(lapsCard, bottomMarginDp = 8)
        }

        scrollView.removeAllViews()
        scrollView.setBackgroundColor(uiTheme().background)
        scrollView.addView(root)
    }

    private fun renderPhaseSection(card: LinearLayout, a: SegmentSummary, es: Boolean) {
        card.addFull(
            sectionText(if (es) "Fase de potencia (media)" else "Power phase (avg)").apply {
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
        val lLbl = if (es) "Izquierda" else "Left"
        val rLbl = if (es) "Derecha" else "Right"
        val peakLbl = if (es) "pico" else "peak"
        card.addFull(
            bodyText(
                "$lLbl: ${DynamicsPainter.anglesText(a.ppLeft)} (${DynamicsPainter.deg(a.ppLeft?.arc)}) · " +
                    "$peakLbl ${DynamicsPainter.anglesText(a.pppLeft)} (${DynamicsPainter.deg(a.pppLeft?.arc)})\n" +
                    "$rLbl: ${DynamicsPainter.anglesText(a.ppRight)} (${DynamicsPainter.deg(a.ppRight?.arc)}) · " +
                    "$peakLbl ${DynamicsPainter.anglesText(a.pppRight)} (${DynamicsPainter.deg(a.pppRight?.arc)})",
            ).apply { setPadding(0, dpi(1), 0, 0) },
        )
    }

    private fun renderPcoSection(card: LinearLayout, a: SegmentSummary, es: Boolean) {
        card.addFull(
            sectionText(if (es) "Desplazamiento del centro de la plataforma" else "Platform center offset").apply {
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
        val lLbl = if (es) "Izquierdo" else "Left"
        val rLbl = if (es) "derecho" else "right"
        val sdLbl = if (es) "dispersión" else "spread"
        card.addFull(
            bodyText(
                "$lLbl ${pco(a.pcoLeft)} ($sdLbl ${a.pcoLeftSd?.let { String.format(Locale.US, "%.1f mm", it) } ?: "—"}) · " +
                    "$rLbl ${pco(a.pcoRight)} ($sdLbl ${a.pcoRightSd?.let { String.format(Locale.US, "%.1f mm", it) } ?: "—"})",
            ).apply { setPadding(0, dpi(1), 0, 0) },
        )
    }

    private fun renderPositionSection(card: LinearLayout, a: SegmentSummary, es: Boolean) {
        card.addFull(sectionText(if (es) "Sentado / de pie" else "Seated / standing"))
        card.addFull(SplitBarView(this).apply { seatedS = a.seatedS; standingS = a.standingS }, dpi(16))
        val seatedLbl = if (es) "Sentado" else "Seated"
        val standLbl = if (es) "De pie" else "Standing"
        val avgLbl = if (es) "de media" else "avg"
        val maxLbl = if (es) "máx." else "max"
        val countLbl = if (es) "Veces de pie" else "Stand count"
        val pctSuffix = if (es) "del tiempo" else "of time"
        card.addFull(
            bodyText(
                "$seatedLbl ${DynamicsPainter.duration(a.seatedS)} · ${f0(a.avgPowerSeated, " W")} $avgLbl · " +
                    "$maxLbl ${a.maxPowerSeated?.let { "$it W" } ?: "—"} · ${f0(a.avgCadenceSeated, " rpm")}\n" +
                    "$standLbl ${DynamicsPainter.duration(a.standingS)} · ${f0(a.avgPowerStanding, " W")} $avgLbl · " +
                    "$maxLbl ${a.maxPowerStanding?.let { "$it W" } ?: "—"} · ${f0(a.avgCadenceStanding, " rpm")}\n" +
                    "$countLbl: ${a.standCount}" + (a.standingPct?.let { String.format(Locale.US, " · %.0f %% $pctSuffix", it) } ?: ""),
            ).apply { setPadding(0, dpi(2), 0, 0) },
        )
    }

    private fun renderEvolutionSection(card: LinearLayout, kind: DetailSection, es: Boolean) {
        if (loadingRows) {
            card.addFull(bodyText(if (es) "Cargando el registro…" else "Loading log…", quiet = true))
            return
        }
        if (rows.isEmpty()) {
            card.addFull(bodyText(if (es) "Sin registro segundo a segundo." else "No second-by-second log.", quiet = true))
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

        val lLbl = if (es) "izq." else "left"
        val rLbl = if (es) "der." else "right"

        when (kind) {
            DetailSection.EVOL_PP_ARC -> {
                card.addFull(sectionText(if (es) "Evolución amplitud FP" else "PP arc trend"))
                card.addFull(
                    TimeSeriesView(this).apply {
                        title = if (es) "Amplitud FP" else "PP arc"; unit = "°"
                        series = listOf(
                            TimeSeriesView.Series(lLbl, seriesOf { it.ppLeft?.arc?.toFloat() }, t.phase),
                            TimeSeriesView.Series(rLbl, seriesOf { it.ppRight?.arc?.toFloat() }, t.peak),
                        )
                        durationS = duration
                    },
                    dpi(165),
                )
            }

            DetailSection.EVOL_PPP_ARC -> {
                card.addFull(sectionText(if (es) "Evolución amplitud pico" else "Peak arc trend"))
                card.addFull(
                    TimeSeriesView(this).apply {
                        title = if (es) "Amplitud FP pico" else "Peak PP arc"; unit = "°"
                        series = listOf(
                            TimeSeriesView.Series(lLbl, seriesOf { it.pppLeft?.arc?.toFloat() }, t.phase),
                            TimeSeriesView.Series(rLbl, seriesOf { it.pppRight?.arc?.toFloat() }, t.peak),
                        )
                        durationS = duration
                    },
                    dpi(165),
                )
            }

            DetailSection.EVOL_PCO -> {
                card.addFull(sectionText(if (es) "Evolución PCO" else "PCO trend"))
                card.addFull(
                    TimeSeriesView(this).apply {
                        title = "PCO"; unit = ""
                        series = listOf(
                            TimeSeriesView.Series("$lLbl mm", seriesOf { it.pcoLeftMm?.toFloat() }, t.phase),
                            TimeSeriesView.Series("$rLbl mm", seriesOf { it.pcoRightMm?.toFloat() }, t.peak),
                        )
                        durationS = duration
                    },
                    dpi(165),
                )
            }

            else -> Unit
        }
    }

    private fun lapLine(i: Int, s: SegmentSummary, es: Boolean): String {
        val ppLbl = if (es) "FP" else "PP"
        val standLbl = if (es) "de pie" else "standing"
        val lapLbl = if (es) "Vuelta" else "Lap"
        val pp = "$ppLbl ${DynamicsPainter.deg(s.ppLeft?.arc)}/${DynamicsPainter.deg(s.ppRight?.arc)}"
        val pco = "PCO ${s.pcoLeft?.let { String.format(Locale.US, "%+.0f", it) } ?: "—"}/${s.pcoRight?.let { String.format(Locale.US, "%+.0f", it) } ?: "—"}"
        val stand = s.standingPct?.let { String.format(Locale.US, "$standLbl %.0f %%", it) } ?: "$standLbl —"
        return "$lapLbl ${i + 1} · ${DynamicsPainter.duration(s.recordedS)} · ${f0(s.avgPower, " W")} · $pp · $pco · $stand"
    }

    companion object {
        const val EXTRA_ID = "ride_id"
    }
}