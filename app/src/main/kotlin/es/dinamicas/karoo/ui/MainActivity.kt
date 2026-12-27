package es.dinamicas.karoo.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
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
    private lateinit var scroll: ScrollView

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Prefs.wrapContext(newBase))
    }

    private fun isSpanish(): Boolean =
        resources.configuration.locales[0]?.language == "es"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val night = isNight()
        val es = isSpanish()
        val root = vertical().apply {
            clipToPadding = false
            clipChildren = false
            setPadding(dpi(8), dpi(12), dpi(8), dpi(8))
        }

        val cyanAccent = Color.rgb(34, 211, 238)
        val headerBg = if (night) Color.rgb(13, 20, 34) else Color.rgb(22, 34, 56)
        val headerBorder = if (night) Color.rgb(56, 189, 248) else Color.rgb(37, 99, 235)
        val boxFillColor = if (night) Color.rgb(18, 26, 42) else Color.rgb(238, 244, 251)
        val statusBg = if (night) Color.rgb(24, 35, 56) else Color.rgb(226, 235, 247)

        val headerCard = cardContainer(accentBorder = true).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(headerBg, if (night) Color.rgb(22, 34, 58) else Color.rgb(30, 48, 78)),
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12f)
                setStroke(max(2, dpi(2)), headerBorder)
            }
            setPadding(dpi(9), dpi(6), dpi(9), dpi(7))

            // Fila superior: Logo + KAROO / BIOMECH alineado a la izquierda
            val headerRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, 0)
            }

            val logoSize = dpi(46)
            val logoView = ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_dinamicas)
                adjustViewBounds = true
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = getString(R.string.app_name)
                imageTintList = ColorStateList.valueOf(Color.WHITE)
            }
            headerRow.addView(
                logoView,
                LinearLayout.LayoutParams(logoSize, logoSize).apply {
                    rightMargin = dpi(9)
                },
            )

            val titleView = titleText("KAROO\nBIOMECH").apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                textAlignment = TextView.TEXT_ALIGNMENT_VIEW_START
                maxLines = 2
                setLineSpacing(0f, 0.92f)
                setPadding(0, 0, 0, 0)
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            }
            headerRow.addView(
                titleView,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            addFull(headerRow)

            // Fila inferior: Estado alineado a la izquierda a todo el ancho de la caja
            status = bodyText("", quiet = true).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                textAlignment = TextView.TEXT_ALIGNMENT_VIEW_START
                setPadding(dpi(9), dpi(5), dpi(9), dpi(5))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(8f)
                    setColor(statusBg)
                    setStroke(max(1, dpi(1)), Color.argb(90, 56, 189, 248))
                }
            }
            addFull(status)
            (status.layoutParams as? LinearLayout.LayoutParams)?.topMargin = dpi(6)
        }
        root.addCard(headerCard, bottomMarginDp = 7)

        val menuCard = cardContainer(accentBorder = false).apply {
            setPadding(dpi(9), dpi(5), dpi(9), dpi(8))
        }
        menuCard.addFull(
            sectionText(if (es) "AJUSTES Y CAMPOS" else "SETTINGS & FIELDS").apply {
                setTextColor(cyanAccent)
                setPadding(0, dpi(1), 0, dpi(6))
            },
        )

        val btnH = dpi(60)
        val gap = dpi(6)

        fun equalMenuButton(
            label: String,
            accent: Int = cyanAccent,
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
                setPadding(dpi(7), dpi(4), dpi(7), dpi(4))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(9f)
                    setColor(boxFillColor)
                    setStroke(
                        max(1, dpi(2)),
                        Color.argb(135, Color.red(accent), Color.green(accent), Color.blue(accent)),
                    )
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
                accent = Color.rgb(125, 211, 252),
            ) {
                showLanguageDialog(es)
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap },
        )
        row1.addView(
            equalMenuButton(
                if (es) "Vinculación dispositivo" else "Device pairing",
                accent = cyanAccent,
            ) {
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
            equalMenuButton(
                if (es) "Dinámica bilateral" else "Bilateral dynamics",
                accent = Color.rgb(129, 140, 248),
            ) {
                startActivity(
                    Intent(this, PhaseFieldsActivity::class.java)
                        .putExtra(PhaseFieldsActivity.EXTRA_FOCUS_SECTION, PhaseFieldsActivity.SECTION_DYNAMIC_FIELD),
                )
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap },
        )
        row2.addView(
            equalMenuButton(
                if (es) "Ciclo Dinámico" else "Dynamic Cycle",
                accent = Color.rgb(45, 212, 191),
            ) {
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
            equalMenuButton(if (es) "Alertas" else "Alerts", accent = Color.rgb(251, 146, 60)) {
                startActivity(Intent(this, WarningsActivity::class.java))
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap },
        )
        row3.addView(
            equalMenuButton(if (es) "Actividades" else "Rides", accent = Color.rgb(52, 211, 153)) {
                startActivity(Intent(this, ActivitiesActivity::class.java))
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap },
        )
        menuCard.addFull(row3)

        root.addCard(menuCard, bottomMarginDp = 6)

        scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setBackgroundColor(uiTheme().background)
            addView(root)
        }
        setContentView(scroll)
        scroll.post { scroll.scrollTo(0, 0) }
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
        scroll.post { scroll.scrollTo(0, 0) }
    }

    private fun refreshStatus() {
        val p = Prefs(this)
        val dn = p.deviceNumber
        val es = isSpanish()
        val night = isNight()
        if (dn == 0) {
            status.text = if (es) {
                "Potenciómetro: sin vincular\n(elige medidor)"
            } else {
                "Power meter: unpaired\n(select meter)"
            }
            status.setTextColor(if (night) Color.rgb(251, 191, 36) else Color.BLACK)
        } else {
            status.text = if (es) "Potenciómetro: ID ANT+ #$dn" else "Power meter: ANT+ ID #$dn"
            status.setTextColor(if (night) Color.rgb(52, 211, 153) else Color.rgb(5, 150, 105))
        }
    }
}