package com.studydue.notice.ui

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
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
        binding.notificationSoundButton.setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, ReminderScheduler.CHANNEL_ID)
            )
        }
        binding.batteryButton.setOnClickListener {
            runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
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
}
