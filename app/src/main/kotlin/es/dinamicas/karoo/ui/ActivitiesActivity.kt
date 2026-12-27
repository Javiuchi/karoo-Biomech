package es.dinamicas.karoo.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.data.RideStore
import es.dinamicas.karoo.data.RideSummary
import es.dinamicas.karoo.render.DynamicsPainter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Listado de actividades registradas por la extensión. */
class ActivitiesActivity : Activity() {
    private lateinit var list: LinearLayout
    private lateinit var scroll: ScrollView

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Prefs.wrapContext(newBase))
    }

    private fun isSpanish(): Boolean =
        resources.configuration.locales[0]?.language == "es"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val es = isSpanish()
        val root = vertical().apply {
            clipToPadding = false
            clipChildren = false
            setPadding(dpi(10), dpi(10), dpi(10), dpi(10))
        }
        root.addFull(titleText(if (es) "Actividades" else "Rides"))
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addFull(list)
        scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setBackgroundColor(uiTheme().background)
            addView(root)
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        refreshList()
        scroll.post { scroll.scrollTo(0, 0) }
    }

    private fun refreshList() {
        list.removeAllViews()
        val es = isSpanish()
        val rides = RideStore(this).list()
        if (rides.isEmpty()) {
            list.addFull(
                bodyText(
                    if (es) "Todavía no hay actividades. Añade los campos de Dinámicas a un perfil y sal a rodar."
                    else "No rides yet. Add Dynamics fields to a profile and go for a ride.",
                    quiet = true,
                ).apply { gravity = Gravity.CENTER },
            )
            return
        }
        val locale = if (es) Locale.forLanguageTag("es-ES") else Locale.US
        val fmt = SimpleDateFormat(if (es) "EEE d MMM yyyy, HH:mm" else "EEE, MMM d yyyy, HH:mm", locale)
        for (r in rides) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dpi(8), 0, dpi(8))
                isClickable = true
                setOnClickListener {
                    startActivity(Intent(this@ActivitiesActivity, RideDetailActivity::class.java).putExtra(RideDetailActivity.EXTRA_ID, r.id))
                }
                setOnLongClickListener {
                    confirmDelete(r)
                    true
                }
            }
            val inProgress = if (es) "  (en curso)" else "  (in progress)"
            val title = fmt.format(Date(r.startMs)).replaceFirstChar { it.uppercase() } +
                if (r.finished) "" else inProgress
            row.addFull(bodyText(title).apply { textSize = 17f })
            row.addFull(bodyText(rideLine(r, es), quiet = true))
            list.addFull(row)
        }
        list.addFull(
            bodyText(
                if (es) "Mantén pulsada una actividad para borrarla."
                else "Long-press a ride to delete it.",
                quiet = true,
            ).apply { gravity = Gravity.CENTER },
        )
    }

    private fun rideLine(r: RideSummary, es: Boolean): String {
        val a = r.activity
        val parts = mutableListOf(DynamicsPainter.duration(a.recordedS))
        if (a.ppLeft != null || a.ppRight != null) {
            val ppLabel = if (es) "FP" else "PP"
            parts += "$ppLabel ${DynamicsPainter.deg(a.ppLeft?.arc)}/${DynamicsPainter.deg(a.ppRight?.arc)}"
        }
        if (a.pcoLeft != null || a.pcoRight != null) {
            parts += "PCO ${a.pcoLeft?.let { String.format(Locale.US, "%+.0f", it) } ?: "—"}/${a.pcoRight?.let { String.format(Locale.US, "%+.0f", it) } ?: "—"} mm"
        }
        a.standingPct?.let {
            val standLabel = if (es) "de pie" else "standing"
            parts += String.format(Locale.US, "$standLabel %.0f %%", it)
        }
        if (!a.hasDynamics) parts += if (es) "sin datos de dinámicas" else "no dynamics data"
        return parts.joinToString(" · ")
    }

    private fun confirmDelete(r: RideSummary) {
        val es = isSpanish()
        AlertDialog.Builder(this)
            .setMessage(
                if (es) "¿Borrar esta actividad del registro de la extensión? El FIT del Karoo no se toca."
                else "Delete this ride from the extension log? The Karoo FIT file is untouched.",
            )
            .setPositiveButton(if (es) "Borrar" else "Delete") { _, _ ->
                RideStore(this).delete(r.id)
                refreshList()
            }
            .setNegativeButton(if (es) "Cancelar" else "Cancel", null)
            .show()
    }
}