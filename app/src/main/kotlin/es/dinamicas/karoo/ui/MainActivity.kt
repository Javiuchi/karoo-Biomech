package es.dinamicas.karoo.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import es.dinamicas.karoo.data.Prefs
import kotlin.math.max

/** Pantalla principal de KAROO BIOMECH. */
class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val night = isNight()
        val root = vertical()

        val titleBorderColor = if (night) Color.rgb(104, 152, 204) else Color.rgb(66, 114, 166)
        val boxFillColor = if (night) Color.rgb(20, 28, 42) else Color.rgb(240, 244, 249)
        val boxBorderColor = if (night) Color.rgb(84, 108, 140) else Color.rgb(148, 162, 184)

        val headerCard = cardContainer(accentBorder = true).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10f)
                setColor(if (night) Color.rgb(16, 22, 34) else Color.rgb(234, 240, 247))
                setStroke(max(2, dpi(2)), titleBorderColor)
            }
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
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(8f)
                    setColor(boxFillColor)
                    setStroke(max(1, dpi(1)), boxBorderColor)
                }
                setTextColor(uiTheme().text)
            }

        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, gap)
        }
        row1.addView(
            equalMenuButton("Vinculación dispositivo") {
                startActivity(Intent(this, SettingsActivity::class.java))
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap },
        )
        row1.addView(
            equalMenuButton("Dinámica bilateral") {
                startActivity(
                    Intent(this, PhaseFieldsActivity::class.java)
                        .putExtra(PhaseFieldsActivity.EXTRA_FOCUS_SECTION, PhaseFieldsActivity.SECTION_DYNAMIC_FIELD),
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
            equalMenuButton("Ciclo Dinámico") {
                startActivity(
                    Intent(this, PhaseFieldsActivity::class.java)
                        .putExtra(PhaseFieldsActivity.EXTRA_FOCUS_SECTION, PhaseFieldsActivity.SECTION_DYNAMIC_CYCLE),
                )
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap },
        )
        row2.addView(
            equalMenuButton("Alertas", accent = Color.rgb(255, 145, 0)) {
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
            equalMenuButton("Actividades", accent = Color.rgb(0, 230, 118)) {
                startActivity(Intent(this, ActivitiesActivity::class.java))
            },
            LinearLayout.LayoutParams(0, btnH, 1f),
        )
        menuCard.addFull(row3)

        root.addCard(menuCard, bottomMarginDp = 10)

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

    private fun refreshStatus() {
        val p = Prefs(this)
        val dn = p.deviceNumber
        status.text = if (dn == 0) {
            "Pedales: sin vincular\n(elige medidor)"
        } else {
            "Pedales: ID ANT+ #$dn"
        }
    }
}