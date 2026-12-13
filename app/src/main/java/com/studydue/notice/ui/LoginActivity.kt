package com.studydue.notice.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import com.studydue.notice.data.SessionStore
import com.studydue.notice.databinding.ActivityLoginBinding
import com.studydue.notice.network.ChaoxingClient

class LoginActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLoginBinding
    private lateinit var sessionStore: SessionStore

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemBarInsets.apply(binding.root)
        sessionStore = SessionStore(this)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { finish() }

        sessionStore.restoreToWebView()
        binding.webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportZoom(true)
        }
        binding.webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                binding.loginProgress.visibility = View.VISIBLE
                binding.loginUrl.text = url.orEmpty()
                binding.loginStatus.text = "正在连接学习通…"
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                binding.loginProgress.visibility = View.GONE
                binding.loginUrl.text = url.orEmpty()
                updateLoginStatus()
            }
        }
        binding.webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                binding.loginProgress.progress = newProgress
                binding.loginProgress.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
            }
        }
        binding.loginButton.setOnClickListener { finishLogin() }
        onBackPressedDispatcher.addCallback(this) {
            if (binding.webView.canGoBack()) {
                binding.webView.goBack()
            } else {
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
            }
        }
        if (savedInstanceState == null) binding.webView.loadUrl(ChaoxingClient.URL_BASE)
        else binding.webView.restoreState(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        binding.webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    private fun captureCookies(): Boolean {
        val manager = android.webkit.CookieManager.getInstance()
        val headers = SessionStore.HOSTS.associateWith { host -> manager.getCookie("https://$host/").orEmpty() }
        sessionStore.saveWebCookieHeaders(headers)
        return sessionStore.hasSession
    }

    private fun updateLoginStatus() {
        binding.loginStatus.text = if (captureCookies()) {
            "已检测到登录状态，可以开始同步"
        } else {
            "请在官方页面完成登录，学校统一身份认证也可使用"
        }
    }

    private fun finishLogin() {
        if (!captureCookies()) {
            Toast.makeText(this, "还没有读取到登录态，请先完成登录", Toast.LENGTH_LONG).show()
            return
        }
        sessionStore.restoreToWebView()
        setResult(RESULT_OK)
        finish()
    }

    override fun onDestroy() {
        binding.webView.stopLoading()
        super.onDestroy()
    }
}
