package es.dinamicas.karoo.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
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

/** Pantalla principal de KAROO BIOMECH. */
class MainActivity : Activity() {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var liveJob: Job? = null
    private lateinit var status: TextView
    private lateinit var live: LiveFieldView
    private lateinit var liveCard: LinearLayout
    private lateinit var liveHelpCard: LinearLayout
    private lateinit var liveHelp: TextView
    private var liveOn = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = vertical()

        val headerCard = cardContainer(accentBorder = true).apply {
            addFull(titleText("KAROO BIOMECH"))
            status = bodyText("", quiet = true).apply {
                setPadding(0, dpi(2), 0, 0)
            }
            addFull(status)
        }
        root.addCard(headerCard, bottomMarginDp = 10)

        val menuCard = cardContainer(accentBorder = false)
        menuCard.addFull(sectionText("AJUSTES Y CAMPOS"))

        val btnH = dpi(68)
        val gap = dpi(6)

        fun equalMenuButton(label: String, accent: Int = Color.rgb(0, 229, 255), onClick: () -> Unit): Button =
            modernButton(text = label, selected = false, accent = accent, onClick = onClick).apply {
                minWidth = 0
                minimumWidth = 0
                minHeight = btnH
                minimumHeight = btnH
                maxLines = 2
                includeFontPadding = false
                gravity = Gravity.CENTER
                setPadding(dpi(6), dpi(4), dpi(6), dpi(4))
            }

        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, gap)
        }
        row1.addView(
            equalMenuButton("Pedales ANT+") {
                startActivity(Intent(this, SettingsActivity::class.java))
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap },
        )
        row1.addView(
            equalMenuButton("Fase / Dinámica (4L)") {
                startActivity(
                    Intent(this, PhaseFieldsActivity::class.java)
                        .putExtra(PhaseFieldsActivity.EXTRA_LAYOUT_4L, true),
                )
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap },
        )
        menuCard.addFull(row1)

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, gap)
        }
        row2.addView(
            equalMenuButton("Ciclo Dinámico (6L)") {
                startActivity(
                    Intent(this, PhaseFieldsActivity::class.java)
                        .putExtra(PhaseFieldsActivity.EXTRA_LAYOUT_4L, false),
                )
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap },
        )
        row2.addView(
            equalMenuButton("Umbrales y alertas", accent = Color.rgb(255, 145, 0)) {
                startActivity(Intent(this, WarningsActivity::class.java))
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap },
        )
        menuCard.addFull(row2)

        val row3 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row3.addView(
            equalMenuButton("Actividades") {
                startActivity(Intent(this, ActivitiesActivity::class.java))
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap },
        )
        row3.addView(
            equalMenuButton("Probar en vivo", accent = Color.rgb(0, 230, 118)) { toggleLive() },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap },
        )
        menuCard.addFull(row3)

        root.addCard(menuCard, bottomMarginDp = 10)

        liveCard = cardContainer(accentBorder = true).apply {
            visibility = LinearLayout.GONE
            setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
            live = LiveFieldView(this@MainActivity)
            addFull(live, dpi(300))
        }
        root.addCard(liveCard, bottomMarginDp = 10)

        liveHelpCard = cardContainer(accentBorder = false).apply {
            visibility = LinearLayout.GONE
            addFull(sectionText("DIAGNÓSTICO ANT+"))
            liveHelp = bodyText(
                "ANT: estado del enlace y datos básicos de potencia y cadencia.\n" +
                    "din:SI / din:NO: recepción de páginas de dinámicas.\n" +
                    "p10, E0, E1, E2, otr: contadores de tramas ANT+.",
                quiet = true,
            ).apply {
                setPadding(0, dpi(2), 0, dpi(4))
                setLineSpacing(dpi(2).toFloat(), 1.15f)
            }
            addFull(liveHelp)
        }
        root.addCard(liveHelpCard, bottomMarginDp = 8)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(uiTheme().background)
            addView(root)
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onPause() {
        super.onPause()
        if (liveOn) toggleLive()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun refreshStatus() {
        val p = Prefs(this)
        val dn = p.deviceNumber
        val device = if (dn == 0) "automático (ID 0)" else "ID ANT+ #$dn"
        status.text = "Pedales: $device"
    }

    private fun toggleLive() {
        liveOn = !liveOn
        if (liveOn) {
            liveCard.visibility = LinearLayout.VISIBLE
            liveHelpCard.visibility = LinearLayout.VISIBLE
            AntController.acquire(this, HOLDER)
            liveJob = scope.launch {
                AntController.live.collect { st ->
                    live.state = st
                    if (st.status == AntLinkStatus.TRACKING) refreshStatus()
                }
            }
        } else {
            liveJob?.cancel()
            liveJob = null
            AntController.release(HOLDER)
            liveCard.visibility = LinearLayout.GONE
            liveHelpCard.visibility = LinearLayout.GONE
        }
    }

    companion object {
        private const val HOLDER = "main-live"
    }
}