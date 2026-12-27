package es.dinamicas.karoo.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.v2.R
import kotlin.math.max

/** Pantalla principal de KAROO BIOMECH. */
class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Prefs.wrapContext(newBase))
    }

    private fun isSpanish(): Boolean =
        resources.configuration.locales[0]?.language == "es"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val night = isNight()
        val es = isSpanish()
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
            val headerRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val logoSize = dpi(48)
            val logoView = ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_dinamicas)
                adjustViewBounds = true
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = getString(R.string.app_name)
            }
            headerRow.addView(
                logoView,
                LinearLayout.LayoutParams(logoSize, logoSize).apply {
                    rightMargin = dpi(10)
                },
            )

            val headerTexts = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
            }
            headerTexts.addView(titleText("KAROO BIOMECH"))
            status = bodyText("", quiet = true).apply {
                setPadding(0, dpi(2), 0, 0)
            }
            headerTexts.addView(status)
            headerRow.addView(
                headerTexts,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            addFull(headerRow)
        }
        root.addCard(headerCard, bottomMarginDp = 10)

        val menuCard = cardContainer(accentBorder = false)
        menuCard.addFull(sectionText(if (es) "AJUSTES Y CAMPOS" else "SETTINGS & FIELDS"))

        val btnH = dpi(68)
        val gap = dpi(6)

        fun equalMenuButton(
            label: String,
            accent: Int = Color.rgb(0, 229, 255),
            onClick: () -> Unit,
        ): Button =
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

        // Fila 1: 1. Idioma / Language | 2. Vinculación dispositivo / Device pairing
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, gap)
        }
        row1.addView(
            equalMenuButton(
                languageButtonLabel(Prefs(this).appLanguage, es),
                accent = Color.rgb(138, 186, 232),
            ) {
                showLanguageDialog(es)
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap },
        )
        row1.addView(
            equalMenuButton(if (es) "Vinculación dispositivo" else "Device pairing") {
                startActivity(Intent(this, SettingsActivity::class.java))
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap },
        )
        menuCard.addFull(row1)

        // Fila 2: Dinámica bilateral | Ciclo Dinámico
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, gap)
        }
        row2.addView(
            equalMenuButton(if (es) "Dinámica bilateral" else "Bilateral dynamics") {
                startActivity(
                    Intent(this, PhaseFieldsActivity::class.java)
                        .putExtra(PhaseFieldsActivity.EXTRA_FOCUS_SECTION, PhaseFieldsActivity.SECTION_DYNAMIC_FIELD),
                )
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap },
        )
        row2.addView(
            equalMenuButton(if (es) "Ciclo Dinámico" else "Dynamic Cycle") {
                startActivity(
                    Intent(this, PhaseFieldsActivity::class.java)
                        .putExtra(PhaseFieldsActivity.EXTRA_FOCUS_SECTION, PhaseFieldsActivity.SECTION_DYNAMIC_CYCLE),
                )
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap },
        )
        menuCard.addFull(row2)

        // Fila 3: Alertas | Actividades
        val row3 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row3.addView(
            equalMenuButton(if (es) "Alertas" else "Alerts", accent = Color.rgb(255, 145, 0)) {
                startActivity(Intent(this, WarningsActivity::class.java))
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap },
        )
        row3.addView(
            equalMenuButton(if (es) "Actividades" else "Rides", accent = Color.rgb(0, 230, 118)) {
                startActivity(Intent(this, ActivitiesActivity::class.java))
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap },
        )
        menuCard.addFull(row3)

        root.addCard(menuCard, bottomMarginDp = 10)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(uiTheme().background)
            addView(root)
        }
        setContentView(scroll)
    }

    private fun languageButtonLabel(lang: String, es: Boolean): String = when (lang) {
        Prefs.LANG_EN -> if (es) "Idioma:\nEnglish" else "Language:\nEnglish"
        Prefs.LANG_ES -> if (es) "Idioma:\nEspañol" else "Language:\nEspañol"
        else -> if (es) "Idioma:\nAuto" else "Language:\nAuto"
    }

    private fun showLanguageDialog(es: Boolean) {
        val prefs = Prefs(this)
        val options = arrayOf(
            if (es) "Automático (dispositivo)" else "Auto (device)",
            "English",
            "Español",
        )
        val values = arrayOf(Prefs.LANG_SYSTEM, Prefs.LANG_EN, Prefs.LANG_ES)
        val checked = values.indexOf(prefs.appLanguage).coerceAtLeast(0)

        android.app.AlertDialog.Builder(this)
            .setTitle(if (es) "Idioma" else "Language")
            .setSingleChoiceItems(options, checked) { dialog, which ->
                val selected = values.getOrElse(which) { Prefs.LANG_SYSTEM }
                if (selected != prefs.appLanguage) {
                    prefs.appLanguage = selected
                    dialog.dismiss()
                    recreate()
                } else {
                    dialog.dismiss()
                }
            }
            .setNegativeButton(if (es) "Cancelar" else "Cancel", null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun refreshStatus() {
        val p = Prefs(this)
        val dn = p.deviceNumber
        val es = isSpanish()
        status.text = if (dn == 0) {
            if (es) "Pedales: sin vincular\n(elige medidor)" else "Pedals: unpaired\n(select meter)"
        } else {
            if (es) "Pedales: ID ANT+ #$dn" else "Pedals: ANT+ ID #$dn"
        }
    }
}