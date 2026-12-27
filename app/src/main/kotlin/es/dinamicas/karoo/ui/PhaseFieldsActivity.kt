package es.dinamicas.karoo.ui

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import es.dinamicas.karoo.data.AngleDisplayMode
import es.dinamicas.karoo.data.Angles
import es.dinamicas.karoo.data.ArcSecondaryMode
import es.dinamicas.karoo.data.BottomStripMetric
import es.dinamicas.karoo.data.BottomStripMetricGroup
import es.dinamicas.karoo.data.DynamicCycleStyle
import es.dinamicas.karoo.data.DynamicFieldId
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.data.RideProfile
import es.dinamicas.karoo.render.DynamicsPainter
import es.dinamicas.karoo.render.Theme
import kotlin.math.max
import kotlin.math.min

private enum class PhaseScreen {
    ROOT,
    FIELD_SELECTION,
    FIELD_CONFIGS_HUB,
    FIELD_ROTATION,
    CYCLE_STYLE,
    CYCLE_ANGLES,
    CYCLE_STRIPS,
}

private data class ProfileCycleConfig(
    val style: DynamicCycleStyle,
    val angleMode: AngleDisplayMode,
    val topMetrics: List<BottomStripMetric?>,
    val bottomMetrics: List<BottomStripMetric?>,
)

class PhaseFieldsActivity : Activity() {
    private lateinit var prefs: Prefs
    private var currentScreen: PhaseScreen = PhaseScreen.ROOT
    private var focusMode: String? = null
    private var editingTopStrip: Boolean = true
    private var activeTopSlot: Int = 0
    private var activeBottomSlot: Int = 0
    private var activeProfile: RideProfile = RideProfile.ROAD
    private var scrollView: ScrollView? = null
    private var pendingScrollY: Int = 0

    private val debounceHandler = Handler(Looper.getMainLooper())
    private var pendingProfileApply: Runnable? = null

    private val profilePrefs by lazy {
        getSharedPreferences("karoo_biomech_cycle_profiles", Context.MODE_PRIVATE)
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Prefs.wrapContext(newBase))
    }

    private fun isSpanish(): Boolean =
        resources.configuration.locales[0]?.language == "es"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        activeProfile = prefs.activeRideProfile
        profilePrefs.edit().putString("active_profile", activeProfile.key).apply()
        focusMode = intent?.getStringExtra(EXTRA_FOCUS_SECTION)
        currentScreen = when (focusMode) {
            SECTION_DYNAMIC_FIELD -> PhaseScreen.FIELD_CONFIGS_HUB
            SECTION_DYNAMIC_CYCLE -> PhaseScreen.CYCLE_STYLE
            else -> PhaseScreen.ROOT
        }
        renderScreen(resetScroll = true)
    }

    override fun onResume() {
        super.onResume()
        val current = prefs.activeRideProfile
        if (current != activeProfile) {
            activeProfile = current
            profilePrefs.edit().putString("active_profile", current.key).apply()
            renderScreen(resetScroll = false)
        }
    }

    override fun onDestroy() {
        pendingProfileApply?.let { debounceHandler.removeCallbacks(it) }
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (focusMode != null) {
            setResult(RESULT_OK)
            finish()
            return
        }
        val parent = when (currentScreen) {
            PhaseScreen.ROOT -> null
            PhaseScreen.FIELD_CONFIGS_HUB -> PhaseScreen.ROOT
            PhaseScreen.FIELD_SELECTION, PhaseScreen.FIELD_ROTATION -> PhaseScreen.FIELD_CONFIGS_HUB
            PhaseScreen.CYCLE_STYLE -> PhaseScreen.ROOT
            PhaseScreen.CYCLE_ANGLES, PhaseScreen.CYCLE_STRIPS -> PhaseScreen.CYCLE_STYLE
        }
        if (parent != null) {
            currentScreen = parent
            renderScreen(resetScroll = true)
        } else {
            setResult(RESULT_OK)
            finish()
        }
    }

    private fun navigate(to: PhaseScreen) {
        currentScreen = to
        renderScreen(resetScroll = true)
    }

    private fun renderScreen(resetScroll: Boolean = false) {
        val prevY = if (resetScroll) 0 else (scrollView?.scrollY ?: pendingScrollY)
        pendingScrollY = prevY
        val theme = uiTheme()
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setBackgroundColor(theme.background)
            addView(buildScreenContent())
        }
        scrollView = scroll
        setContentView(scroll)
        scroll.post {
            if (resetScroll || prevY <= 0) {
                scroll.scrollTo(0, 0)
            } else {
                val maxY = max(0, scroll.getChildAt(0).height - scroll.height)
                scroll.scrollTo(0, min(prevY, maxY))
            }
        }
    }

    private fun emptySlotRow(): List<BottomStripMetric?> =
        List(BottomStripMetric.MAX_STRIP_METRICS) { null }

    private fun loadProfileCycleConfig(profile: RideProfile): ProfileCycleConfig {
        val cfg = prefs.phaseDisplayConfig()
        val style = runCatching {
            DynamicCycleStyle.valueOf(profilePrefs.getString("style_${profile.key}", "") ?: "")
        }.getOrDefault(cfg.dynamicCycleStyle)

        val angleMode = runCatching {
            AngleDisplayMode.valueOf(profilePrefs.getString("angles_${profile.key}", "") ?: "")
        }.getOrDefault(cfg.angleDisplayMode)

        val topKey = "top_${profile.key}"
        val bottomKey = "bottom_${profile.key}"
        val top = if (profilePrefs.contains(topKey)) {
            decodeMetricsNullable(profilePrefs.getString(topKey, null))
        } else {
            emptySlotRow()
        }
        val bottom = if (profilePrefs.contains(bottomKey)) {
            decodeMetricsNullable(profilePrefs.getString(bottomKey, null))
        } else {
            emptySlotRow()
        }

        return ProfileCycleConfig(
            style = style,
            angleMode = angleMode,
            topMetrics = top,
            bottomMetrics = bottom,
        )
    }

    private fun profileHasAssignedFields(profile: RideProfile): Boolean {
        val cfg = loadProfileCycleConfig(profile)
        return cfg.topMetrics.any { it != null } || cfg.bottomMetrics.any { it != null }
    }

    private fun saveProfileCycleConfig(profile: RideProfile, config: ProfileCycleConfig) {
        val hasTop = config.topMetrics.any { it != null }
        val hasBottom = config.bottomMetrics.any { it != null }
        val editor = profilePrefs.edit()
            .putString("style_${profile.key}", config.style.name)
            .putString("angles_${profile.key}", config.angleMode.name)
        if (hasTop) {
            editor.putString("top_${profile.key}", config.topMetrics.joinToString(",") { it?.name ?: EMPTY_TOKEN })
        } else {
            editor.remove("top_${profile.key}")
        }
        if (hasBottom) {
            editor.putString("bottom_${profile.key}", config.bottomMetrics.joinToString(",") { it?.name ?: EMPTY_TOKEN })
        } else {
            editor.remove("bottom_${profile.key}")
        }
        editor.apply()
    }

    private fun syncProfileToPrefs(profile: RideProfile, config: ProfileCycleConfig) {
        prefs.dynamicCycleStyle = config.style
        prefs.angleDisplayMode = config.angleMode
        val topClean = config.topMetrics.filterNotNull().distinct().take(BottomStripMetric.MAX_STRIP_METRICS)
        val bottomClean = config.bottomMetrics.filterNotNull().distinct().take(BottomStripMetric.MAX_STRIP_METRICS)
        prefs.saveProfileStripMetrics(profile, isTopRow = true, list = topClean)
        prefs.saveProfileStripMetrics(profile, isTopRow = false, list = bottomClean)
        if (prefs.activeRideProfile == profile) {
            val sp = getSharedPreferences("karoo_biomech_prefs", Context.MODE_PRIVATE)
            sp.edit()
                .putString("top_strip_metrics", topClean.joinToString(",") { it.name })
                .putString("bottom_strip_metrics", bottomClean.joinToString(",") { it.name })
                .apply()
        }
    }

    private fun decodeMetricsNullable(raw: String?): List<BottomStripMetric?> {
        if (raw.isNullOrBlank()) return emptySlotRow()
        val tokens = raw.split(",").map { it.trim() }
        val result = MutableList<BottomStripMetric?>(BottomStripMetric.MAX_STRIP_METRICS) { null }
        for (i in 0 until BottomStripMetric.MAX_STRIP_METRICS) {
            val token = tokens.getOrNull(i) ?: EMPTY_TOKEN
            result[i] = if (token.isEmpty() || token == EMPTY_TOKEN) {
                null
            } else {
                runCatching { BottomStripMetric.valueOf(token) }.getOrNull()
            }
        }
        return result
    }

    private fun selectProfileDebounced(profile: RideProfile) {
        activeProfile = profile
        pendingProfileApply?.let { debounceHandler.removeCallbacks(it) }
        val action = Runnable {
            profilePrefs.edit().putString("active_profile", profile.key).apply()
            prefs.applyRideProfile(profile)
            val config = loadProfileCycleConfig(profile)
            syncProfileToPrefs(profile, config)
        }
        pendingProfileApply = action
        debounceHandler.postDelayed(action, 500L)
        renderScreen()
    }

    private fun accentNeutral(night: Boolean): Int =
        if (night) Color.rgb(138, 186, 232) else Color.rgb(48, 92, 146)

    private fun accentActive(night: Boolean): Int =
        if (night) Color.rgb(74, 188, 245) else Color.rgb(24, 96, 168)

    private fun skyBlueLabel(night: Boolean): Int =
        if (night) Color.rgb(132, 210, 255) else Color.rgb(28, 118, 184)

    private fun mutedCardBorder(night: Boolean): Int =
        if (night) Color.rgb(108, 136, 172) else Color.rgb(142, 158, 180)

    private fun mutedHighlightBorder(night: Boolean): Int =
        if (night) Color.rgb(104, 152, 204) else Color.rgb(66, 114, 166)

    private fun cycleStyleLabel(style: DynamicCycleStyle, es: Boolean): String = when (style) {
        DynamicCycleStyle.MINIMAL_ARC -> if (es) "Arco minimal" else "Minimal arc"
        DynamicCycleStyle.FILLED_SECTOR -> if (es) "Sector relleno" else "Filled sector"
        DynamicCycleStyle.CONCENTRIC_HALO -> if (es) "Halo concéntrico" else "Concentric halo"
    }

    private fun angleModeLabel(mode: AngleDisplayMode, es: Boolean): String = when (mode) {
        AngleDisplayMode.BOTH -> if (es) "Ambos (FP y PPP)" else "Both (PP & PPP)"
        AngleDisplayMode.PP_ONLY -> if (es) "Solo FP" else "PP only"
        AngleDisplayMode.PPP_ONLY -> if (es) "Solo PPP" else "PPP only"
        AngleDisplayMode.NONE -> if (es) "Sin grados" else "No degrees"
    }

    private fun slotShortLabel(index: Int, es: Boolean): String = when (index) {
        0 -> if (es) "Izquierda" else "Left"
        1 -> if (es) "Centro izquierda" else "Center left"
        2 -> if (es) "Centro derecha" else "Center right"
        else -> if (es) "Derecha" else "Right"
    }

    private fun shortFieldTitle(id: DynamicFieldId, es: Boolean): String = when (id) {
        DynamicFieldId.BALANCE -> if (es) "Balance I/D" else "Balance L/R"
        DynamicFieldId.PCO -> "PCO"
        DynamicFieldId.SMOOTHNESS -> if (es) "Suavidad" else "Smoothness"
        DynamicFieldId.TORQUE_EFFICIENCY -> if (es) "Eficiencia par" else "Torque eff."
        DynamicFieldId.POWER_PHASE -> if (es) "Fase (FP)" else "Phase (PP)"
        DynamicFieldId.PEAK_POWER_PHASE -> if (es) "Pico (PPP)" else "Peak (PPP)"
    }

    private fun groupLabel(group: BottomStripMetricGroup, es: Boolean): String = when (group) {
        BottomStripMetricGroup.POWER -> if (es) "Potencia" else "Power"
        BottomStripMetricGroup.CADENCE -> if (es) "Cadencia" else "Cadence"
        BottomStripMetricGroup.POSITION -> if (es) "Posición y cinemática" else "Position & kinematics"
        BottomStripMetricGroup.HEART_RATE -> if (es) "Frecuencia cardíaca" else "Heart rate"
        BottomStripMetricGroup.SPEED -> if (es) "Velocidad" else "Speed"
        BottomStripMetricGroup.DISTANCE -> if (es) "Distancia" else "Distance"
        BottomStripMetricGroup.ELEVATION -> if (es) "Pendiente y altitud" else "Grade & elevation"
        BottomStripMetricGroup.OTHER -> if (es) "Otros" else "Other"
    }

    private fun metricLabel(metric: BottomStripMetric, es: Boolean): String = when (metric) {
        BottomStripMetric.POWER -> if (es) "Potencia instantánea" else "Instant power"
        BottomStripMetric.POWER_3S -> if (es) "Potencia 3 s" else "3 s power"
        BottomStripMetric.AVG_POWER -> if (es) "Potencia media" else "Average power"
        BottomStripMetric.MAX_POWER -> if (es) "Potencia máxima" else "Max power"
        BottomStripMetric.NORM_POWER -> if (es) "Potencia normalizada" else "Normalized power"
        BottomStripMetric.FTP_PCT -> "% FTP"
        BottomStripMetric.CADENCE -> if (es) "Cadencia instantánea" else "Instant cadence"
        BottomStripMetric.AVG_CADENCE -> if (es) "Cadencia media" else "Average cadence"
        BottomStripMetric.MAX_CADENCE -> if (es) "Cadencia máxima" else "Max cadence"
        BottomStripMetric.MIN_CADENCE -> if (es) "Cadencia mínima" else "Min cadence"
        BottomStripMetric.POSITION_PCT -> if (es) "% de pie/sentado" else "% standing/seated"
        BottomStripMetric.STAND_COUNT -> if (es) "Veces de pie" else "Stand count"
        BottomStripMetric.HEART_RATE -> if (es) "Frecuencia cardíaca" else "Heart rate"
        BottomStripMetric.AVG_HR -> if (es) "FC media" else "Average HR"
        BottomStripMetric.MAX_HR -> if (es) "FC máxima" else "Max HR"
        BottomStripMetric.SPEED -> if (es) "Velocidad" else "Speed"
        BottomStripMetric.AVG_SPEED -> if (es) "Velocidad media" else "Average speed"
        BottomStripMetric.DISTANCE -> if (es) "Distancia" else "Distance"
        BottomStripMetric.GRADE -> if (es) "Pendiente" else "Grade"
        BottomStripMetric.ELEVATION -> if (es) "Desnivel" else "Elevation gain"
        BottomStripMetric.TEMPERATURE -> if (es) "Temperatura" else "Temperature"
        BottomStripMetric.TIME -> if (es) "Tiempo de actividad" else "Ride time"
    }

    private fun groupAccent(group: BottomStripMetricGroup, fallback: Int, night: Boolean): Int =
        if (night) {
            when (group) {
                BottomStripMetricGroup.POWER -> Color.rgb(138, 202, 245)
                BottomStripMetricGroup.POSITION -> Color.rgb(148, 224, 198)
                BottomStripMetricGroup.HEART_RATE -> Color.rgb(238, 148, 164)
                else -> fallback
            }
        } else {
            when (group) {
                BottomStripMetricGroup.POWER -> Color.rgb(34, 92, 148)
                BottomStripMetricGroup.POSITION -> Color.rgb(32, 104, 94)
                BottomStripMetricGroup.HEART_RATE -> Color.rgb(156, 48, 66)
                else -> fallback
            }
        }

    private fun buildScreenContent(): LinearLayout {
        val night = isNight()
        val es = isSpanish()
        val theme = uiTheme()
        val root = vertical().apply {
            clipToPadding = false
            clipChildren = false
            setPadding(dpi(10), dpi(10), dpi(10), dpi(10))
        }
        val labelColor = theme.text
        val active = accentActive(night)
        val neutral = accentNeutral(night)
        val cfg = prefs.phaseDisplayConfig()

        when (currentScreen) {
            PhaseScreen.ROOT -> {
                addHeader(root, if (es) "DINÁMICAS" else "DYNAMICS", if (es) "Definición y vista en ruta" else "Setup and ride view")
                addNavCard(
                    root = root,
                    title = if (es) "Dinámica bilateral" else "Bilateral dynamics",
                    subtitle = if (es) "Selección · Campos · Avance (${cfg.enabledDynamicFields.size}/6)" else "Selection · Fields · Advance (${cfg.enabledDynamicFields.size}/6)",
                    accent = active,
                    es = es,
                ) { navigate(PhaseScreen.FIELD_CONFIGS_HUB) }
                addNavCard(
                    root = root,
                    title = if (es) "Ciclo dinámico" else "Dynamic cycle",
                    subtitle = if (es) "Perfil (${activeProfile.badge(es)}) · Gráfico · Grados · Filas" else "Profile (${activeProfile.badge(es)}) · Chart · Degrees · Rows",
                    accent = neutral,
                    es = es,
                ) { navigate(PhaseScreen.CYCLE_STYLE) }
            }

            PhaseScreen.FIELD_SELECTION -> {
                addHeaderWithTabs(
                    root = root,
                    title = if (es) "Selección" else "Selection",
                    subtitle = if (es) "Activa y ordena páginas" else "Enable and order pages",
                    tabs = listOf(
                        Triple(if (es) "Selección" else "Selection", PhaseScreen.FIELD_SELECTION, active),
                        Triple(if (es) "Campos" else "Fields", PhaseScreen.FIELD_CONFIGS_HUB, neutral),
                        Triple(if (es) "Avance" else "Advance", PhaseScreen.FIELD_ROTATION, neutral),
                    ),
                    active = PhaseScreen.FIELD_SELECTION,
                    night = night,
                )
                val order = cfg.dynamicFieldOrder
                order.forEachIndexed { index, fieldId ->
                    val enabled = cfg.enabledDynamicFields.contains(fieldId)
                    root.addCard(
                        flatCard(highlight = false, night = night).apply {
                            setPadding(dpi(8), dpi(5), dpi(8), dpi(5))
                            addFull(
                                compactOrderRow(
                                    index = index,
                                    lastIndex = order.lastIndex,
                                    label = "${index + 1}. ${shortFieldTitle(fieldId, es)}",
                                    enabled = enabled,
                                    accent = active,
                                    labelColor = labelColor,
                                    onToggle = {
                                        prefs.setFieldEnabled(fieldId, !enabled)
                                        renderScreen()
                                    },
                                    onUp = {
                                        prefs.moveField(fieldId, -1)
                                        renderScreen()
                                    },
                                    onDown = {
                                        prefs.moveField(fieldId, 1)
                                        renderScreen()
                                    },
                                ),
                            )
                        },
                        bottomMarginDp = 4,
                    )
                }
            }

            PhaseScreen.FIELD_CONFIGS_HUB -> {
                addHeaderWithTabs(
                    root = root,
                    title = if (es) "Campos" else "Fields",
                    subtitle = if (es) "Qué mide cada página" else "What each page shows",
                    tabs = listOf(
                        Triple(if (es) "Selección" else "Selection", PhaseScreen.FIELD_SELECTION, neutral),
                        Triple(if (es) "Campos" else "Fields", PhaseScreen.FIELD_CONFIGS_HUB, active),
                        Triple(if (es) "Avance" else "Advance", PhaseScreen.FIELD_ROTATION, neutral),
                    ),
                    active = PhaseScreen.FIELD_CONFIGS_HUB,
                    night = night,
                )

                addInlineMetricCard(
                    root,
                    if (es) "Balance" else "Balance",
                    if (es) "Reparto I/D (50/50 = simétrico)" else "L/R split (50/50 = balanced)",
                    labelColor,
                    night,
                ) {
                    addFull(compactOptionRow(if (es) "Mostrar % medio debajo" else "Show average % below", prefs.showSecBalance, active, labelColor) {
                        prefs.showSecBalance = !prefs.showSecBalance
                        renderScreen()
                    })
                }
                addInlineMetricCard(
                    root,
                    "PCO",
                    if (es) "Apoyo lateral en el pedal (mm)" else "Lateral pedal offset (mm)",
                    labelColor,
                    night,
                ) {
                    addFull(bodyText(if (es) "Sin dato secundario." else "No secondary metric.", quiet = true).apply {
                        textSize = 11.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    })
                }
                addInlineMetricCard(
                    root,
                    if (es) "Suavidad de pedaleo" else "Pedaling smoothness",
                    if (es) "Uniformidad 360°" else "360° uniformity",
                    labelColor,
                    night,
                ) {
                    addFull(compactOptionRow(if (es) "Mostrar media debajo" else "Show average below", prefs.showSecSmoothness, active, labelColor) {
                        prefs.showSecSmoothness = !prefs.showSecSmoothness
                        renderScreen()
                    })
                }
                addInlineMetricCard(
                    root,
                    if (es) "Eficiencia del par" else "Torque effectiveness",
                    if (es) "Fuerza útil en biela" else "Useful crank force",
                    labelColor,
                    night,
                ) {
                    addFull(compactOptionRow(if (es) "Mostrar media debajo" else "Show average below", prefs.showSecTorqueEfficiency, active, labelColor) {
                        prefs.showSecTorqueEfficiency = !prefs.showSecTorqueEfficiency
                        renderScreen()
                    })
                }
                addInlineMetricCard(
                    root,
                    if (es) "Fase de potencia (FP)" else "Power phase (PP)",
                    if (es) "Tramo de empuje en el giro" else "Push arc in revolution",
                    labelColor,
                    night,
                ) {
                    addArcModeChips(if (es) "Longitud" else "Length", prefs.fpSecondaryMode, active, es) {
                        prefs.fpSecondaryMode = it
                        prefs.showSecFp = it != ArcSecondaryMode.NONE
                        renderScreen()
                    }
                }
                addInlineMetricCard(
                    root,
                    if (es) "Pico de potencia (PPP)" else "Peak power phase (PPP)",
                    if (es) "Núcleo de fuerza de la fase" else "Core force arc of phase",
                    labelColor,
                    night,
                ) {
                    addArcModeChips(if (es) "Longitud" else "Length", prefs.pppSecondaryMode, active, es) {
                        prefs.pppSecondaryMode = it
                        prefs.showSecPpp = it != ArcSecondaryMode.NONE
                        renderScreen()
                    }
                }
            }

            PhaseScreen.FIELD_ROTATION -> {
                addHeaderWithTabs(
                    root = root,
                    title = if (es) "Avance" else "Advance",
                    subtitle = if (es) "Cambio en ruta" else "Ride switching",
                    tabs = listOf(
                        Triple(if (es) "Selección" else "Selection", PhaseScreen.FIELD_SELECTION, neutral),
                        Triple(if (es) "Campos" else "Fields", PhaseScreen.FIELD_CONFIGS_HUB, neutral),
                        Triple(if (es) "Avance" else "Advance", PhaseScreen.FIELD_ROTATION, active),
                    ),
                    active = PhaseScreen.FIELD_ROTATION,
                    night = night,
                )
                root.addCard(flatCard(highlight = false, night = night).apply {
                    setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
                    addFull(
                        compactOptionRow(
                            label = if (es) "Por toque" else "On tap",
                            selected = prefs.pageTapRotation && !prefs.pageAutoLoop,
                            accent = active,
                            labelColor = labelColor,
                        ) {
                            prefs.pageAutoLoop = false
                            prefs.pageTapRotation = true
                            renderScreen()
                        },
                    )
                    addFull(
                        compactOptionRow(
                            label = "Auto-loop (${prefs.autoLoopSeconds} s)",
                            selected = prefs.pageAutoLoop,
                            accent = active,
                            labelColor = labelColor,
                        ) {
                            val next = !prefs.pageAutoLoop
                            prefs.pageAutoLoop = next
                            prefs.pageTapRotation = !next
                            renderScreen()
                        },
                    )
                    if (prefs.pageAutoLoop) {
                        val currentSec = prefs.autoLoopSeconds.coerceIn(2, 60)
                        val valueLabel = TextView(this@PhaseFieldsActivity).apply {
                            text = if (es) "Intervalo: $currentSec s (2–60 s)" else "Interval: $currentSec s (2–60 s)"
                            textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(labelColor)
                            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                            setPadding(dpi(2), dpi(8), dpi(2), dpi(4))
                        }
                        addFull(valueLabel)
                        val seek = SeekBar(this@PhaseFieldsActivity).apply {
                            max = 58
                            progress = currentSec - 2
                            progressTintList = ColorStateList.valueOf(active)
                            thumbTintList = ColorStateList.valueOf(active)
                            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                                    if (!fromUser) return
                                    val sec = (progress + 2).coerceIn(2, 60)
                                    valueLabel.text = if (es) "Intervalo: $sec s (2–60 s)" else "Interval: $sec s (2–60 s)"
                                    prefs.autoLoopSeconds = sec
                                }
                                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                                override fun onStopTrackingTouch(bar: SeekBar?) { renderScreen() }
                            })
                        }
                        addFull(seek)
                        val row = LinearLayout(this@PhaseFieldsActivity).apply {
                            orientation = LinearLayout.HORIZONTAL; setPadding(0, dpi(6), 0, 0)
                        }
                        row.addView(miniBtn("− 1s", active) {
                            prefs.autoLoopSeconds = (prefs.autoLoopSeconds - 1).coerceIn(2, 60); renderScreen()
                        }, LinearLayout.LayoutParams(0, dpi(34), 1f).apply { rightMargin = dpi(4) })
                        row.addView(miniBtn("+ 1s", active) {
                            prefs.autoLoopSeconds = (prefs.autoLoopSeconds + 1).coerceIn(2, 60); renderScreen()
                        }, LinearLayout.LayoutParams(0, dpi(34), 1f).apply { leftMargin = dpi(4) })
                        addFull(row)
                    }
                })
            }

            PhaseScreen.CYCLE_STYLE -> {
                val profileCfg = loadProfileCycleConfig(activeProfile)
                addHeaderWithCycleTabs(
                    root = root,
                    title = if (es) "CICLO DINÁMICO" else "DYNAMIC CYCLE",
                    tabs = listOf(
                        Triple(if (es) "Gráfico" else "Chart", PhaseScreen.CYCLE_STYLE, active),
                        Triple(if (es) "Grados" else "Degrees", PhaseScreen.CYCLE_ANGLES, neutral),
                        Triple(if (es) "Filas" else "Rows", PhaseScreen.CYCLE_STRIPS, neutral),
                    ),
                    active = PhaseScreen.CYCLE_STYLE,
                    accent = active,
                    labelColor = labelColor,
                    night = night,
                    es = es,
                )
                root.addCard(flatCard(highlight = false, night = night).apply {
                    setPadding(dpi(8), dpi(5), dpi(8), dpi(5))
                    DynamicCycleStyle.entries.forEach { st ->
                        addFull(compactOptionRow(cycleStyleLabel(st, es), profileCfg.style == st, active, labelColor) {
                            val updated = profileCfg.copy(style = st)
                            saveProfileCycleConfig(activeProfile, updated)
                            prefs.dynamicCycleStyle = st
                            renderScreen()
                        })
                    }
                })
                root.addCard(flatCard(highlight = false, night = night).apply {
                    setPadding(dpi(8), dpi(5), dpi(8), dpi(5))
                    addFull(bodyText("${if (es) "Vista previa" else "Preview"} · ${activeProfile.badge(es)} · ${cycleStyleLabel(profileCfg.style, es)}", quiet = true).apply {
                        textSize = 11f; maxLines = 1
                    })
                    addFull(
                        CyclePreviewView(
                            context = this@PhaseFieldsActivity,
                            style = profileCfg.style,
                            angleMode = AngleDisplayMode.NONE,
                            night = night,
                        ),
                        heightPx = dpi(132),
                    )
                })
            }

            PhaseScreen.CYCLE_ANGLES -> {
                val profileCfg = loadProfileCycleConfig(activeProfile)
                addHeaderWithCycleTabs(
                    root = root,
                    title = if (es) "CICLO DINÁMICO" else "DYNAMIC CYCLE",
                    tabs = listOf(
                        Triple(if (es) "Gráfico" else "Chart", PhaseScreen.CYCLE_STYLE, neutral),
                        Triple(if (es) "Grados" else "Degrees", PhaseScreen.CYCLE_ANGLES, active),
                        Triple(if (es) "Filas" else "Rows", PhaseScreen.CYCLE_STRIPS, neutral),
                    ),
                    active = PhaseScreen.CYCLE_ANGLES,
                    accent = active,
                    labelColor = labelColor,
                    night = night,
                    es = es,
                )
                root.addCard(flatCard(highlight = false, night = night).apply {
                    setPadding(dpi(8), dpi(5), dpi(8), dpi(5))
                    AngleDisplayMode.entries.forEach { mode ->
                        addFull(compactOptionRow(angleModeLabel(mode, es), profileCfg.angleMode == mode, active, labelColor) {
                            val updated = profileCfg.copy(angleMode = mode)
                            saveProfileCycleConfig(activeProfile, updated)
                            prefs.angleDisplayMode = mode
                            renderScreen()
                        })
                    }
                })
                root.addCard(flatCard(highlight = false, night = night).apply {
                    setPadding(dpi(8), dpi(5), dpi(8), dpi(5))
                    addFull(bodyText("${if (es) "Vista previa" else "Preview"} · ${activeProfile.badge(es)} · ${angleModeLabel(profileCfg.angleMode, es)}", quiet = true).apply {
                        textSize = 11f; maxLines = 1
                    })
                    addFull(
                        CyclePreviewView(
                            context = this@PhaseFieldsActivity,
                            style = profileCfg.style,
                            angleMode = profileCfg.angleMode,
                            night = night,
                        ),
                        heightPx = dpi(132),
                    )
                })
            }

            PhaseScreen.CYCLE_STRIPS -> {
                val profileCfg = loadProfileCycleConfig(activeProfile)
                addHeaderWithCycleTabs(
                    root = root,
                    title = if (es) "CICLO DINÁMICO" else "DYNAMIC CYCLE",
                    tabs = listOf(
                        Triple(if (es) "Gráfico" else "Chart", PhaseScreen.CYCLE_STYLE, neutral),
                        Triple(if (es) "Grados" else "Degrees", PhaseScreen.CYCLE_ANGLES, neutral),
                        Triple(if (es) "Filas" else "Rows", PhaseScreen.CYCLE_STRIPS, active),
                    ),
                    active = PhaseScreen.CYCLE_STRIPS,
                    accent = active,
                    labelColor = labelColor,
                    night = night,
                    es = es,
                )
                buildStripSwitcherAndList(
                    root = root,
                    profileCfg = profileCfg,
                    accent = active,
                    labelColor = labelColor,
                    night = night,
                    es = es,
                )
            }
        }
        return root
    }

    private fun addHeaderWithCycleTabs(
        root: LinearLayout,
        title: String,
        tabs: List<Triple<String, PhaseScreen, Int>>,
        active: PhaseScreen,
        accent: Int,
        labelColor: Int,
        night: Boolean,
        es: Boolean,
    ) {
        val activeColor = accentActive(night)
        val profileHighlightBorder = mutedHighlightBorder(night)
        val configuredDotColor = skyBlueLabel(night)

        root.addCard(flatCard(highlight = true, night = night).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(7))

            val headerTop = LinearLayout(this@PhaseFieldsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            headerTop.addView(
                titleText(title).apply {
                    textSize = 18f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            headerTop.addView(
                TextView(this@PhaseFieldsActivity).apply {
                    text = activeProfile.badge(es)
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(if (night) Color.rgb(132, 210, 255) else Color.rgb(24, 96, 168))
                    setPadding(dpi(7), dpi(2), dpi(7), dpi(2))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(6f)
                        setColor(if (night) Color.rgb(24, 52, 82) else Color.rgb(220, 234, 248))
                    }
                },
            )
            addFull(headerTop)

            addFull(
                bodyText(
                    if (es) {
                        "1. Selecciona el perfil a usar.\n2. Configura ajustes por perfil."
                    } else {
                        "1. Select the profile to use.\n2. Configure settings per profile."
                    },
                    quiet = true,
                ).apply {
                    textSize = 11f
                    maxLines = 2
                    setLineSpacing(dp(2f), 1f)
                    setPadding(0, dpi(3), 0, 0)
                },
            )
        }, bottomMarginDp = 4)

        root.addCard(flatCard(highlight = false, night = night).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            val rowA = LinearLayout(this@PhaseFieldsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, dpi(4))
            }
            val rowB = LinearLayout(this@PhaseFieldsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            RideProfile.entries.forEachIndexed { idx, profile ->
                val selected = profile == activeProfile
                val hasFields = profileHasAssignedFields(profile)
                val marker = if (hasFields) " •" else ""
                val btn = modernButton(
                    text = "${profile.label(es)} [${profile.badge(es)}]$marker",
                    selected = false,
                    accent = profileHighlightBorder,
                ) {
                    selectProfileDebounced(profile)
                }.apply {
                    textSize = 11f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    minWidth = 0; minimumWidth = 0; minimumHeight = 0
                    setPadding(dpi(4), dpi(3), dpi(4), dpi(3))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(6f)
                        setColor(
                            when {
                                selected && night -> Color.rgb(22, 36, 54)
                                selected -> Color.rgb(224, 236, 248)
                                night -> Color.rgb(17, 23, 35)
                                else -> Color.rgb(242, 245, 250)
                            },
                        )
                        setStroke(
                            if (selected) max(2, dpi(2)) else max(1, dpi(1)),
                            if (selected) profileHighlightBorder else mutedCardBorder(night),
                        )
                    }
                    setTextColor(
                        when {
                            selected || hasFields -> configuredDotColor
                            else -> labelColor
                        },
                    )
                }
                val lp = LinearLayout.LayoutParams(0, dpi(32), 1f).apply {
                    if (idx % 2 == 0) rightMargin = dpi(3) else leftMargin = dpi(3)
                }
                if (idx < 2) rowA.addView(btn, lp) else rowB.addView(btn, lp)
            }
            addFull(rowA)
            addFull(rowB)
        }, bottomMarginDp = 4)

        root.addCard(flatCard(highlight = false, night = night).apply {
            setPadding(dpi(6), dpi(5), dpi(6), dpi(5))
            val barFrame = LinearLayout(this@PhaseFieldsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dpi(3), dpi(3), dpi(3), dpi(3))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(7f)
                    setColor(if (night) Color.rgb(14, 20, 30) else Color.rgb(228, 234, 242))
                    setStroke(max(1, dpi(1)), mutedCardBorder(night))
                }
            }
            tabs.forEachIndexed { idx, (label, target, _) ->
                val isCurrent = active == target
                val tabBtn = modernButton(label, selected = isCurrent, accent = activeColor) { navigate(target) }.apply {
                    textSize = 12f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    minWidth = 0; minimumWidth = 0; minimumHeight = 0
                    setPadding(dpi(2), dpi(4), dpi(2), dpi(4))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(6f)
                        setColor(if (isCurrent) activeColor else if (night) Color.rgb(24, 34, 50) else Color.TRANSPARENT)
                        setStroke(max(1, dpi(2)), if (isCurrent) activeColor else mutedCardBorder(night))
                    }
                    setTextColor(if (isCurrent) Color.WHITE else uiTheme().text)
                }
                barFrame.addView(
                    tabBtn,
                    LinearLayout.LayoutParams(0, dpi(34), 1f).apply { if (idx > 0) leftMargin = dpi(4) },
                )
            }
            addFull(barFrame)
        }, bottomMarginDp = 4)
    }

    private fun addHeaderWithTabs(
        root: LinearLayout,
        title: String,
        subtitle: String,
        tabs: List<Triple<String, PhaseScreen, Int>>,
        active: PhaseScreen,
        night: Boolean,
    ) {
        val activeColor = accentActive(night)
        root.addCard(flatCard(highlight = true, night = night).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(7))
            addFull(titleText(title).apply { textSize = 18f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            addFull(bodyText(subtitle, quiet = true).apply {
                textSize = 11.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                setPadding(0, 0, 0, dpi(6))
            })
            val barFrame = LinearLayout(this@PhaseFieldsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(7f)
                    setColor(if (night) Color.rgb(14, 20, 30) else Color.rgb(228, 234, 242))
                    setStroke(max(1, dpi(1)), mutedCardBorder(night))
                }
            }
            tabs.forEachIndexed { idx, (label, target, _) ->
                val isCurrent = active == target
                val tabBtn = modernButton(label, selected = isCurrent, accent = activeColor) { navigate(target) }.apply {
                    textSize = 12f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    minWidth = 0; minimumWidth = 0; minimumHeight = 0
                    setPadding(dpi(2), dpi(4), dpi(2), dpi(4))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(6f)
                        setColor(if (isCurrent) activeColor else if (night) Color.rgb(24, 34, 50) else Color.TRANSPARENT)
                        setStroke(max(1, dpi(2)), if (isCurrent) activeColor else mutedCardBorder(night))
                    }
                    setTextColor(if (isCurrent) Color.WHITE else uiTheme().text)
                }
                barFrame.addView(
                    tabBtn,
                    LinearLayout.LayoutParams(0, dpi(34), 1f).apply { if (idx > 0) leftMargin = dpi(4) },
                )
            }
            addFull(barFrame)
        }, bottomMarginDp = 4)
    }

    private fun flatCard(highlight: Boolean, night: Boolean): LinearLayout =
        vertical().apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(if (highlight) 10f else 8f)
                setColor(
                    when {
                        highlight && night -> Color.rgb(16, 22, 34)
                        highlight -> Color.rgb(234, 240, 247)
                        night -> Color.rgb(20, 28, 42)
                        else -> Color.rgb(240, 244, 249)
                    },
                )
                setStroke(
                    if (highlight) max(2, dpi(2)) else max(1, dpi(1)),
                    if (highlight) mutedHighlightBorder(night) else mutedCardBorder(night),
                )
            }
        }

    private fun addInlineMetricCard(
        root: LinearLayout,
        title: String,
        subtitle: String,
        titleColor: Int,
        night: Boolean,
        content: LinearLayout.() -> Unit,
    ) {
        root.addCard(flatCard(highlight = false, night = night).apply {
            setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
            addFull(bodyText(title).apply {
                typeface = Typeface.DEFAULT_BOLD; textSize = 14f; setTextColor(titleColor)
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            })
            addFull(bodyText(subtitle, quiet = true).apply {
                textSize = 11.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                setPadding(0, 0, 0, dpi(4))
            })
            content()
        }, bottomMarginDp = 4)
    }

    private fun LinearLayout.addArcModeChips(
        secondaryLabel: String,
        current: ArcSecondaryMode,
        accent: Int,
        es: Boolean,
        onSelect: (ArcSecondaryMode) -> Unit,
    ) {
        val row1 = LinearLayout(this@PhaseFieldsActivity).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(chipBtn(if (es) "Solo" else "Only", current == ArcSecondaryMode.NONE, accent) { onSelect(ArcSecondaryMode.NONE) }, LinearLayout.LayoutParams(0, dpi(32), 1f).apply { rightMargin = dpi(3) })
        row1.addView(chipBtn(if (es) "+ Media" else "+ Avg", current == ArcSecondaryMode.ONE_AVG, accent) { onSelect(ArcSecondaryMode.ONE_AVG) }, LinearLayout.LayoutParams(0, dpi(32), 1f).apply { leftMargin = dpi(3) })
        addFull(row1)

        val row2 = LinearLayout(this@PhaseFieldsActivity).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, dpi(4), 0, 0)
        }
        row2.addView(chipBtn("+ $secondaryLabel", current == ArcSecondaryMode.ONE_LENGTH, accent) { onSelect(ArcSecondaryMode.ONE_LENGTH) }, LinearLayout.LayoutParams(0, dpi(32), 1f).apply { rightMargin = dpi(3) })
        row2.addView(chipBtn(if (es) "+ Ambos" else "+ Both", current == ArcSecondaryMode.TWO_BOTH, accent) { onSelect(ArcSecondaryMode.TWO_BOTH) }, LinearLayout.LayoutParams(0, dpi(32), 1f).apply { leftMargin = dpi(3) })
        addFull(row2)
    }

    private fun chipBtn(label: String, selected: Boolean, accent: Int, onClick: () -> Unit) =
        modernButton(label, selected = selected, accent = accent, onClick = onClick).apply {
            textSize = 11.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            minWidth = 0; minimumWidth = 0; minimumHeight = 0
            setPadding(dpi(4), dpi(2), dpi(4), dpi(2))
        }

    private fun buildStripSwitcherAndList(
        root: LinearLayout,
        profileCfg: ProfileCycleConfig,
        accent: Int,
        labelColor: Int,
        night: Boolean,
        es: Boolean,
    ) {
        val cfgTop = profileCfg.topMetrics
        val cfgBottom = profileCfg.bottomMetrics
        val neutral = accentNeutral(night)
        val slotHeaderColor = skyBlueLabel(night)

        root.addCard(flatCard(highlight = false, night = night).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            val switcher = LinearLayout(this@PhaseFieldsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, dpi(7))
            }
            switcher.addView(
                modernButton(if (es) "Arriba" else "Top", selected = editingTopStrip, accent = if (editingTopStrip) accent else neutral) {
                    editingTopStrip = true; renderScreen()
                }.apply {
                    textSize = 12f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    minWidth = 0; minimumWidth = 0; minimumHeight = 0
                    setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
                },
                LinearLayout.LayoutParams(0, dpi(34), 1f).apply { rightMargin = dpi(3) },
            )
            switcher.addView(
                modernButton(if (es) "Abajo" else "Bottom", selected = !editingTopStrip, accent = if (!editingTopStrip) accent else neutral) {
                    editingTopStrip = false; renderScreen()
                }.apply {
                    textSize = 12f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    minWidth = 0; minimumWidth = 0; minimumHeight = 0
                    setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
                },
                LinearLayout.LayoutParams(0, dpi(34), 1f).apply { leftMargin = dpi(3) },
            )
            addFull(switcher)

            val activeRow = if (editingTopStrip) cfgTop else cfgBottom
            val safeSlot = (if (editingTopStrip) activeTopSlot else activeBottomSlot)
                .coerceIn(0, BottomStripMetric.MAX_STRIP_METRICS - 1)

            val slotsGrid = LinearLayout(this@PhaseFieldsActivity).apply { orientation = LinearLayout.VERTICAL }
            for (rowStart in 0 until BottomStripMetric.MAX_STRIP_METRICS step 2) {
                val row = LinearLayout(this@PhaseFieldsActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    if (rowStart > 0) setPadding(0, dpi(5), 0, 0)
                }
                for (offset in 0..1) {
                    val i = rowStart + offset
                    if (i >= BottomStripMetric.MAX_STRIP_METRICS) break
                    val metric = activeRow.getOrNull(i)
                    val selected = safeSlot == i
                    val slotBox = LinearLayout(this@PhaseFieldsActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_VERTICAL
                        minimumHeight = dpi(54)
                        setPadding(dpi(7), dpi(7), dpi(7), dpi(7))
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(7f)
                            setColor(
                                when {
                                    selected && night -> Color.rgb(24, 52, 82)
                                    selected -> Color.rgb(220, 234, 248)
                                    night -> Color.rgb(18, 25, 38)
                                    else -> Color.rgb(240, 244, 249)
                                },
                            )
                            setStroke(
                                if (selected) max(1, dpi(2)) else max(1, dpi(1)),
                                if (selected) mutedHighlightBorder(night) else mutedCardBorder(night),
                            )
                        }
                        addView(TextView(this@PhaseFieldsActivity).apply {
                            text = slotShortLabel(i, es)
                            textSize = 12.5f
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(slotHeaderColor)
                            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                        })
                        addView(TextView(this@PhaseFieldsActivity).apply {
                            text = metric?.let { metricLabel(it, es) } ?: "—"
                            textSize = 11.5f
                            typeface = Typeface.DEFAULT
                            setTextColor(labelColor)
                            alpha = 0.85f
                            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                            setPadding(0, dpi(5), 0, 0)
                        })
                        setOnClickListener {
                            if (editingTopStrip) activeTopSlot = i else activeBottomSlot = i
                            renderScreen()
                        }
                    }
                    row.addView(
                        slotBox,
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (offset == 0) rightMargin = dpi(3) else leftMargin = dpi(3)
                        },
                    )
                }
                slotsGrid.addView(row)
            }
            addFull(slotsGrid)
        }, bottomMarginDp = 4)

        val activeRow = if (editingTopStrip) cfgTop else cfgBottom
        val otherRow = if (editingTopStrip) cfgBottom else cfgTop
        val safeSlot = (if (editingTopStrip) activeTopSlot else activeBottomSlot)
            .coerceIn(0, BottomStripMetric.MAX_STRIP_METRICS - 1)
        val currentSlotMetric = activeRow.getOrNull(safeSlot)
        val usedElsewhere: Set<BottomStripMetric> = buildSet {
            activeRow.forEachIndexed { idx, m -> if (idx != safeSlot && m != null) add(m) }
            otherRow.filterNotNull().forEach { add(it) }
        }

        root.addCard(flatCard(highlight = false, night = night).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            addFull(
                compactOptionRow(
                    label = if (es) "— · Sin asignar" else "— · Unassigned",
                    selected = currentSlotMetric == null,
                    accent = accent,
                    labelColor = labelColor,
                ) {
                    val updatedActive = activeRow.toMutableList().apply {
                        while (size < BottomStripMetric.MAX_STRIP_METRICS) add(null)
                        set(safeSlot, null)
                    }
                    val newTop = if (editingTopStrip) updatedActive else cfgTop
                    val newBottom = if (editingTopStrip) cfgBottom else updatedActive
                    val updatedCfg = profileCfg.copy(topMetrics = newTop, bottomMetrics = newBottom)
                    saveProfileCycleConfig(activeProfile, updatedCfg)
                    syncProfileToPrefs(activeProfile, updatedCfg)
                    renderScreen()
                },
            )
        }, bottomMarginDp = 4)

        BottomStripMetric.grouped().forEach { (group, metrics) ->
            val available = metrics.filter { it == currentSlotMetric || it !in usedElsewhere }
            if (available.isEmpty()) return@forEach
            val color = groupAccent(group, neutral, night)
            root.addCard(flatCard(highlight = false, night = night).apply {
                setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
                addFull(bodyText(groupLabel(group, es)).apply {
                    typeface = Typeface.DEFAULT_BOLD; setTextColor(color)
                    maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                })
                available.forEach { metric ->
                    val unitPart = if (metric.unit.isNotEmpty()) " (${metric.unit})" else ""
                    addFull(
                        compactOptionRow(
                            label = "${metric.tag}$unitPart · ${metricLabel(metric, es)}",
                            selected = currentSlotMetric == metric,
                            accent = accent,
                            labelColor = labelColor,
                        ) {
                            val updatedActive = activeRow.toMutableList().apply {
                                while (size < BottomStripMetric.MAX_STRIP_METRICS) add(null)
                                set(safeSlot, metric)
                            }
                            val newTop = if (editingTopStrip) updatedActive else cfgTop
                            val newBottom = if (editingTopStrip) cfgBottom else updatedActive
                            val updatedCfg = profileCfg.copy(topMetrics = newTop, bottomMetrics = newBottom)
                            saveProfileCycleConfig(activeProfile, updatedCfg)
                            syncProfileToPrefs(activeProfile, updatedCfg)
                            renderScreen()
                        },
                    )
                }
            }, bottomMarginDp = 4)
        }
    }

    private fun compactOptionRow(
        label: String,
        selected: Boolean,
        accent: Int,
        labelColor: Int,
        onClick: () -> Unit,
    ): LinearLayout = circleOptionRow(label, selected, accent, labelColor, onClick = onClick).apply {
        setPadding(dpi(2), dpi(2), dpi(2), dpi(2))
        (getChildAt(1) as? TextView)?.apply {
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END; textSize = 13f
        }
    }

    private fun compactOrderRow(
        index: Int,
        lastIndex: Int,
        label: String,
        enabled: Boolean,
        accent: Int,
        labelColor: Int,
        onToggle: () -> Unit,
        onUp: () -> Unit,
        onDown: () -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        addView(compactOptionRow(label, enabled, accent, labelColor, onToggle), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val canUp = index > 0; val canDown = index < lastIndex
        addView(miniBtn("↑", accent, enabled = canUp) { if (canUp) onUp() }, LinearLayout.LayoutParams(dpi(34), dpi(32)).apply { leftMargin = dpi(4) })
        addView(miniBtn("↓", accent, enabled = canDown) { if (canDown) onDown() }, LinearLayout.LayoutParams(dpi(34), dpi(32)).apply { leftMargin = dpi(3) })
    }

    private fun miniBtn(text: String, accent: Int, enabled: Boolean = true, onClick: () -> Unit) =
        modernButton(text, selected = false, accent = accent, onClick = onClick).apply {
            isEnabled = enabled; alpha = if (enabled) 1f else 0.35f; textSize = 12.5f
            minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0; setPadding(0, 0, 0, 0)
        }

    private fun addHeader(root: LinearLayout, title: String, subtitle: String) {
        root.addCard(flatCard(highlight = true, night = isNight()).apply {
            setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
            addFull(titleText(title).apply { textSize = 18f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            addFull(bodyText(subtitle, quiet = true).apply { textSize = 11.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        }, bottomMarginDp = 4)
    }

    private fun addNavCard(root: LinearLayout, title: String, subtitle: String, accent: Int, es: Boolean, onClick: () -> Unit) {
        root.addCard(flatCard(highlight = false, night = isNight()).apply {
            setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
            addFull(bodyText(title).apply { typeface = Typeface.DEFAULT_BOLD; textSize = 14.5f; maxLines = 1 })
            addFull(bodyText(subtitle, quiet = true).apply { textSize = 11.5f; maxLines = 1; setPadding(0, 0, 0, dpi(4)) })
            addFull(modernButton(if (es) "Abrir →" else "Open →", selected = false, accent = accent, onClick = onClick).apply {
                textSize = 12.5f; maxLines = 1; minimumHeight = 0; setPadding(dpi(6), dpi(2), dpi(6), dpi(2))
            }, heightPx = dpi(32))
        }, bottomMarginDp = 4)
    }

    private inner class CyclePreviewView(
        context: Context,
        private val style: DynamicCycleStyle,
        private val angleMode: AngleDisplayMode,
        private val night: Boolean,
    ) : View(context) {
        private val painterTheme = Theme(night)
        private val samplePpLeft = Angles(1.0, 186.0)
        private val samplePppLeft = Angles(48.0, 105.0)
        private val samplePpRight = Angles(1.0, 193.0)
        private val samplePppRight = Angles(53.0, 110.0)
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 16f || h <= 16f) return

            val es = isSpanish()
            rect.set(dp(4f), dp(4f), w - dp(4f), h - dp(4f))
            DynamicsPainter.drawCrankPair(
                c = canvas,
                rect = rect,
                ppLeft = samplePpLeft,
                pppLeft = samplePppLeft,
                ppRight = samplePpRight,
                pppRight = samplePppRight,
                theme = painterTheme,
                textPx = dp(12f),
                angleDisplayMode = angleMode,
                style = style,
                leftLabel = if (es) "I" else "L",
                rightLabel = if (es) "D" else "R",
            )
        }
    }

    companion object {
        const val EXTRA_FOCUS_SECTION = "extra_focus_section"
        const val SECTION_DYNAMIC_CYCLE = "section_dynamic_cycle"
        const val SECTION_DYNAMIC_FIELD = "section_dynamic_field"
        private const val EMPTY_TOKEN = "NONE"
    }
}