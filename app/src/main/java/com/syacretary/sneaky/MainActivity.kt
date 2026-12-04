package com.syacretary.sneaky

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.syacretary.sneaky.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private enum class ThemeMode(val prefValue: String, val label: String) {
        SYSTEM("system", "System"),
        AMOLED("amoled", "AMOLED"),
        LIGHT("light", "Light");

        companion object {
            fun fromPref(value: String?): ThemeMode =
                entries.firstOrNull { it.prefValue == value } ?: SYSTEM
        }
    }

    private lateinit var binding: ActivityMainBinding
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var barsHidden = false
    private var currentThemeMode = ThemeMode.SYSTEM

    private val prefs by lazy { getSharedPreferences("sneaky_prefs", Context.MODE_PRIVATE) }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Service runs regardless; notification is optional UI */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        currentThemeMode = ThemeMode.fromPref(prefs.getString("theme_mode", ThemeMode.SYSTEM.prefValue))

        setupSystemBarsAndInsets()
        setupWebView()
        setupControls()
        setupBackNavigation()
        applyTheme()
        startKeepAliveService()
        requestBackgroundPermissions()

        if (savedInstanceState == null) {
            loadStartPage()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (currentThemeMode == ThemeMode.SYSTEM) {
            applyTheme()
        }
    }

    private fun isAmoledResolved(): Boolean = when (currentThemeMode) {
        ThemeMode.AMOLED -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> {
            val nightMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            nightMask == Configuration.UI_MODE_NIGHT_YES
        }
    }

    private fun applyTheme() {
        val amoled = isAmoledResolved()
        val bg = if (amoled) Color.BLACK else Color.WHITE
        val accent = if (amoled) Color.WHITE else Color.BLACK
        val pillFill = Color.parseColor(if (amoled) "#121212" else "#F2F2F5")
        val pillStroke = Color.parseColor(if (amoled) "#262626" else "#E0E0E6")
        val divider = Color.parseColor(if (amoled) "#1A1A1A" else "#E8E8EE")
        val hint = Color.parseColor(if (amoled) "#888888" else "#777777")

        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !amoled
        controller.isAppearanceLightNavigationBars = !amoled

        binding.rootContainer.setBackgroundColor(bg)
        binding.topBar.setBackgroundColor(bg)
        binding.bottomBar.setBackgroundColor(bg)
        binding.webContainer.setBackgroundColor(bg)
        binding.topDivider.setBackgroundColor(divider)
        binding.bottomDivider.setBackgroundColor(divider)

        val density = resources.displayMetrics.density
        val pillDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 20f * density
            setColor(pillFill)
            setStroke((1f * density).toInt(), pillStroke)
        }
        binding.urlPill.background = pillDrawable

        val restoreDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(pillFill)
            setStroke((1f * density).toInt(), pillStroke)
        }
        binding.btnRestoreBars.background = restoreDrawable

        binding.urlInput.setTextColor(accent)
        binding.urlInput.setHintTextColor(hint)
        binding.progressBar.progressTintList = ColorStateList.valueOf(accent)

        val accentTint = ColorStateList.valueOf(accent)
        binding.btnClearUrl.imageTintList = accentTint
        binding.btnReload.imageTintList = accentTint
        binding.btnBack.imageTintList = accentTint
        binding.btnForward.imageTintList = accentTint
        binding.btnHome.imageTintList = accentTint
        binding.btnTheme.imageTintList = accentTint
        binding.btnToggleBars.imageTintList = accentTint
        binding.btnRestoreBars.imageTintList = accentTint

        updateNavButtons()

        if (binding.ghostWebView.url?.startsWith("https://sneaky.local") == true) {
            loadStartPage()
        }
    }

    private fun cycleTheme() {
        currentThemeMode = when (currentThemeMode) {
            ThemeMode.SYSTEM -> ThemeMode.AMOLED
            ThemeMode.AMOLED -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.SYSTEM
        }
        prefs.edit().putString("theme_mode", currentThemeMode.prefValue).apply()
        applyTheme()

        val resolvedNote = if (currentThemeMode == ThemeMode.SYSTEM) {
            if (isAmoledResolved()) " (AMOLED)" else " (Light)"
        } else ""
        Toast.makeText(this, "Theme: ${currentThemeMode.label}$resolvedNote", Toast.LENGTH_SHORT).show()
    }

    private fun setupSystemBarsAndInsets() {
        WindowCompat.setDecorFitsSystemWindows(window, false)

        ViewCompat.setOnApplyWindowInsetsListener(binding.rootContainer) { view, windowInsets ->
            val bars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomInset = maxOf(bars.bottom, ime.bottom)

            view.updatePadding(
                left = bars.left,
                top = bars.top,
                right = bars.right,
                bottom = bottomInset
            )
            windowInsets
        }
        ViewCompat.requestApplyInsets(binding.rootContainer)
    }

    private fun loadStartPage() {
        val amoled = isAmoledResolved()
        val bgHex = if (amoled) "#000000" else "#ffffff"
        val fgHex = if (amoled) "#ffffff" else "#000000"
        val mutedHex = if (amoled) "#888888" else "#666666"
        val cardHex = if (amoled) "#0d0d0d" else "#f5f5f7"
        val borderHex = if (amoled) "#222222" else "#e2e2e8"

        val html = """
            <!DOCTYPE html>
            <html>
            <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0">
            <style>
                body {
                    margin: 0; padding: 36px 20px;
                    background: $bgHex; color: $fgHex;
                    font-family: -apple-system, BlinkMacSystemFont, sans-serif;
                    display: flex; flex-direction: column; align-items: center;
                }
                .badge {
                    border: 1px solid $borderHex; background: $cardHex;
                    color: $fgHex; border-radius: 999px;
                    padding: 6px 14px; font-size: 11px; font-weight: 700;
                    letter-spacing: 0.1em; margin-top: 28px;
                }
                h1 { font-size: 26px; margin: 16px 0 6px; font-weight: 700; letter-spacing: -0.02em; }
                p { color: $mutedHex; font-size: 13px; margin: 0 0 24px; text-align: center; }
                .card {
                    width: 100%; max-width: 420px;
                    background: $cardHex; border: 1px solid $borderHex;
                    border-radius: 16px; padding: 8px 16px; box-sizing: border-box;
                }
                .row {
                    display: flex; justify-content: space-between;
                    padding: 12px 0; border-bottom: 1px solid $borderHex;
                    font-size: 13px;
                }
                .row:last-child { border-bottom: none; }
                .label { color: $mutedHex; }
                .val { color: $fgHex; font-weight: 600; }
            </style>
            </head>
            <body>
                <img src="file:///android_res/drawable/ic_sneaky_mark.png" alt="Sneaky" style="width:56px;height:56px;margin-top:20px;border-radius:14px;" />
                <div class="badge" style="margin-top:16px;">GHOST MODE ACTIVE</div>
                <h1>Sneaky</h1>
                <p>Fokus &amp; fullscreen persisten dengan identitas Android Chrome.</p>
                <div class="card">
                    <div class="row"><span class="label">Focus &amp; Visibility Lock</span><span class="val">ON</span></div>
                    <div class="row"><span class="label">Virtual Fullscreen</span><span class="val">ON</span></div>
                    <div class="row"><span class="label">Clipboard &amp; Key Stealth</span><span class="val">ON</span></div>
                    <div class="row"><span class="label">Background Keep-Alive</span><span class="val">ON</span></div>
                    <div class="row"><span class="label">Identity</span><span class="val">Android Chrome</span></div>
                </div>
            </body>
            </html>
        """.trimIndent()
        binding.urlInput.setText("")
        binding.ghostWebView.setBackgroundColor(Color.parseColor(bgHex))
        binding.ghostWebView.loadDataWithBaseURL("https://sneaky.local/", html, "text/html", "UTF-8", null)
    }

    private fun setupWebView() {
        val webView = binding.ghostWebView

        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                webView.injectFallbackScripts()
                if (!url.isNullOrBlank() && url != "about:blank" && !url.startsWith("https://sneaky.local")) {
                    binding.urlInput.setText(url)
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                updateNavButtons()
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val scheme = request.url.scheme?.lowercase() ?: return false
                return scheme != "http" && scheme != "https" && scheme != "about"
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                binding.progressBar.apply {
                    progress = newProgress
                    visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                }
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                val mediaResources = request.resources.filter {
                    it == PermissionRequest.RESOURCE_AUDIO_CAPTURE ||
                        it == PermissionRequest.RESOURCE_VIDEO_CAPTURE
                }.toTypedArray()

                if (mediaResources.isEmpty()) {
                    request.deny()
                    return
                }

                runOnUiThread {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Izinkan kamera dan mikrofon?")
                        .setMessage("Situs ini meminta akses kamera atau mikrofon.")
                        .setNegativeButton("Tolak") { _, _ -> request.deny() }
                        .setPositiveButton("Izinkan") { _, _ -> request.grant(mediaResources) }
                        .setOnCancelListener { request.deny() }
                        .show()
                }
            }

            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (customView != null) {
                    callback.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                binding.webContainer.addView(view)
            }

            override fun onHideCustomView() {
                customView?.let { binding.webContainer.removeView(it) }
                customView = null
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
            }
        }
    }

    private fun setupControls() {
        binding.urlInput.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                loadEnteredUrl(v.text.toString())
                true
            } else {
                false
            }
        }

        binding.urlInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                binding.btnClearUrl.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.btnClearUrl.setOnClickListener {
            binding.urlInput.setText("")
            binding.urlInput.requestFocus()
        }

        binding.btnBack.setOnClickListener {
            if (binding.ghostWebView.canGoBack()) {
                binding.ghostWebView.goBack()
            }
        }

        binding.btnForward.setOnClickListener {
            if (binding.ghostWebView.canGoForward()) {
                binding.ghostWebView.goForward()
            }
        }

        binding.btnReload.setOnClickListener {
            binding.ghostWebView.reload()
        }

        binding.btnHome.setOnClickListener {
            loadStartPage()
        }

        binding.btnTheme.setOnClickListener {
            cycleTheme()
        }

        binding.btnToggleBars.setOnClickListener { setBarsHidden(true) }
        binding.btnRestoreBars.setOnClickListener { setBarsHidden(false) }
    }

    private fun setBarsHidden(hidden: Boolean) {
        barsHidden = hidden
        val visibility = if (hidden) View.GONE else View.VISIBLE
        binding.topBar.visibility = visibility
        binding.topDivider.visibility = visibility
        binding.bottomDivider.visibility = visibility
        binding.bottomBar.visibility = visibility
        binding.btnRestoreBars.visibility = if (hidden) View.VISIBLE else View.GONE
    }

    private fun loadEnteredUrl(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        val target = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${Uri.encode(trimmed)}"
        }
        binding.ghostWebView.loadUrl(target)
        binding.urlInput.clearFocus()
        binding.ghostWebView.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(binding.urlInput.windowToken, 0)
    }

    private fun updateNavButtons() {
        binding.btnBack.alpha = if (binding.ghostWebView.canGoBack()) 1.0f else 0.3f
        binding.btnForward.alpha = if (binding.ghostWebView.canGoForward()) 1.0f else 0.3f
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (customView != null) {
                    customViewCallback?.onCustomViewHidden()
                } else if (barsHidden) {
                    setBarsHidden(false)
                } else if (binding.ghostWebView.canGoBack()) {
                    binding.ghostWebView.goBack()
                } else {
                    moveTaskToBack(true)
                }
            }
        })
    }

    private fun startKeepAliveService() {
        val intent = Intent(this, GhostKeepAliveService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }

    @SuppressLint("BatteryLife")
    private fun requestBackgroundPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            runCatching { startActivity(intent) }
        }
    }

    override fun onPause() {
        super.onPause()
        // Intentionally do NOT call ghostWebView.onPause() or pauseTimers()
        // so background web-app sessions stay active and focused.
    }

    override fun onDestroy() {
        stopService(Intent(this, GhostKeepAliveService::class.java))
        binding.ghostWebView.destroy()
        super.onDestroy()
    }
}
