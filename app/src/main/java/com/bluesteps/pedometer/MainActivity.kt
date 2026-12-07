package com.bluesteps.pedometer

import android.Manifest
import android.app.Dialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private lateinit var db: StepDatabaseHelper
    private lateinit var prefs: PrefsManager
    private lateinit var contentContainer: LinearLayout
    private lateinit var periodSwitcher: LinearLayout

    private lateinit var subTabDay: TextView
    private lateinit var subTabWeek: TextView
    private lateinit var subTabMonth: TextView

    private lateinit var navHome: TextView
    private lateinit var navCompare: TextView
    private lateinit var navHistory: TextView
    private lateinit var navSettings: TextView

    private var mainTab = "home"          // home | compare | history | settings
    private var homeSubTab = "day"        // day | week | month
    private var selectedDate: LocalDate = LocalDate.now()
    private var selectedWeekStart: LocalDate = StepUtils.mondayOf(LocalDate.now())
    private var selectedMonth: YearMonth = YearMonth.now()
    private var historyYearFilter: String = "all"

    private var swipeDownX = 0f
    private var swipeDownY = 0f

    private val stepReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            renderCurrentScreen()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        db = StepDatabaseHelper(this)
        prefs = PrefsManager(this)

        contentContainer = findViewById(R.id.contentContainer)
        periodSwitcher = findViewById(R.id.periodSwitcher)

        subTabDay = findViewById(R.id.subTabDay)
        subTabWeek = findViewById(R.id.subTabWeek)
        subTabMonth = findViewById(R.id.subTabMonth)

        navHome = findViewById(R.id.navHome)
        navCompare = findViewById(R.id.navCompare)
        navHistory = findViewById(R.id.navHistory)
        navSettings = findViewById(R.id.navSettings)

        findViewById<TextView>(R.id.btnGoalHeader).setOnClickListener { showGoalDialog() }

        subTabDay.setOnClickListener { setHomeSubTab("day") }
        subTabWeek.setOnClickListener { setHomeSubTab("week") }
        subTabMonth.setOnClickListener { setHomeSubTab("month") }

        navHome.setOnClickListener { setMainTab("home") }
        navCompare.setOnClickListener { setMainTab("compare") }
        navHistory.setOnClickListener { setMainTab("history") }
        navSettings.setOnClickListener { setMainTab("settings") }

        requestRuntimePermissions()
        startStepService()
        renderCurrentScreen()
    }

    // Обработка горизонтальных свайпов для перелистывания дней / недель / месяцев
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (mainTab == "home") {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    swipeDownX = ev.x
                    swipeDownY = ev.y
                }
                MotionEvent.ACTION_UP -> {
                    val dx = ev.x - swipeDownX
                    val dy = ev.y - swipeDownY
                    if (abs(dx) > dp(45) && abs(dx) > abs(dy) * 1.25f) {
                        if (dx > 0) {
                            // Свайп вправо -> следующий день (если сегодня — вправо не свайпается)
                            navigatePeriod(forward = true)
                        } else {
                            // Свайп влево -> вчера и прошлые дни
                            navigatePeriod(forward = false)
                        }
                        return true
                    }
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun navigatePeriod(forward: Boolean) {
        val today = LocalDate.now()
        var changed = false
        when (homeSubTab) {
            "day" -> {
                if (forward) {
                    if (selectedDate.isBefore(today)) {
                        selectedDate = selectedDate.plusDays(1)
                        changed = true
                    }
                } else {
                    selectedDate = selectedDate.minusDays(1)
                    changed = true
                }
            }
            "week" -> {
                if (forward) {
                    if (selectedWeekStart.plusWeeks(1) <= StepUtils.mondayOf(today)) {
                        selectedWeekStart = selectedWeekStart.plusWeeks(1)
                        changed = true
                    }
                } else {
                    selectedWeekStart = selectedWeekStart.minusWeeks(1)
                    changed = true
                }
            }
            "month" -> {
                val nowYm = YearMonth.now()
                if (forward) {
                    if (selectedMonth.isBefore(nowYm)) {
                        selectedMonth = selectedMonth.plusMonths(1)
                        changed = true
                    }
                } else {
                    selectedMonth = selectedMonth.minusMonths(1)
                    changed = true
                }
            }
        }
        if (changed) {
            renderCurrentScreen(slideDir = if (forward) 1 else -1)
        }
    }

    override fun onResume() {
        super.onResume()
        ContextCompat.registerReceiver(
            this,
            stepReceiver,
            IntentFilter(StepCounterService.ACTION_STEPS_UPDATED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        renderCurrentScreen()
    }

    override fun onPause() {
        super.onPause()
        try { unregisterReceiver(stepReceiver) } catch (_: Exception) {}
    }

    private fun requestRuntimePermissions() {
        val toRequest = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED
        ) {
            toRequest.add(Manifest.permission.ACTIVITY_RECOGNITION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            toRequest.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (toRequest.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, toRequest.toTypedArray(), 101)
        }
    }

    private fun startStepService() {
        try {
            ContextCompat.startForegroundService(this, Intent(this, StepCounterService::class.java))
        } catch (_: Exception) {}
    }

    private fun setMainTab(tab: String) {
        mainTab = tab
        periodSwitcher.visibility = if (tab == "home") View.VISIBLE else View.GONE
        val active = Color.parseColor("#38E8FF")
        val inactive = Color.parseColor("#94A3B8")
        navHome.setTextColor(if (tab == "home") active else inactive)
        navCompare.setTextColor(if (tab == "compare") active else inactive)
        navHistory.setTextColor(if (tab == "history") active else inactive)
        navSettings.setTextColor(if (tab == "settings") active else inactive)
        renderCurrentScreen(animateFade = true)
    }

    private fun setHomeSubTab(sub: String) {
        homeSubTab = sub
        fun styleSub(tv: TextView, selected: Boolean) {
            tv.setBackgroundResource(if (selected) R.drawable.bg_pill_selected else 0)
            tv.setTextColor(if (selected) Color.parseColor("#060B14") else Color.parseColor("#94A3B8"))
        }
        styleSub(subTabDay, sub == "day")
        styleSub(subTabWeek, sub == "week")
        styleSub(subTabMonth, sub == "month")
        renderCurrentScreen(animateFade = true)
    }

    private fun renderCurrentScreen(slideDir: Int = 0, animateFade: Boolean = false) {
        contentContainer.removeAllViews()
        when (mainTab) {
            "home" -> when (homeSubTab) {
                "day" -> renderDayView()
                "week" -> renderWeekView()
                "month" -> renderMonthView()
            }
            "compare" -> renderCompareView()
            "history" -> renderHistoryView()
            "settings" -> renderSettingsView()
        }
        if (slideDir != 0) {
            contentContainer.translationX = (slideDir * dp(36)).toFloat()
            contentContainer.alpha = 0.25f
            contentContainer.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(220L)
                .start()
        } else if (animateFade) {
            contentContainer.alpha = 0.35f
            contentContainer.animate()
                .alpha(1f)
                .setDuration(200L)
                .start()
        }
    }

    private fun renderDayView() {
        val dateKey = StepUtils.formatKey(selectedDate)
        val steps = db.getStepsForDate(dateKey)
        val goal = prefs.dailyGoal
        val streaks = db.calculateStreaks(goal)
        val today = LocalDate.now()

        contentContainer.addView(buildDateNavigator(
            title = "${StepUtils.formatHumanDate(dateKey)} ▾",
            subtitle = "$dateKey • нажми для выбора даты",
            canNext = selectedDate.isBefore(today),
            onPrev = { selectedDate = selectedDate.minusDays(1); renderCurrentScreen(slideDir = -1) },
            onNext = { if (selectedDate.isBefore(today)) { selectedDate = selectedDate.plusDays(1); renderCurrentScreen(slideDir = 1) } },
            onTitleClick = { showDatePickerDialog() }
        ))

        val ring = CircularProgressView(this).apply {
            this.goal = goal
            this.steps = steps
            layoutParams = LinearLayout.LayoutParams(dp(242), dp(242)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(4)
                bottomMargin = dp(10)
            }
            // Нажатие на кольцо прогресса открывает красивое окно изменения шагов за выбранный день
            setOnClickListener { showEditStepsDialog(selectedDate) }
        }
        contentContainer.addView(ring)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(14)
            }
        }
        row.addView(buildMetricCard("🔥 Серия", "${streaks.currentStreak} дн.", "", "#FFFFFF").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(6) }
        })
        row.addView(buildMetricCard("📍 Дистанция", StepUtils.formatDistance(steps), "пройдено за день", "#38E8FF").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(6) }
        })
        contentContainer.addView(row)

        val weekCard = createCard().apply { orientation = LinearLayout.VERTICAL }
        weekCard.addView(makeText("Эта неделя (Пн – Вс)", 13f, "#E2E8F0", true))
        val strip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
            }
        }
        val monday = StepUtils.mondayOf(selectedDate)
        for (i in 0..6) {
            val d = monday.plusDays(i.toLong())
            val k = StepUtils.formatKey(d)
            val s = db.getStepsForDate(k)
            val isSel = d == selectedDate
            val isFuture = d.isAfter(today)
            val met = s >= goal

            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(2), dp(8), dp(2), dp(8))
                if (isSel) setBackgroundResource(R.drawable.bg_day_selected)
                alpha = if (isFuture) 0.35f else 1f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(2)
                    marginEnd = dp(2)
                }
                if (!isFuture) setOnClickListener { selectedDate = d; renderCurrentScreen() }
            }
            cell.addView(makeText(StepUtils.DAYS_SHORT[i], 11f, if (isSel) "#38E8FF" else "#94A3B8", true).apply {
                gravity = Gravity.CENTER
            })
            val dotColor = when {
                met -> "#34D399"
                s > 0 -> "#00D2FF"
                else -> "#334155"
            }
            cell.addView(makeText("●", 10f, dotColor, false).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, dp(4))
            })
            cell.addView(makeText(StepUtils.formatCompact(s.toLong()), 10f, if (isSel) "#FFFFFF" else "#94A3B8", true).apply {
                gravity = Gravity.CENTER
            })
            strip.addView(cell)
        }
        weekCard.addView(strip)
        contentContainer.addView(weekCard)
    }

    private fun renderWeekView() {
        val goal = prefs.dailyGoal
        val today = LocalDate.now()
        val end = selectedWeekStart.plusDays(6)
        val canNext = selectedWeekStart.plusWeeks(1) <= StepUtils.mondayOf(today)
        val streaks = db.calculateStreaks(goal)

        contentContainer.addView(buildDateNavigator(
            title = "${selectedWeekStart.dayOfMonth}–${end.dayOfMonth} ${StepUtils.MONTHS_RU[end.monthValue - 1]} ${end.year} ▾",
            subtitle = "Свайпай или нажми на дату",
            canNext = canNext,
            onPrev = { selectedWeekStart = selectedWeekStart.minusWeeks(1); renderCurrentScreen(slideDir = -1) },
            onNext = { if (canNext) { selectedWeekStart = selectedWeekStart.plusWeeks(1); renderCurrentScreen(slideDir = 1) } },
            onTitleClick = { showDatePickerDialog() }
        ))

        val vals = mutableListOf<Int>()
        var sum = 0L
        var todayIdx = -1
        for (i in 0..6) {
            val d = selectedWeekStart.plusDays(i.toLong())
            if (d == today) todayIdx = i
            val v = db.getStepsForDate(StepUtils.formatKey(d))
            vals.add(v)
            sum += v
        }
        val avg = (sum / 7).toInt()

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
            addView(makeText(StepUtils.formatNumber(sum), 34f, "#FFFFFF", true).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(this@MainActivity).apply {
                text = "Ø ${StepUtils.formatNumber(avg)}"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#38E8FF"))
                setBackgroundResource(R.drawable.bg_avg_pill)
                setPadding(dp(14), dp(7), dp(14), dp(7))
            })
        }
        contentContainer.addView(headerRow)

        val chartCard = createCard().apply { orientation = LinearLayout.VERTICAL }
        val chart = StepsBarChartView(this).apply {
            this.values = vals
            this.goal = goal
            this.todayIndex = todayIdx
            this.onDayClick = { idx ->
                val clicked = selectedWeekStart.plusDays(idx.toLong())
                if (!clicked.isAfter(today)) {
                    selectedDate = clicked
                    setHomeSubTab("day")
                }
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(240))
        }
        chartCard.addView(chart)
        contentContainer.addView(chartCard)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        row.addView(buildMetricCard("🔥 Серия", "${streaks.currentStreak} дн.", "", "#FFFFFF").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(6) }
        })
        row.addView(buildMetricCard("📍 Дистанция", StepUtils.formatDistance(sum.toInt()), "за всю неделю", "#38E8FF").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(6) }
        })
        contentContainer.addView(row)
    }

    private fun renderMonthView() {
        val goal = prefs.dailyGoal
        val today = LocalDate.now()
        val nowYm = YearMonth.now()
        val canNext = selectedMonth.isBefore(nowYm)
        val streaks = db.calculateStreaks(goal)
        val daysInMonth = selectedMonth.lengthOfMonth()

        contentContainer.addView(buildDateNavigator(
            title = "${StepUtils.MONTHS_RU[selectedMonth.monthValue - 1]} ${selectedMonth.year} ▾",
            subtitle = "Нажми на кружок дня или свайпни",
            canNext = canNext,
            onPrev = { selectedMonth = selectedMonth.minusMonths(1); renderCurrentScreen(slideDir = -1) },
            onNext = { if (canNext) { selectedMonth = selectedMonth.plusMonths(1); renderCurrentScreen(slideDir = 1) } },
            onTitleClick = { showDatePickerDialog() }
        ))

        var sum = 0L
        var activeDays = 0
        for (d in 1..daysInMonth) {
            val s = db.getStepsForDate(StepUtils.formatKey(selectedMonth.atDay(d)))
            if (s > 0) activeDays++
            sum += s
        }
        val avg = if (activeDays > 0) (sum / activeDays).toInt() else 0

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
            addView(makeText(StepUtils.formatNumber(sum), 34f, "#FFFFFF", true).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(this@MainActivity).apply {
                text = "Ø ${StepUtils.formatNumber(avg)}"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#38E8FF"))
                setBackgroundResource(R.drawable.bg_avg_pill)
                setPadding(dp(14), dp(7), dp(14), dp(7))
            })
        }
        contentContainer.addView(headerRow)

        val calCard = createCard().apply { orientation = LinearLayout.VERTICAL }

        val daysHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        listOf("П", "В", "С", "Ч", "П", "С", "В").forEach { letter ->
            daysHeader.addView(makeText(letter, 12f, "#94A3B8", true).apply {
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
        calCard.addView(daysHeader)

        val grid = GridLayout(this).apply { columnCount = 7 }
        val offset = selectedMonth.atDay(1).dayOfWeek.value - 1
        val totalCells = ((offset + daysInMonth + 6) / 7) * 7

        for (cellIdx in 0 until totalCells) {
            val dayNum = cellIdx - offset + 1
            val circleView = MonthDayCircleView(this).apply {
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = GridLayout.LayoutParams.WRAP_CONTENT
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                }
            }

            if (dayNum < 1 || dayNum > daysInMonth) {
                circleView.isPlaceholderDot = true
            } else {
                val dateObj = selectedMonth.atDay(dayNum)
                val s = db.getStepsForDate(StepUtils.formatKey(dateObj))
                circleView.dayNumber = dayNum
                circleView.progressRatio = (s.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
                circleView.goalMet = s >= goal
                circleView.isToday = dateObj == today
                circleView.setOnClickListener {
                    if (!dateObj.isAfter(today)) {
                        selectedDate = dateObj
                        setHomeSubTab("day")
                    }
                }
            }
            grid.addView(circleView)
        }
        calCard.addView(grid)
        contentContainer.addView(calCard)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        row.addView(buildMetricCard("🔥 Серия", "${streaks.currentStreak} дн.", "", "#FFFFFF").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(6) }
        })
        row.addView(buildMetricCard("📍 Дистанция", StepUtils.formatDistance(sum.toInt()), "за весь месяц", "#38E8FF").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(6) }
        })
        contentContainer.addView(row)
    }

    private fun renderCompareView() {
        val today = LocalDate.now()
        val curMon = StepUtils.mondayOf(today)
        val prevMon = curMon.minusWeeks(1)
        val curWeek = db.getSumInRange(curMon, curMon.plusDays(6))
        val prevWeek = db.getSumInRange(prevMon, prevMon.plusDays(6))

        contentContainer.addView(buildComparisonCard(
            title = "Эта неделя vs Прошлая неделя",
            labelA = "Эта неделя",
            valA = curWeek,
            labelB = "Прошлая неделя",
            valB = prevWeek,
            unitText = "прошлой недели"
        ))

        val curYm = YearMonth.now()
        val prevYm = curYm.minusMonths(1)
        val curMonth = db.getSumInRange(curYm.atDay(1), curYm.atEndOfMonth())
        val prevMonth = db.getSumInRange(prevYm.atDay(1), prevYm.atEndOfMonth())

        contentContainer.addView(buildComparisonCard(
            title = "Этот месяц vs Прошлый месяц",
            labelA = StepUtils.MONTHS_RU[curYm.monthValue - 1],
            valA = curMonth,
            labelB = StepUtils.MONTHS_RU[prevYm.monthValue - 1],
            valB = prevMonth,
            unitText = "прошлого месяца"
        ))

        val rec = db.getAllTimeRecords()
        val recCard = createCard().apply {
            orientation = LinearLayout.VERTICAL
            addView(makeText("Рекорды за всё время", 15f, "#FFFFFF", true))
            val row = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(10)
                }
            }
            row.addView(buildMiniStat(
                "🏆 Максимум за день",
                "${StepUtils.formatNumber(rec.maxVal)}\n${rec.maxDate?.let { StepUtils.formatHumanDate(it) } ?: "—"}",
                "#34D399"
            ))
            row.addView(buildMiniStat(
                "📉 Минимум за день",
                "${StepUtils.formatNumber(rec.minVal)}\n${rec.minDate?.let { StepUtils.formatHumanDate(it) } ?: "—"}",
                "#E2E8F0"
            ))
            addView(row)
        }
        contentContainer.addView(recCard)
    }

    private fun buildComparisonCard(
        title: String,
        labelA: String,
        valA: Long,
        labelB: String,
        valB: Long,
        unitText: String
    ): LinearLayout {
        val diff = valA - valB
        val pct = if (valB > 0) ((diff * 100) / valB).toInt() else 100
        val up = diff >= 0
        val maxV = maxOf(valA, valB, 1L)

        return createCard().apply {
            orientation = LinearLayout.VERTICAL
            addView(makeText(title, 15f, "#FFFFFF", true))
            addView(makeText("$labelA: ${StepUtils.formatNumber(valA)}", 13f, "#38E8FF", true).apply { setPadding(0, dp(10), 0, dp(4)) })
            addView(ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = ((valA * 100) / maxV).toInt().coerceAtLeast(3)
                progressDrawable = ContextCompat.getDrawable(this@MainActivity, R.drawable.widget_progress_drawable)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(9))
            })
            addView(makeText("$labelB: ${StepUtils.formatNumber(valB)}", 13f, "#94A3B8", false).apply { setPadding(0, dp(10), 0, dp(4)) })
            addView(ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = ((valB * 100) / maxV).toInt().coerceAtLeast(3)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(8))
            })
            val sign = if (up) "+" else ""
            val arrow = if (up) "▲" else "▼"
            val word = if (up) "больше" else "меньше"
            val color = if (up) "#34D399" else "#FB7185"
            addView(makeText("$arrow $sign${StepUtils.formatNumber(diff)} шагов ($sign$pct%) $word $unitText", 12f, color, true).apply {
                setPadding(0, dp(12), 0, 0)
            })
        }
    }

    private fun renderHistoryView() {
        val goal = prefs.dailyGoal
        val rec = db.getAllTimeRecords()
        val streaks = db.calculateStreaks(goal)

        val summary = createCard().apply {
            orientation = LinearLayout.HORIZONTAL
            addView(buildMiniStat("Всего шагов", StepUtils.formatCompact(rec.totalSteps), "#FFFFFF"))
            addView(buildMiniStat("Целей выполнено", "${streaks.totalGoalsMet}", "#34D399"))
            addView(buildMiniStat("Лучшая серия", "${streaks.bestStreak} дн.", "#38E8FF"))
        }
        contentContainer.addView(summary)

        val years = listOf("all") + db.getAvailableYears()
        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        years.forEach { y ->
            val selected = historyYearFilter == y
            val chip = TextView(this).apply {
                text = if (y == "all") "Все годы" else y
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (selected) Color.parseColor("#060B14") else Color.parseColor("#CBD5E1"))
                setBackgroundResource(if (selected) R.drawable.bg_pill_selected else R.drawable.bg_card_dark)
                setPadding(dp(14), dp(7), dp(14), dp(7))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(8)
                }
                setOnClickListener { historyYearFilter = y; renderCurrentScreen() }
            }
            chipRow.addView(chip)
        }
        contentContainer.addView(chipRow)

        val history = db.getAllHistory().filterKeys { historyYearFilter == "all" || it.startsWith(historyYearFilter) }
        if (history.isEmpty()) {
            contentContainer.addView(createCard().apply {
                addView(makeText("История пока пуста — пройди первые шаги!", 13f, "#94A3B8", false))
            })
            return
        }

        history.forEach { (dateKey, steps) ->
            val met = steps >= goal
            val pct = ((steps.toFloat() / goal.toFloat()) * 100).toInt().coerceIn(0, 100)
            val card = createCard(emerald = met).apply {
                orientation = LinearLayout.VERTICAL
                setOnClickListener {
                    selectedDate = StepUtils.parseDate(dateKey)
                    setMainTab("home")
                    setHomeSubTab("day")
                }
            }
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            top.addView(makeText(StepUtils.formatHumanDate(dateKey), 13f, "#FFFFFF", true).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            val rightText = "${if (met) "✓ " else ""}${StepUtils.formatNumber(steps)} / ${StepUtils.formatNumber(goal)}"
            top.addView(makeText(rightText, 13f, if (met) "#34D399" else "#38E8FF", true))
            card.addView(top)

            card.addView(makeText("${StepUtils.formatDistance(steps)} · $pct%", 11f, "#94A3B8", false).apply {
                setPadding(0, dp(4), 0, 0)
            })
            contentContainer.addView(card)
        }
    }

    private fun renderSettingsView() {
        val goalCard = createCard().apply { orientation = LinearLayout.VERTICAL }
        goalCard.addView(makeText("🎯 Ежедневная цель шагов: ${StepUtils.formatNumber(prefs.dailyGoal)}", 15f, "#FFFFFF", true))

        val presetsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
                bottomMargin = dp(10)
            }
        }
        listOf(5000, 10000, 15000, 20000).forEach { preset ->
            val isSel = prefs.dailyGoal == preset
            val btn = TextView(this).apply {
                text = StepUtils.formatCompact(preset.toLong())
                gravity = Gravity.CENTER
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (isSel) Color.parseColor("#060B14") else Color.parseColor("#CBD5E1"))
                setBackgroundResource(if (isSel) R.drawable.bg_pill_selected else R.drawable.bg_card_dark)
                setPadding(0, dp(10), 0, dp(10))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
                setOnClickListener {
                    prefs.dailyGoal = preset
                    refreshService()
                    Toast.makeText(this@MainActivity, "Цель: ${StepUtils.formatNumber(preset)}", Toast.LENGTH_SHORT).show()
                    renderCurrentScreen()
                }
            }
            presetsRow.addView(btn)
        }
        goalCard.addView(presetsRow)

        goalCard.addView(TextView(this).apply {
            text = "Ввести свою цель"
            gravity = Gravity.CENTER
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_button_cyan)
            setPadding(0, dp(11), 0, dp(11))
            setOnClickListener { showGoalDialog() }
        })
        contentContainer.addView(goalCard)

        val lockCard = createCard().apply { orientation = LinearLayout.VERTICAL }
        lockCard.addView(makeText("🔒 Экран блокировки и виджет", 15f, "#FFFFFF", true))
        val toggleBtn = TextView(this).apply {
            text = if (prefs.showLockNotification) "✓ Шаги на экране блокировки: ВКЛ" else "✕ Шаги на экране блокировки: ВЫКЛ"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (prefs.showLockNotification) Color.parseColor("#34D399") else Color.parseColor("#94A3B8"))
            setPadding(0, dp(10), 0, dp(8))
            setOnClickListener {
                prefs.showLockNotification = !prefs.showLockNotification
                refreshService()
                renderCurrentScreen()
            }
        }
        lockCard.addView(toggleBtn)
        lockCard.addView(makeText("💡 Если на экране блокировки не видно виджет (Xiaomi / HyperOS): нажми кнопку ниже и включи «Экран блокировки».", 12f, "#94A3B8", false).apply {
            setPadding(0, 0, 0, dp(10))
        })
        lockCard.addView(TextView(this).apply {
            text = "🔔 Настроить показ на экране блокировки"
            gravity = Gravity.CENTER
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#38E8FF"))
            setBackgroundResource(R.drawable.bg_button_ghost)
            setPadding(0, dp(11), 0, dp(11))
            setOnClickListener {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                }
                startActivity(intent)
            }
        })
        lockCard.addView(makeText("🧩 Виджет на рабочий стол: зажми пустое место на экране → «Виджеты» → BlueSteps Шагомер.", 11.5f, "#64748B", false).apply {
            setPadding(0, dp(10), 0, 0)
        })
        contentContainer.addView(lockCard)

        val bgCard = createCard().apply { orientation = LinearLayout.VERTICAL }
        bgCard.addView(makeText("⚡ Стабильная работа в фоне", 15f, "#FFFFFF", true))
        bgCard.addView(makeText("Чтобы система не закрывала шагомер, отключи ограничения батареи для BlueSteps.", 12f, "#94A3B8", false).apply {
            setPadding(0, dp(6), 0, dp(12))
        })
        bgCard.addView(TextView(this).apply {
            text = "Открыть настройки приложения"
            gravity = Gravity.CENTER
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#38E8FF"))
            setBackgroundResource(R.drawable.bg_card_dark)
            setPadding(0, dp(11), 0, dp(11))
            setOnClickListener {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
                startActivity(intent)
            }
        })
        contentContainer.addView(bgCard)
    }

    // ==================== КРАСИВЫЕ НЕОНОВЫЕ ДИАЛОГИ ====================

    private fun createNeonDialog(content: View): Dialog {
        return Dialog(this).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setLayout((resources.displayMetrics.widthPixels * 0.90f).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun showGoalDialog() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_dialog_neon)
            setPadding(dp(22), dp(22), dp(22), dp(20))
        }
        root.addView(makeText("🎯 Ежедневная цель", 18f, "#FFFFFF", true))
        root.addView(makeText("Выбери готовый вариант или введи своё число", 12f, "#94A3B8", false).apply {
            setPadding(0, dp(4), 0, dp(14))
        })

        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(prefs.dailyGoal.toString())
            setSelection(text.length)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_input_neon)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        val chipsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }
        listOf(5000, 10000, 15000, 20000).forEach { preset ->
            chipsRow.addView(TextView(this).apply {
                text = StepUtils.formatCompact(preset.toLong())
                gravity = Gravity.CENTER
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#38E8FF"))
                setBackgroundResource(R.drawable.bg_button_ghost)
                setPadding(0, dp(9), 0, dp(9))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
                setOnClickListener {
                    input.setText(preset.toString())
                    input.setSelection(input.text.length)
                }
            })
        }
        root.addView(chipsRow)
        root.addView(input)

        val dialog = createNeonDialog(root)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(18)
            }
        }
        btnRow.addView(TextView(this).apply {
            text = "Отмена"
            gravity = Gravity.CENTER
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
            setBackgroundResource(R.drawable.bg_button_ghost)
            setPadding(0, dp(13), 0, dp(13))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
            setOnClickListener { dialog.dismiss() }
        })
        btnRow.addView(TextView(this).apply {
            text = "Применить"
            gravity = Gravity.CENTER
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_button_cyan)
            setPadding(0, dp(13), 0, dp(13))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply { marginStart = dp(4) }
            setOnClickListener {
                val v = input.text.toString().toIntOrNull()
                if (v != null && v in 500..100000) {
                    prefs.dailyGoal = v
                    refreshService()
                    dialog.dismiss()
                    renderCurrentScreen()
                } else {
                    Toast.makeText(this@MainActivity, "Введи число от 500 до 100 000", Toast.LENGTH_SHORT).show()
                }
            }
        })
        root.addView(btnRow)
        dialog.show()
    }

    private fun showEditStepsDialog(date: LocalDate) {
        val dateKey = StepUtils.formatKey(date)
        val currentSteps = db.getStepsForDate(dateKey)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_dialog_neon)
            setPadding(dp(22), dp(22), dp(22), dp(20))
        }
        root.addView(makeText("👟 Изменить шаги", 18f, "#FFFFFF", true))
        root.addView(makeText("${StepUtils.formatHumanDate(dateKey)} ($dateKey)", 12f, "#38E8FF", false).apply {
            setPadding(0, dp(4), 0, dp(14))
        })

        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(currentSteps.toString())
            setSelection(text.length)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_input_neon)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        // Быстрое добавление шагов
        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }
        listOf(500, 1000, 2500, 5000).forEach { addVal ->
            quickRow.addView(TextView(this).apply {
                text = "+${StepUtils.formatCompact(addVal.toLong())}"
                gravity = Gravity.CENTER
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#34D399"))
                setBackgroundResource(R.drawable.bg_button_ghost)
                setPadding(0, dp(9), 0, dp(9))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
                setOnClickListener {
                    val cur = input.text.toString().toIntOrNull() ?: 0
                    val next = (cur + addVal).coerceAtMost(200000)
                    input.setText(next.toString())
                    input.setSelection(input.text.length)
                }
            })
        }
        root.addView(quickRow)
        root.addView(input)

        val dialog = createNeonDialog(root)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(18)
            }
        }
        btnRow.addView(TextView(this).apply {
            text = "Отмена"
            gravity = Gravity.CENTER
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
            setBackgroundResource(R.drawable.bg_button_ghost)
            setPadding(0, dp(13), 0, dp(13))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
            setOnClickListener { dialog.dismiss() }
        })
        btnRow.addView(TextView(this).apply {
            text = "Применить"
            gravity = Gravity.CENTER
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_button_cyan)
            setPadding(0, dp(13), 0, dp(13))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply { marginStart = dp(4) }
            setOnClickListener {
                val v = input.text.toString().toIntOrNull()
                if (v != null && v in 0..200000) {
                    db.setStepsForDate(dateKey, v)
                    refreshService()
                    dialog.dismiss()
                    renderCurrentScreen()
                } else {
                    Toast.makeText(this@MainActivity, "Введи число от 0 до 200 000", Toast.LENGTH_SHORT).show()
                }
            }
        })
        root.addView(btnRow)
        dialog.show()
    }

    private fun showDatePickerDialog() {
        val today = LocalDate.now()
        val initial = when (homeSubTab) {
            "week" -> selectedWeekStart
            "month" -> selectedMonth.atDay(1)
            else -> selectedDate
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_dialog_neon)
            setPadding(dp(20), dp(22), dp(20), dp(20))
        }
        root.addView(makeText("📅 Выбрать дату и год", 18f, "#FFFFFF", true))
        root.addView(makeText("Выбери день, месяц и год для просмотра статистики", 12f, "#94A3B8", false).apply {
            setPadding(0, dp(4), 0, dp(14))
        })

        fun stylePicker(p: NumberPicker) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                p.textColor = Color.WHITE
            }
        }

        val yearPicker = NumberPicker(this).apply {
            minValue = 2020
            maxValue = today.year
            value = initial.year.coerceIn(2020, today.year)
            wrapSelectorWheel = false
            stylePicker(this)
        }
        val monthPicker = NumberPicker(this).apply {
            minValue = 1
            maxValue = 12
            displayedValues = arrayOf("Янв", "Фев", "Мар", "Апр", "Май", "Июн", "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек")
            value = initial.monthValue
            stylePicker(this)
        }
        val dayPicker = NumberPicker(this).apply {
            minValue = 1
            maxValue = YearMonth.of(yearPicker.value, monthPicker.value).lengthOfMonth()
            value = initial.dayOfMonth.coerceAtMost(maxValue)
            stylePicker(this)
        }

        val updateMaxDay = {
            val maxD = YearMonth.of(yearPicker.value, monthPicker.value).lengthOfMonth()
            dayPicker.maxValue = maxD
            if (dayPicker.value > maxD) dayPicker.value = maxD
        }
        yearPicker.setOnValueChangedListener { _, _, _ -> updateMaxDay() }
        monthPicker.setOnValueChangedListener { _, _, _ -> updateMaxDay() }

        val pickersRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_input_neon)
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        pickersRow.addView(dayPicker, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        pickersRow.addView(monthPicker, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f))
        pickersRow.addView(yearPicker, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f))
        root.addView(pickersRow)

        val dialog = createNeonDialog(root)

        // Кнопка быстрого возврата на сегодня
        root.addView(TextView(this).apply {
            text = "Вернуться на сегодня (${StepUtils.formatKey(today)})"
            gravity = Gravity.CENTER
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#38E8FF"))
            setPadding(0, dp(12), 0, dp(4))
            setOnClickListener {
                selectedDate = today
                selectedWeekStart = StepUtils.mondayOf(today)
                selectedMonth = YearMonth.from(today)
                dialog.dismiss()
                renderCurrentScreen(animateFade = true)
            }
        })

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            }
        }
        btnRow.addView(TextView(this).apply {
            text = "Отмена"
            gravity = Gravity.CENTER
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
            setBackgroundResource(R.drawable.bg_button_ghost)
            setPadding(0, dp(13), 0, dp(13))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
            setOnClickListener { dialog.dismiss() }
        })
        btnRow.addView(TextView(this).apply {
            text = "Применить"
            gravity = Gravity.CENTER
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_button_cyan)
            setPadding(0, dp(13), 0, dp(13))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply { marginStart = dp(4) }
            setOnClickListener {
                var picked = LocalDate.of(yearPicker.value, monthPicker.value, dayPicker.value)
                if (picked.isAfter(today)) {
                    picked = today
                    Toast.makeText(this@MainActivity, "Будущие даты недоступны — открыто Сегодня", Toast.LENGTH_SHORT).show()
                }
                selectedDate = picked
                selectedWeekStart = StepUtils.mondayOf(picked)
                selectedMonth = YearMonth.from(picked)
                dialog.dismiss()
                renderCurrentScreen(animateFade = true)
            }
        })
        root.addView(btnRow)
        dialog.show()
    }

    private fun refreshService() {
        startService(Intent(this, StepCounterService::class.java).setAction(StepCounterService.ACTION_REFRESH))
        StepWidgetProvider.updateAllWidgets(this)
    }

    private fun buildDateNavigator(
        title: String,
        subtitle: String,
        canNext: Boolean,
        onPrev: () -> Unit,
        onNext: () -> Unit,
        onTitleClick: (() -> Unit)? = null
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
            addView(TextView(this@MainActivity).apply {
                text = "‹"
                textSize = 22f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setBackgroundResource(R.drawable.bg_card_dark)
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
                setOnClickListener { onPrev() }
            })
            val center = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(4), dp(8), dp(4))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addView(makeText(title, 15f, "#FFFFFF", true).apply { gravity = Gravity.CENTER })
                addView(makeText(subtitle, 11f, "#94A3B8", false).apply { gravity = Gravity.CENTER })
                if (onTitleClick != null) setOnClickListener { onTitleClick() }
            }
            addView(center)
            addView(TextView(this@MainActivity).apply {
                text = "›"
                textSize = 22f
                gravity = Gravity.CENTER
                setTextColor(if (canNext) Color.WHITE else Color.parseColor("#475569"))
                setBackgroundResource(R.drawable.bg_card_dark)
                alpha = if (canNext) 1f else 0.4f
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
                if (canNext) setOnClickListener { onNext() }
            })
        }
    }

    private fun buildMetricCard(title: String, bigVal: String, sub: String, valColor: String): LinearLayout {
        return createCard(bottomMarginDp = 0).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(makeText(title, 12f, "#94A3B8", true))
            addView(makeText(bigVal, 24f, valColor, true).apply { setPadding(0, dp(4), 0, if (sub.isNotEmpty()) dp(2) else 0) })
            if (sub.isNotEmpty()) {
                addView(makeText(sub, 11f, "#64748B", false))
            }
        }
    }

    private fun makeText(txt: String, sizeSp: Float, colorHex: String, bold: Boolean): TextView {
        return TextView(this).apply {
            text = txt
            textSize = sizeSp
            setTextColor(Color.parseColor(colorHex))
            if (bold) setTypeface(null, Typeface.BOLD)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
