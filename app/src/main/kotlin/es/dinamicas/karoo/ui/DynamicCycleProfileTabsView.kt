package es.dinamicas.karoo.v2.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import es.dinamicas.karoo.v2.R
import es.dinamicas.karoo.v2.data.CycleSlotsConfig
import es.dinamicas.karoo.v2.data.RideProfile
import es.dinamicas.karoo.v2.data.RideProfileRepository

class DynamicCycleProfileTabsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private var repository: RideProfileRepository? = null
    private var isNightMode: Boolean = false
    private var isEnglish: Boolean = false
    private var selectedTab: RideProfile = RideProfile.ROAD
    private var availableMetrics: List<Pair<String, String>> = defaultMetrics()
    private var onProfileChangedListener: ((RideProfile, CycleSlotsConfig) -> Unit)? = null

    private val tabButtons = mutableMapOf<RideProfile, Button>()
    private val topSpinners = mutableListOf<Spinner>()
    private val bottomSpinners = mutableListOf<Spinner>()
    private val badgeView = TextView(context)
    private var isBindingSpinners = false

    init {
        orientation = VERTICAL
        val pad = dp(10)
        setPadding(pad, pad, pad, pad)

        addView(buildHeaderRow())
        addView(buildTabsBar())
        addView(buildRowsContainer())
    }

    fun bind(
        repository: RideProfileRepository,
        metrics: List<Pair<String, String>> = defaultMetrics(),
        isNightMode: Boolean = false,
        isEnglish: Boolean = false,
        onProfileChanged: ((RideProfile, CycleSlotsConfig) -> Unit)? = null
    ) {
        this.repository = repository
        this.availableMetrics = metrics
        this.isNightMode = isNightMode
        this.isEnglish = isEnglish
        this.onProfileChangedListener = onProfileChanged
        this.selectedTab = repository.activeProfile.value
        applyTheme()
        refreshTabs()
        refreshSlots()
    }

    private fun buildHeaderRow(): LinearLayout = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val title = TextView(context).apply {
            text = context.getString(R.string.dynamic_cycle_profiles_title)
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        badgeView.apply {
            textSize = 11f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(dp(8), dp(3), dp(8), dp(3))
        }
        addView(title)
        addView(badgeView)
    }

    private fun buildTabsBar(): HorizontalScrollView = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        val lp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
            bottomMargin = dp(10)
        }
        layoutParams = lp

        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
        }

        RideProfile.entries.forEach { profile ->
            val btn = Button(context).apply {
                isAllCaps = false
                textSize = 13f
                setPadding(dp(12), dp(6), dp(12), dp(6))
                val btnLp = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(6)
                }
                layoutParams = btnLp
                setOnClickListener {
                    selectedTab = profile
                    repository?.setActiveProfileImmediate(profile)
                    refreshTabs()
                    refreshSlots()
                    val repo = repository
                    if (repo != null) {
                        onProfileChangedListener?.invoke(profile, repo.getConfig(profile))
                    }
                }
            }
            tabButtons[profile] = btn
            bar.addView(btn)
        }

        addView(bar)
    }

    private fun buildRowsContainer(): LinearLayout = LinearLayout(context).apply {
        orientation = VERTICAL
        addView(TextView(context).apply {
            text = context.getString(R.string.row_top_label)
            textSize = 12f
            setPadding(0, dp(4), 0, dp(4))
        })
        addView(buildSlotGrid(isTopRow = true))

        addView(TextView(context).apply {
            text = context.getString(R.string.row_bottom_label)
            textSize = 12f
            setPadding(0, dp(10), 0, dp(4))
        })
        addView(buildSlotGrid(isTopRow = false))
    }

    private fun buildSlotGrid(isTopRow: Boolean): LinearLayout = LinearLayout(context).apply {
        orientation = VERTICAL
        val targetList = if (isTopRow) topSpinners else bottomSpinners

        for (row in 0..1) {
            val rowLayout = LinearLayout(context).apply {
                orientation = HORIZONTAL
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(6)
                }
            }
            for (col in 0..1) {
                val slotIndex = row * 2 + col
                val spinner = Spinner(context).apply {
                    layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (col == 0) marginEnd = dp(6)
                    }
                }
                targetList.add(spinner)
                rowLayout.addView(spinner)
            }
            addView(rowLayout)
        }
    }

    private fun refreshTabs() {
        val activeBg = if (isNightMode) Color.parseColor("#1D4ED8") else Color.parseColor("#1E40AF")
        val inactiveBg = if (isNightMode) Color.parseColor("#262A33") else Color.parseColor("#E5E7EB")
        val activeText = Color.WHITE
        val inactiveText = if (isNightMode) Color.parseColor("#CBD5E1") else Color.parseColor("#111827")

        RideProfile.entries.forEach { profile ->
            val btn = tabButtons[profile] ?: return@forEach
            val selected = profile == selectedTab
            btn.text = profileLabel(profile)
            btn.setTextColor(if (selected) activeText else inactiveText)
            btn.background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(if (selected) activeBg else inactiveBg)
            }
        }

        badgeView.text = selectedTab.badge(isEnglish)
        badgeView.setTextColor(if (isNightMode) Color.parseColor("#67E8F9") else Color.parseColor("#1E3A8A"))
        badgeView.background = GradientDrawable().apply {
            cornerRadius = dp(6).toFloat()
            setColor(if (isNightMode) Color.parseColor("#162032") else Color.parseColor("#DBEAFE"))
        }
    }

    private fun refreshSlots() {
        val repo = repository ?: return
        val config = repo.getConfig(selectedTab)
        isBindingSpinners = true

        val labels = availableMetrics.map { it.second }
        val keys = availableMetrics.map { it.first }

        topSpinners.forEachIndexed { idx, spinner ->
            spinner.adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, labels)
            val key = config.topSlots.getOrElse(idx) { keys.first() }
            spinner.setSelection(keys.indexOf(key).coerceAtLeast(0), false)
            spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (isBindingSpinners) return
                    val chosenKey = keys[position]
                    val current = repo.getConfig(selectedTab)
                    val updated = current.withTopSlot(idx, chosenKey)
                    repo.saveSlots(selectedTab, updated)
                    onProfileChangedListener?.invoke(selectedTab, updated)
                    refreshSlots()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
        }

        bottomSpinners.forEachIndexed { idx, spinner ->
            spinner.adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, labels)
            val key = config.bottomSlots.getOrElse(idx) { keys.first() }
            spinner.setSelection(keys.indexOf(key).coerceAtLeast(0), false)
            spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (isBindingSpinners) return
                    val chosenKey = keys[position]
                    val current = repo.getConfig(selectedTab)
                    val updated = current.withBottomSlot(idx, chosenKey)
                    repo.saveSlots(selectedTab, updated)
                    onProfileChangedListener?.invoke(selectedTab, updated)
                    refreshSlots()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
        }

        isBindingSpinners = false
    }

    private fun applyTheme() {
        setBackgroundColor(if (isNightMode) Color.parseColor("#0B0F17") else Color.parseColor("#FFFFFF"))
    }

    private fun profileLabel(profile: RideProfile): String = when (profile) {
        RideProfile.INDOOR -> context.getString(R.string.profile_indoor)
        RideProfile.ROAD -> context.getString(R.string.profile_road)
        RideProfile.GRAVEL -> context.getString(R.string.profile_gravel)
        RideProfile.MTB -> context.getString(R.string.profile_mtb)
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    companion object {
        fun defaultMetrics(): List<Pair<String, String>> = listOf(
            "PWR" to "PWR",
            "P3S" to "P3S",
            "FTP" to "FTP",
            "CAD" to "CAD",
            "CAVG" to "CAVG",
            "SPD" to "SPD",
            "DIST" to "DIST",
            "ELEV" to "ELEV",
            "GRD" to "GRD",
            "HR" to "HR",
            "STD_SIT" to "STD/SIT",
            "STANDS" to "STANDS",
            "TIME" to "TIME"
        )
    }
}