package com.studydue.notice.ui

import android.Manifest
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.studydue.notice.R
import com.studydue.notice.data.SessionStore
import com.studydue.notice.data.TaskItem
import com.studydue.notice.data.TaskKind
import com.studydue.notice.data.TaskLayoutMode
import com.studydue.notice.data.TaskOrganizer
import com.studydue.notice.data.TaskStore
import com.studydue.notice.databinding.ActivityMainBinding
import com.studydue.notice.network.AuthException
import com.studydue.notice.network.SyncRepository
import com.studydue.notice.update.UpdateCheckCoordinator
import com.studydue.notice.util.DeadlineText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var store: TaskStore
    private lateinit var sessionStore: SessionStore
    private lateinit var adapter: TaskAdapter
    private var filter: TaskKind? = null
    private var syncing = false

    private val loginLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) performSync()
    }
    private val notificationLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        runOnUiThread { refresh() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemBarInsets.apply(binding.root)
        store = TaskStore(this)
        sessionStore = SessionStore(this)
        setSupportActionBar(binding.toolbar)

        adapter = TaskAdapter(::showTaskDetails, ::completeTask)
        binding.taskList.layoutManager = LinearLayoutManager(this)
        binding.taskList.adapter = adapter
        binding.syncButton.setOnClickListener { performSync() }
        binding.emptyLogin.setOnClickListener { openLogin() }
        binding.addButton.setOnClickListener { AddTaskDialog.show(this) }
        binding.modeGroup.check(
            if (store.layoutMode == TaskLayoutMode.COURSE) R.id.mode_course else R.id.mode_timeline
        )
        binding.modeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val mode = if (checkedId == R.id.mode_course) TaskLayoutMode.COURSE else TaskLayoutMode.TIMELINE
            if (store.layoutMode != mode) store.layoutMode = mode
            refresh()
        }
        binding.filterGroup.setOnCheckedStateChangeListener { _, checked ->
            filter = when (checked.firstOrNull()) {
                R.id.filter_homework -> TaskKind.HOMEWORK
                R.id.filter_exam -> TaskKind.EXAM
                R.id.filter_manual -> TaskKind.MANUAL
                else -> null
            }
            refresh()
        }
        store.registerListener(preferenceListener)
        requestNotificationPermissionIfNeeded()
        if (savedInstanceState == null) {
            lifecycleScope.launch {
                runCatching { UpdateCheckCoordinator.check(this@MainActivity, showNotification = true) }
            }
        }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroy() {
        store.unregisterListener(preferenceListener)
        super.onDestroy()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.action_login -> { openLogin(); true }
        R.id.action_courses -> { startActivity(Intent(this, CourseSyncActivity::class.java)); true }
        R.id.action_settings -> { startActivity(Intent(this, SettingsActivity::class.java)); true }
        R.id.action_help -> { showHelp(); true }
        R.id.action_logout -> { confirmLogout(); true }
        else -> super.onOptionsItemSelected(item)
    }

    private fun refresh() {
        if (!::binding.isInitialized) return
        val now = System.currentTimeMillis()
        val tasks = store.active(now)
        val rows = TaskOrganizer.organize(tasks, filter, store.layoutMode)
        val shownCount = tasks.count { filter == null || TaskOrganizer.majorKind(it) == filter }
        adapter.submitList(rows)
        binding.summaryCount.text = tasks.size.toString()
        val next = tasks.filter { it.deadline != null && it.deadline >= now }.minByOrNull { it.deadline!! }
        binding.nextTitle.text = next?.title ?: if (tasks.isEmpty()) "先同步，看看最近要交什么" else "近期没有定时截止事项"
        binding.nextCourse.text = next?.course ?: "学习通作业与考试统一提醒"
        binding.nextDeadline.text = next?.let { DeadlineText.relativeSummary(it.deadline, now) } ?: "保持从容"
        binding.nextDeadline.visibility = if (next == null) View.GONE else View.VISIBLE
        binding.taskList.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE
        binding.emptyGroup.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        binding.emptyTitle.text = if (tasks.isEmpty()) "还没有待办" else "这个分类暂无待办"
        binding.emptyMessage.text = if (!sessionStore.hasSession) {
            "在学习通官方网页内登录，即可汇总作业和考试截止时间"
        } else if (tasks.isEmpty()) {
            "点击同步获取学习通待办，也可以手动添加"
        } else if (shownCount == 0) {
            "切换到其他分类看看"
        } else {
            "当前视图暂无可显示事项"
        }
        binding.emptyLogin.visibility = if (!sessionStore.hasSession) View.VISIBLE else View.GONE
        val time = if (store.lastSync == 0L) "尚未同步" else
            "上次同步 ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(store.lastSync))}"
        binding.syncStatus.text = if (syncing) "正在安全同步…" else "$time · ${store.lastMessage}"
        binding.syncButton.isEnabled = !syncing
        binding.syncProgress.visibility = if (syncing) View.VISIBLE else View.GONE
    }

    private fun performSync() {
        if (syncing) return
        if (!sessionStore.hasSession) {
            openLogin()
            return
        }
        syncing = true
        refresh()
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    SyncRepository(this@MainActivity).sync { progress ->
                        runOnUiThread {
                            if (syncing && ::binding.isInitialized) binding.syncStatus.text = progress
                        }
                    }
                }
                store.applySync(result)
                val success = result.examsSucceeded || result.successfulSources.isNotEmpty()
                val message = "已同步 ${result.tasks.size} 项待办" +
                    if (result.failures.isEmpty()) "" else " · ${result.failures.size} 条提示"
                store.recordSync(success, message)
                if (result.failures.isNotEmpty()) {
                    MaterialAlertDialogBuilder(this@MainActivity)
                        .setTitle("同步完成，部分内容需注意")
                        .setMessage(result.failures.take(8).joinToString("\n\n"))
                        .setPositiveButton("知道了", null)
                        .show()
                } else {
                    Snackbar.make(binding.root, message, Snackbar.LENGTH_SHORT).show()
                }
            } catch (error: AuthException) {
                store.recordSync(false, "登录态已失效")
                Snackbar.make(binding.root, "登录态已失效，请重新登录", Snackbar.LENGTH_LONG).show()
                openLogin()
            } catch (error: Exception) {
                store.recordSync(false, error.message?.take(90) ?: "同步失败")
                Snackbar.make(binding.root, error.message ?: "同步失败，请稍后重试", Snackbar.LENGTH_LONG).show()
            } finally {
                syncing = false
                refresh()
            }
        }
    }

    private fun showTaskDetails(task: TaskItem) {
        val kind = when (task.kind) {
            TaskKind.HOMEWORK -> "作业"
            TaskKind.EXAM -> "考试"
            TaskKind.MANUAL -> "个人待办"
            TaskKind.SCHEDULE -> "日程"
        }
        val message = buildString {
            append("${task.course}\n$kind · ${task.status.ifEmpty { "待完成" }}\n")
            append(DeadlineText.format(task.deadline, System.currentTimeMillis()))
            if (task.details.isNotBlank()) append("\n\n${task.details}")
            if (task.sourceKey != "manual") append("\n\n本应用仅提供截止提醒，请前往学习通官方应用或网页处理。")
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(task.title)
            .setMessage(message)
            .setPositiveButton("知道了", null)
        if (task.kind == TaskKind.SCHEDULE && task.sourceKey == "manual") {
            dialog.setNeutralButton("编辑") { _, _ -> AddTaskDialog.show(this, task) }
        }
        if (task.sourceKey == "manual" || task.kind == TaskKind.MANUAL) {
            dialog.setNegativeButton("删除") { _, _ -> store.remove(task.id) }
        }
        dialog.show()
    }

    private fun completeTask(task: TaskItem) {
        store.setCompleted(task.id, true)
        Snackbar.make(binding.root, "已完成“${task.title}”", Snackbar.LENGTH_LONG)
            .setAction("撤销") { store.setCompleted(task.id, false) }
            .show()
    }

    private fun openLogin() {
        loginLauncher.launch(Intent(this, LoginActivity::class.java))
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun showHelp() {
        MaterialAlertDialogBuilder(this)
            .setTitle("使用与隐私")
            .setMessage(
                "1. 点“登录学习通”，在官方网页内完成登录，再回到本页同步。\n\n" +
                    "2. “按课程”按作业、考试和课程分组；“按时间”直接按截止时间排列。\n\n" +
                    "3. 长按手机桌面空白处，添加横向紧凑的“学业提醒”小组件。\n\n" +
                    "4. 默认每 6 小时同步，截止前 24 小时、2 小时和截止时提醒。可在设置中调整。\n\n" +
                    "5. 只读取课程、作业和考试，不代答、不提交，也不提供作答入口。密码不经过本应用；登录 Cookie 由系统密钥库加密，仅保存在本机。\n\n" +
                    "学习通页面变化可能导致同步失败，重要截止时间请以学习通为准。"
            )
            .setPositiveButton("知道了", null)
            .show()
    }

    private fun confirmLogout() {
        MaterialAlertDialogBuilder(this)
            .setTitle("退出学习通登录？")
            .setMessage("将清除本机登录 Cookie，已同步的待办会保留。")
            .setNegativeButton("取消", null)
            .setPositiveButton("退出") { _, _ ->
                sessionStore.clear()
                store.recordSync(false, "已退出学习通登录")
                refresh()
            }
            .show()
    }
}
