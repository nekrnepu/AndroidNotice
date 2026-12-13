package com.studydue.notice.ui

import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import com.studydue.notice.databinding.ActivityUpdateBinding
import com.studydue.notice.update.AppUpdate
import com.studydue.notice.update.UpdateDownloadManager
import com.studydue.notice.update.UpdateStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class UpdateActivity : AppCompatActivity() {
    private lateinit var binding: ActivityUpdateBinding
    private lateinit var store: UpdateStore
    private var update: AppUpdate? = null
    private var monitoring = false
    private var installing = false

    private val installPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (packageManager.canRequestPackageInstalls()) verifyAndInstall()
        else Snackbar.make(binding.root, "需要允许安装未知应用才能更新", Snackbar.LENGTH_LONG).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityUpdateBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemBarInsets.apply(binding.root)
        store = UpdateStore(this)
        update = store.pendingUpdate
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { finish() }

        val current = update
        if (current == null) {
            binding.updateVersion.text = "暂无更新详情"
            binding.updateNotes.text = "请返回设置重新检查更新。"
            binding.downloadButton.isEnabled = false
            binding.releaseButton.isEnabled = false
            return
        }
        binding.updateVersion.text = "学业提醒 ${current.versionName}"
        binding.updateNotes.text = current.releaseNotes.joinToString("\n") { "• $it" }
            .ifEmpty { "本次更新未提供详细说明。" }
        binding.downloadButton.setOnClickListener { handlePrimaryAction(current) }
        binding.releaseButton.setOnClickListener {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(current.releaseUrl))) }
        }
        if (intent?.action == ACTION_INSTALL) verifyAndInstall()
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized && update != null) refreshDownloadState(update!!)
    }

    private fun handlePrimaryAction(update: AppUpdate) {
        val state = if (store.downloadVersion == update.versionCode) {
            UpdateDownloadManager.state(this, store.downloadId)
        } else null
        if (state?.status == DownloadManager.STATUS_SUCCESSFUL) verifyAndInstall()
        else startDownload(update)
    }

    private fun startDownload(update: AppUpdate) {
        runCatching { UpdateDownloadManager.start(this, update) }
            .onSuccess {
                binding.downloadStatus.text = "正在通过系统下载器下载…"
                monitorDownload(update)
            }
            .onFailure {
                Snackbar.make(binding.root, "无法启动下载，请检查系统下载器", Snackbar.LENGTH_LONG).show()
            }
    }

    private fun monitorDownload(update: AppUpdate) {
        if (monitoring) return
        monitoring = true
        lifecycleScope.launch {
            while (isActive) {
                val state = UpdateDownloadManager.state(this@UpdateActivity, store.downloadId)
                val terminal = state == null || state.status == DownloadManager.STATUS_SUCCESSFUL ||
                    state.status == DownloadManager.STATUS_FAILED
                refreshDownloadState(update)
                if (terminal) break
                delay(700)
            }
            monitoring = false
        }
    }

    private fun refreshDownloadState(update: AppUpdate) {
        val state = if (store.downloadVersion == update.versionCode) {
            UpdateDownloadManager.state(this, store.downloadId)
        } else null
        when (state?.status) {
            DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PENDING, DownloadManager.STATUS_PAUSED -> {
                val progress = if (state.total > 0) (state.downloaded * 100 / state.total).toInt() else 0
                binding.downloadProgress.visibility = View.VISIBLE
                binding.downloadProgress.isIndeterminate = state.total <= 0
                if (state.total > 0) binding.downloadProgress.progress = progress
                binding.downloadStatus.text = if (state.total > 0) "正在下载：$progress%" else "正在等待或下载…"
                binding.downloadButton.text = "下载中"
                binding.downloadButton.isEnabled = false
                monitorDownload(update)
            }
            DownloadManager.STATUS_SUCCESSFUL -> {
                binding.downloadProgress.visibility = View.VISIBLE
                binding.downloadProgress.isIndeterminate = false
                binding.downloadProgress.progress = 100
                binding.downloadStatus.text = "下载完成，安装前将校验 APK 完整性"
                binding.downloadButton.text = "安装更新"
                binding.downloadButton.isEnabled = true
            }
            DownloadManager.STATUS_FAILED -> {
                store.clearDownload()
                binding.downloadProgress.visibility = View.GONE
                binding.downloadStatus.text = "下载失败，请检查网络或代理后重试"
                binding.downloadButton.text = "重新下载"
                binding.downloadButton.isEnabled = true
            }
            else -> {
                binding.downloadProgress.visibility = View.GONE
                binding.downloadStatus.text = "下载约需数 MB，完成后需要系统安装确认"
                binding.downloadButton.text = "下载更新"
                binding.downloadButton.isEnabled = true
            }
        }
    }

    private fun verifyAndInstall() {
        val current = update ?: return
        if (installing) return
        if (!packageManager.canRequestPackageInstalls()) {
            installPermissionLauncher.launch(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
            )
            return
        }
        installing = true
        binding.downloadButton.isEnabled = false
        binding.downloadStatus.text = "正在校验安装包…"
        lifecycleScope.launch {
            val valid = withContext(Dispatchers.IO) {
                UpdateDownloadManager.hasValidChecksum(this@UpdateActivity, current)
            }
            if (!valid) {
                UpdateDownloadManager.downloadedFile(this@UpdateActivity, current).delete()
                store.clearDownload()
                installing = false
                refreshDownloadState(current)
                Snackbar.make(binding.root, "安装包校验失败，已删除，请重新下载", Snackbar.LENGTH_LONG).show()
                return@launch
            }
            runCatching { startActivity(UpdateDownloadManager.installIntent(this@UpdateActivity, current)) }
                .onFailure {
                    Snackbar.make(binding.root, "无法打开系统安装器", Snackbar.LENGTH_LONG).show()
                }
            installing = false
            binding.downloadButton.isEnabled = true
        }
    }

    companion object {
        const val ACTION_INSTALL = "com.studydue.notice.action.INSTALL_UPDATE"
    }
}
