package com.bluesteps.pedometer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlin.math.sqrt

class StepCounterService : Service(), SensorEventListener {

    companion object {
        const val ACTION_STEPS_UPDATED = "com.bluesteps.pedometer.STEPS_UPDATED"
        const val ACTION_REFRESH = "com.bluesteps.pedometer.REFRESH_NOTIFICATION"
        private const val CHANNEL_ID = "bluesteps_lock_channel_v2"
        private const val NOTIF_ID = 1001
    }

    private lateinit var sensorManager: SensorManager
    private lateinit var db: StepDatabaseHelper
    private lateinit var prefs: PrefsManager
    private var usingAccelerometer = false
    private var lastAccelPeakTime = 0L
    private var gravityFiltered = 9.81f

    override fun onCreate() {
        super.onCreate()
        db = StepDatabaseHelper(this)
        prefs = PrefsManager(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        createNotificationChannel()
        startForegroundSafe()
        registerStepSensor()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        updateNotificationAndWidget()
        return START_STICKY
    }

    private fun startForegroundSafe() {
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        } catch (_: Exception) {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun registerStepSensor() {
        val stepCounter = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (stepCounter != null) {
            usingAccelerometer = false
            sensorManager.registerListener(this, stepCounter, SensorManager.SENSOR_DELAY_NORMAL)
        } else {
            val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            if (accel != null) {
                usingAccelerometer = true
                sensorManager.registerListener(this, accel, SensorManager.SENSOR_DELAY_GAME)
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!usingAccelerometer && event.sensor.type == Sensor.TYPE_STEP_COUNTER) {
            val totalSinceBoot = event.values[0]
            val today = StepUtils.todayKey()
            val lastTotal = prefs.lastSensorTotal

            if (lastTotal < 0f || totalSinceBoot < lastTotal) {
                prefs.lastSensorTotal = totalSinceBoot
                prefs.lastSensorDate = today
                return
            }

            val delta = (totalSinceBoot - lastTotal).toInt()
            if (delta > 0) {
                prefs.lastSensorTotal = totalSinceBoot
                prefs.lastSensorDate = today
                db.addStepsForToday(delta)
                updateNotificationAndWidget()
                sendBroadcast(Intent(ACTION_STEPS_UPDATED).setPackage(packageName))
            }
        } else if (usingAccelerometer && event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            val mag = sqrt(
                event.values[0] * event.values[0] +
                    event.values[1] * event.values[1] +
                    event.values[2] * event.values[2]
            )
            gravityFiltered = 0.85f * gravityFiltered + 0.15f * mag
            val linear = mag - gravityFiltered
            val now = System.currentTimeMillis()
            if (linear > 2.3f && now - lastAccelPeakTime > 330L) {
                lastAccelPeakTime = now
                db.addStepsForToday(1)
                updateNotificationAndWidget()
                sendBroadcast(Intent(ACTION_STEPS_UPDATED).setPackage(packageName))
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        // IMPORTANCE_DEFAULT без звука и вибрации — чтобы MIUI / HyperOS и Android 13+ гарантированно показывали виджет на экране блокировки
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Шагомер на экране блокировки",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Показывает количество шагов и дистанцию на экране блокировки"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val steps = db.getStepsForDate(StepUtils.todayKey())
        val goal = prefs.dailyGoal
        val pct = ((steps.toFloat() / goal.toFloat()) * 100).toInt().coerceIn(0, 100)
        val dist = StepUtils.formatDistance(steps)
        val streaks = db.calculateStreaks(goal)
        val met = steps >= goal

        val collapsedViews = android.widget.RemoteViews(packageName, R.layout.notification_steps_collapsed).apply {
            setTextViewText(R.id.notifSteps, StepUtils.formatNumber(steps))
            setTextViewText(R.id.notifGoal, "/ ${StepUtils.formatNumber(goal)} шагов")
            setTextViewText(R.id.notifBadge, if (met) "✓ Цель" else "$pct%")
            setTextColor(R.id.notifBadge, android.graphics.Color.parseColor(if (met) "#34D399" else "#38E8FF"))
            setProgressBar(R.id.notifProgress, 100, pct, false)
            setTextViewText(R.id.notifMeta, "📍 $dist  •  🔥 Серия: ${streaks.currentStreak} дн.")
        }

        val expandedViews = android.widget.RemoteViews(packageName, R.layout.notification_steps_expanded).apply {
            setTextViewText(R.id.notifStreakBig, "🔥 ${streaks.currentStreak} дн.")
            setTextViewText(R.id.notifStepsBig, StepUtils.formatNumber(steps))
            setTextViewText(R.id.notifGoalBig, "из ${StepUtils.formatNumber(goal)} шагов")
            setTextViewText(R.id.notifPercentBig, if (met) "✓ $pct%" else "$pct%")
            setTextColor(R.id.notifPercentBig, android.graphics.Color.parseColor(if (met) "#34D399" else "#38E8FF"))
            setProgressBar(R.id.notifProgressBig, 100, pct, false)
            setTextViewText(R.id.notifDistanceBig, "📍 Дистанция: $dist")
            setTextViewText(R.id.notifStatusBig, if (met) "✓ Цель выполнена" else "Осталось: ${StepUtils.formatNumber((goal - steps).coerceAtLeast(0))}")
            setTextColor(R.id.notifStatusBig, android.graphics.Color.parseColor(if (met) "#34D399" else "#94A3B8"))
        }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val visibility = if (prefs.showLockNotification) {
            NotificationCompat.VISIBILITY_PUBLIC
        } else {
            NotificationCompat.VISIBILITY_SECRET
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_steps_notif)
            .setColor(android.graphics.Color.parseColor("#00D2FF"))
            .setContentTitle("${StepUtils.formatNumber(steps)} из ${StepUtils.formatNumber(goal)} шагов")
            .setContentText("📍 $dist  •  🔥 Серия: ${streaks.currentStreak} дн.")
            .setCustomContentView(collapsedViews)
            .setCustomBigContentView(expandedViews)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setSilent(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(visibility)
            .setContentIntent(openIntent)
            .build()
    }

    private fun updateNotificationAndWidget() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIF_ID, buildNotification())
        StepWidgetProvider.updateAllWidgets(this)
    }

    override fun onDestroy() {
        sensorManager.unregisterListener(this)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
