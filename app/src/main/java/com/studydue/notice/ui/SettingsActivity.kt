package com.studydue.notice.ui

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import com.studydue.notice.R
import com.studydue.notice.data.TaskStore
import com.studydue.notice.databinding.ActivitySettingsBinding
import com.studydue.notice.notifications.ReminderScheduler
import com.studydue.notice.update.UpdateCheckCoordinator
import com.studydue.notice.work.SyncScheduler
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsBinding
    private lateinit var store: TaskStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemBarInsets.apply(binding.root)
        store = TaskStore(this)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.notificationSwitch.isChecked = store.notificationsEnabled
        binding.intervalGroup.check(when (store.syncHours) {
            3 -> R.id.interval_three
            12 -> R.id.interval_twelve
            else -> R.id.interval_six
        })
        binding.notificationSwitch.setOnCheckedChangeListener { _, enabled ->
            store.notificationsEnabled = enabled
            ReminderScheduler.rescheduleAll(this)
        }
        binding.intervalGroup.setOnCheckedChangeListener { _, checked ->
            store.syncHours = when (checked) {
                R.id.interval_three -> 3
                R.id.interval_twelve -> 12
                else -> 6
            }
            SyncScheduler.schedule(this)
        }
        binding.updateButton.setOnClickListener { checkForUpdate() }
        binding.exactAlarmButton.setOnClickListener {
            if (!ReminderScheduler.canScheduleExact(this) && Build.VERSION.SDK_INT >= 31) {
                runCatching {
                    startActivity(
                        Intent(
                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
            } else {
                ReminderScheduler.rescheduleAll(this)
                Snackbar.make(binding.root, "已重新安排全部截止提醒", Snackbar.LENGTH_SHORT).show()
            }
        }
        binding.notificationSoundButton.setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, ReminderScheduler.CHANNEL_ID)
            )
        }
        binding.testNotificationButton.setOnClickListener { sendTestNotification() }
        binding.batteryButton.setOnClickListener {
            runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
        refreshExactAlarmState()
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) {
            refreshExactAlarmState()
            ReminderScheduler.rescheduleAll(this)
        }
    }

    private fun refreshExactAlarmState() {
        val granted = ReminderScheduler.canScheduleExact(this)
        binding.exactAlarmStatus.text = if (granted) {
            "精准提醒已开启，截止通知可按设定时间触发"
        } else {
            "未开启精准提醒，系统可能延迟截止通知"
        }
        binding.exactAlarmButton.text = if (granted) "重新安排全部提醒" else "开启精准提醒"
    }

    private fun sendTestNotification() {
        val manager = NotificationManagerCompat.from(this)
        if (!manager.areNotificationsEnabled()) {
            Snackbar.make(binding.root, "系统通知未允许，请先开启应用通知权限", Snackbar.LENGTH_LONG).show()
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
            return
        }
        val notification = NotificationCompat.Builder(this, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("截止提醒测试")
            .setContentText("如果看到这条通知，说明系统通知渠道可用；定时触发还依赖精准提醒权限。")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "如果看到这条通知，说明系统通知渠道可用；定时触发还依赖精准提醒权限。"
                )
            )
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            .setAutoCancel(true)
            .build()
        val delivered = runCatching {
            manager.notify(TEST_NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
        Snackbar.make(
            binding.root,
            if (delivered) "已提交测试通知；未看到时请检查通知声音与系统设置" else "测试通知发送失败，请检查系统权限",
            Snackbar.LENGTH_LONG
        ).show()
    }

    private fun checkForUpdate() {
        binding.updateButton.isEnabled = false
        binding.updateStatus.text = "正在连接 GitHub 检查更新…"
        lifecycleScope.launch {
            try {
                val update = UpdateCheckCoordinator.check(this@SettingsActivity, showNotification = false)
                if (update == null) {
                    binding.updateStatus.text = "当前已是最新版本"
                } else {
                    binding.updateStatus.text = "发现 ${update.versionName}"
                    startActivity(Intent(this@SettingsActivity, UpdateActivity::class.java))
                }
            } catch (error: Exception) {
                binding.updateStatus.text = error.message ?: "检查失败，请检查网络或代理"
            } finally {
                binding.updateButton.isEnabled = true
            }
        }
    }

    companion object {
        private const val TEST_NOTIFICATION_ID = 2147483000
    }
}
