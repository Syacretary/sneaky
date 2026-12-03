package com.syacretary.sneaky;

import android.annotation.SuppressLint;
import android.Manifest;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.*;
import android.widget.*;
import androidx.webkit.ScriptHandler;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Collections;

public final class MainActivity extends android.app.Activity {
    private static final String PREFS_NAME = "sneaky_prefs";
    private static final String KEY_SHIELD = "shield_enabled";
    private static final String KEY_CHROME = "chrome_visible";
    private static final String KEY_DESKTOP = "desktop_mode";
    private static final String KEY_DARK_THEME = "dark_theme";
    private static final String KEY_LAST_URL = "last_url";
    private static final String SESSION_FILE = "session_state.bin";
    private static final String DEFAULT_HOME_URL = "https://example.com";
    private static final String DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36";

    private FrameLayout rootFrame;
    private WebView web;
    private EditText address;
    private LinearLayout addressBox;
    private Button menuBtn;
    private Button goBtn;
    private Button clearAddress;
    private Button backBtn;
    private Button forwardBtn;
    private Button reloadBtn;
    private Button closeDrawerBtn;
    private BentoTile shareTile;
    private BentoTile copyTile;
    private BentoTile themeTile;
    private BentoTile chromeTile;
    private BentoTile desktopTile;
    private BentoTile keepTile;
    private BentoTile shieldTile;
    private BentoTile resetTile;
    private ProgressBar progressBar;
    private TextView status;
    private View drawerScrim;
    private ScrollView sidePanel;
    private ImageView brandIcon;
    private TextView headingText;
    private TextView captionText;
    private TextView localHintText;
    private LinearLayout chrome;
    private Button revealChrome;

    private boolean chromeVisible = true;
    private boolean shieldEnabled = true;
    private boolean desktopMode = false;
    private boolean darkTheme = true;
    private boolean keepAliveEnabled = false;
    private boolean pageFullscreen = false;
    private boolean pageLoading = false;
    private String defaultUserAgent;
    private ScriptHandler shieldScriptHandler;
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;

    /* Runs before documents that support WebView's document-start injection.
       It deliberately reports a stable fullscreen/visibility state; it does not
       spoof identity, IP address, or permissions. */
    private static final String SESSION_SHIELD = """
        (() => {
          const fixed = (target, name, value) => { try { Object.defineProperty(target, name,
            { configurable: true, get: () => value }); } catch (_) {} };
          const computed = (target, name, getter) => { try { Object.defineProperty(target, name,
            { configurable: true, get: getter }); } catch (_) {} };
          fixed(Document.prototype, 'hidden', false);
          fixed(Document.prototype, 'visibilityState', 'visible');
          fixed(Document.prototype, 'webkitHidden', false);
          fixed(Document.prototype, 'webkitVisibilityState', 'visible');
          computed(Document.prototype, 'fullscreenElement', () => document.documentElement || document.body || null);
          computed(Document.prototype, 'webkitFullscreenElement', () => document.documentElement || document.body || null);
          computed(Document.prototype, 'mozFullScreenElement', () => document.documentElement || document.body || null);
          computed(Document.prototype, 'msFullscreenElement', () => document.documentElement || document.body || null);
          fixed(Document.prototype, 'fullscreenEnabled', true);
          fixed(Document.prototype, 'webkitFullscreenEnabled', true);
          fixed(Document.prototype, 'fullscreen', true);
          fixed(Document.prototype, 'webkitIsFullScreen', true);
          fixed(Document.prototype, 'onvisibilitychange', null);
          fixed(Document.prototype, 'onfullscreenchange', null);
          fixed(Document.prototype, 'onwebkitfullscreenchange', null);
          fixed(window, 'innerHeight', window.screen.height);
          fixed(window, 'innerWidth', window.screen.width);
          fixed(window, 'outerHeight', window.screen.height);
          fixed(window, 'outerWidth', window.screen.width);
          fixed(Screen.prototype, 'availHeight', window.screen.height);
          fixed(Screen.prototype, 'availWidth', window.screen.width);
          fixed(window, 'onblur', null); fixed(window, 'onfocus', null);
          fixed(window, 'onpagehide', null); fixed(window, 'onpageshow', null);
          fixed(window, 'hasFocus', () => true);
          fixed(document, 'hasFocus', () => true);
          const nativeMatchMedia = window.matchMedia.bind(window);
          window.matchMedia = query => {
            const result = nativeMatchMedia(query);
            if (!/display-mode\\s*:\\s*fullscreen/i.test(query)) return result;
            return new Proxy(result, { get: (target, key) => key === 'matches' ? true :
              typeof target[key] === 'function' ? target[key].bind(target) : target[key] });
          };
          if (window.visualViewport) {
            fixed(window.visualViewport, 'height', window.screen.height);
            fixed(window.visualViewport, 'width', window.screen.width);
            fixed(window.visualViewport, 'offsetTop', 0); fixed(window.visualViewport, 'offsetLeft', 0);
          }
          const suppressed = new Set(['visibilitychange', 'webkitvisibilitychange',
            'blur', 'focus', 'pagehide', 'pageshow', 'freeze', 'resume']);
          const originalAdd = EventTarget.prototype.addEventListener;
          EventTarget.prototype.addEventListener = function(type, listener, options) {
            if (suppressed.has(type) && (this === document || this === window)) return;
            return originalAdd.call(this, type, listener, options);
          };
          // Page scripts commonly update their UI only in a fullscreen-change
          // listener. Dispatch after page listeners have been registered.
          const announceFullscreen = () => setTimeout(() => {
            ['fullscreenchange', 'webkitfullscreenchange', 'mozfullscreenchange', 'MSFullscreenChange']
              .forEach(type => document.dispatchEvent(new Event(type)));
          }, 0);
          if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', announceFullscreen, { once: true });
          else announceFullscreen();
        })();
        """;

    @SuppressLint("SetJavaScriptEnabled")
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        shieldEnabled = state != null ? state.getBoolean(KEY_SHIELD, prefs.getBoolean(KEY_SHIELD, true))
                : prefs.getBoolean(KEY_SHIELD, true);
        chromeVisible = state != null ? state.getBoolean(KEY_CHROME, prefs.getBoolean(KEY_CHROME, true))
                : prefs.getBoolean(KEY_CHROME, true);
        desktopMode = state != null ? state.getBoolean(KEY_DESKTOP, prefs.getBoolean(KEY_DESKTOP, false))
                : prefs.getBoolean(KEY_DESKTOP, false);
        darkTheme = state != null ? state.getBoolean(KEY_DARK_THEME, prefs.getBoolean(KEY_DARK_THEME, true))
                : prefs.getBoolean(KEY_DARK_THEME, true);
        keepAliveEnabled = SessionService.isRunning();

        buildUi();
        setupWebView();
        setChromeVisible(chromeVisible);
        applyTheme();
        syncControlLabels();

        Bundle webState = state == null ? null : state.getBundle("web_state");
        if (webState != null && web.restoreState(webState) != null) {
            updateNavButtons();
            return;
        }
        Bundle diskState = loadSessionFromDisk();
        if (diskState != null && web.restoreState(diskState) != null) {
            updateNavButtons();
            return;
        }
        String lastUrl = prefs.getString(KEY_LAST_URL, DEFAULT_HOME_URL);
        web.loadUrl(lastUrl != null && !lastUrl.isEmpty() ? lastUrl : DEFAULT_HOME_URL);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // Resume existing session without resetting WebView.
        keepAliveEnabled = SessionService.isRunning();
        syncControlLabels();
    }

    private void buildUi() {
        rootFrame = new FrameLayout(this);
        rootFrame.setFocusableInTouchMode(true);
        rootFrame.setOnApplyWindowInsetsListener((v, insets) -> {
            if (pageFullscreen) {
                v.setPadding(0, 0, 0, 0);
            } else {
                v.setPadding(0, insets.getSystemWindowInsetTop(), 0, insets.getSystemWindowInsetBottom());
            }
            return insets;
        });

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        chrome = new LinearLayout(this);
        chrome.setOrientation(LinearLayout.VERTICAL);
        root.addView(chrome, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(dp(10), dp(8), dp(10), dp(6));
        bar.setGravity(Gravity.CENTER_VERTICAL);

        menuBtn = new Button(this);
        menuBtn.setText("☰");
        menuBtn.setTextSize(20);
        menuBtn.setContentDescription("Menu");
        bar.addView(menuBtn, new LinearLayout.LayoutParams(dp(46), dp(46)));

        addressBox = new LinearLayout(this);
        addressBox.setOrientation(LinearLayout.HORIZONTAL);
        addressBox.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams addressBoxParams = new LinearLayout.LayoutParams(0, dp(46), 1);
        addressBoxParams.setMargins(dp(8), 0, dp(8), 0);

        address = new EditText(this);
        address.setSingleLine();
        address.setTextSize(14);
        address.setHint("Alamat atau pencarian");
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setSelectAllOnFocus(true);
        address.setBackground(null);
        address.setPadding(dp(12), 0, dp(4), 0);
        addressBox.addView(address, new LinearLayout.LayoutParams(0, -1, 1));

        clearAddress = new Button(this);
        clearAddress.setText("✕");
        clearAddress.setTextSize(13);
        clearAddress.setBackgroundColor(Color.TRANSPARENT);
        clearAddress.setPadding(0, 0, 0, 0);
        clearAddress.setVisibility(View.GONE);
        clearAddress.setContentDescription("Hapus alamat");
        addressBox.addView(clearAddress, new LinearLayout.LayoutParams(dp(34), dp(38)));

        bar.addView(addressBox, addressBoxParams);

        goBtn = new Button(this);
        goBtn.setText("Buka");
        bar.addView(goBtn, new LinearLayout.LayoutParams(dp(64), dp(46)));
        chrome.addView(bar);

        LinearLayout navigation = new LinearLayout(this);
        navigation.setPadding(dp(10), 0, dp(10), dp(4));
        navigation.setGravity(Gravity.CENTER_VERTICAL);

        backBtn = new Button(this);
        backBtn.setText("←");
        backBtn.setTextSize(20);
        backBtn.setContentDescription("Kembali");

        forwardBtn = new Button(this);
        forwardBtn.setText("→");
        forwardBtn.setTextSize(20);
        forwardBtn.setContentDescription("Maju");

        reloadBtn = new Button(this);
        reloadBtn.setText("↻");
        reloadBtn.setTextSize(20);
        reloadBtn.setContentDescription("Muat ulang");

        navigation.addView(backBtn, new LinearLayout.LayoutParams(dp(48), dp(40)));
        LinearLayout.LayoutParams forwardParams = new LinearLayout.LayoutParams(dp(48), dp(40));
        forwardParams.setMargins(dp(8), 0, 0, 0);
        navigation.addView(forwardBtn, forwardParams);
        LinearLayout.LayoutParams reloadParams = new LinearLayout.LayoutParams(dp(48), dp(40));
        reloadParams.setMargins(dp(8), 0, 0, 0);
        navigation.addView(reloadBtn, reloadParams);

        status = new TextView(this);
        status.setPadding(dp(12), 0, dp(4), 0);
        status.setTextSize(12);
        status.setMaxLines(1);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        status.setText("Shield aktif • sesi terjaga");
        navigation.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        chrome.addView(navigation);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setVisibility(View.GONE);
        root.addView(progressBar, new LinearLayout.LayoutParams(-1, dp(3)));

        web = new WebView(this);
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        rootFrame.addView(root, new FrameLayout.LayoutParams(-1, -1));

        drawerScrim = new View(this);
        drawerScrim.setVisibility(View.GONE);
        rootFrame.addView(drawerScrim, new FrameLayout.LayoutParams(-1, -1));

        sidePanel = new ScrollView(this);
        sidePanel.setElevation(dp(16));
        sidePanel.setFillViewport(true);

        LinearLayout drawerContent = new LinearLayout(this);
        drawerContent.setOrientation(LinearLayout.VERTICAL);
        drawerContent.setPadding(dp(16), dp(16), dp(16), dp(16));

        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setOrientation(LinearLayout.HORIZONTAL);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);
        brandRow.setPadding(0, 0, 0, dp(4));

        brandIcon = new ImageView(this);
        brandIcon.setImageResource(R.drawable.ic_sneaky_mark);
        brandIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(30), dp(30));
        iconParams.setMarginEnd(dp(10));
        brandRow.addView(brandIcon, iconParams);

        headingText = new TextView(this);
        headingText.setText("SNEAKY");
        headingText.setTextSize(18);
        brandRow.addView(headingText, new LinearLayout.LayoutParams(0, -2, 1));

        closeDrawerBtn = new Button(this);
        closeDrawerBtn.setText("✕");
        closeDrawerBtn.setTextSize(14);
        closeDrawerBtn.setPadding(0, 0, 0, 0);
        closeDrawerBtn.setContentDescription("Tutup menu");
        brandRow.addView(closeDrawerBtn, new LinearLayout.LayoutParams(dp(36), dp(36)));
        drawerContent.addView(brandRow);

        captionText = new TextView(this);
        captionText.setText("Kontrol sesi privat");
        captionText.setTextSize(12);
        captionText.setPadding(0, 0, 0, dp(14));
        drawerContent.addView(captionText);

        // Bento Grid: sorted from least sensitive (top) to most sensitive (bottom).
        shareTile = createBentoTile("↗", "Bagikan", "Kirim tautan");
        copyTile = createBentoTile("⎘", "Salin URL", "Ke papan klip");
        drawerContent.addView(bentoRow(shareTile.root, copyTile.root), marginTopParams(0, -2));

        themeTile = createBentoTile("◐", "Tema", "Hitam AMOLED");
        chromeTile = createBentoTile("⌄", "Navbar", "Sembunyikan");
        drawerContent.addView(bentoRow(themeTile.root, chromeTile.root), marginTopParams(8, -2));

        desktopTile = createBentoTile("🖥", "Desktop", "Nonaktif");
        keepTile = createBentoTile("⚡", "Jaga Sesi", "Nonaktif");
        drawerContent.addView(bentoRow(desktopTile.root, keepTile.root), marginTopParams(8, -2));

        shieldTile = createBentoTile("🛡", "Session Shield", "Aktif");
        drawerContent.addView(shieldTile.root, marginTopParams(8, -2));

        Space space = new Space(this);
        drawerContent.addView(space, new LinearLayout.LayoutParams(1, 0, 1));

        localHintText = new TextView(this);
        localHintText.setText("HTTP hanya diizinkan untuk localhost dan IP jaringan lokal.");
        localHintText.setTextSize(11);
        localHintText.setPadding(dp(2), dp(12), dp(2), dp(10));
        drawerContent.addView(localHintText);

        resetTile = createBentoTile("↺", "Mulai Sesi Baru (Reset)", "Hapus riwayat tab & muat ulang");
        drawerContent.addView(resetTile.root, marginTopParams(0, -2));

        sidePanel.addView(drawerContent, new FrameLayout.LayoutParams(-1, -1));
        rootFrame.addView(sidePanel, new FrameLayout.LayoutParams(dp(304), -1, Gravity.START));
        sidePanel.setVisibility(View.GONE);

        revealChrome = new Button(this);
        revealChrome.setText("⌄");
        revealChrome.setTextSize(15);
        revealChrome.setAlpha(0.05f);
        revealChrome.setContentDescription("Tampilkan navigasi");
        FrameLayout.LayoutParams revealParams = new FrameLayout.LayoutParams(dp(44), dp(30), Gravity.TOP | Gravity.END);
        revealParams.topMargin = dp(6);
        revealParams.setMarginEnd(dp(8));
        rootFrame.addView(revealChrome, revealParams);
        revealChrome.setVisibility(View.GONE);

        setContentView(rootFrame);
        rootFrame.requestFocus();

        goBtn.setOnClickListener(v -> loadAddress());
        address.setOnEditorActionListener((v, action, event) -> {
            boolean isEnter = event != null && event.getAction() == KeyEvent.ACTION_DOWN
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER;
            if (action == EditorInfo.IME_ACTION_GO || action == EditorInfo.IME_ACTION_DONE
                    || action == EditorInfo.IME_ACTION_SEARCH || isEnter) {
                loadAddress();
                return true;
            }
            return false;
        });
        address.setOnFocusChangeListener((v, hasFocus) -> updateClearButton());
        address.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { updateClearButton(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        clearAddress.setOnClickListener(v -> {
            address.setText("");
            address.requestFocus();
        });

        backBtn.setOnClickListener(v -> { if (web.canGoBack()) web.goBack(); });
        forwardBtn.setOnClickListener(v -> { if (web.canGoForward()) web.goForward(); });
        reloadBtn.setOnClickListener(v -> {
            if (pageLoading) web.stopLoading();
            else web.reload();
        });

        menuBtn.setOnClickListener(v -> openDrawer());
        drawerScrim.setOnClickListener(v -> closeDrawer());
        closeDrawerBtn.setOnClickListener(v -> closeDrawer());
        revealChrome.setOnClickListener(v -> {
            setChromeVisible(true);
            savePrefs();
        });
        chromeTile.root.setOnClickListener(v -> {
            setChromeVisible(!chromeVisible);
            savePrefs();
            closeDrawer();
            if (!chromeVisible) {
                Toast.makeText(this, "Navigasi disembunyikan. Ketuk ⌄ di kanan atas untuk membuka.", Toast.LENGTH_SHORT).show();
            }
        });

        shieldTile.root.setOnClickListener(v -> {
            shieldEnabled = !shieldEnabled;
            applyShieldScript();
            syncControlLabels();
            savePrefs();
            status.setText(shieldEnabled
                    ? "Shield aktif • berlaku penuh setelah muat ulang."
                    : "Shield nonaktif untuk halaman berikutnya.");
        });

        desktopTile.root.setOnClickListener(v -> {
            desktopMode = !desktopMode;
            applyUserAgent();
            syncControlLabels();
            savePrefs();
            closeDrawer();
            web.reload();
        });

        themeTile.root.setOnClickListener(v -> {
            darkTheme = !darkTheme;
            applyTheme();
            syncControlLabels();
            savePrefs();
        });

        keepTile.root.setOnClickListener(v -> {
            if (keepAliveEnabled) {
                stopService(new Intent(this, SessionService.class));
                keepAliveEnabled = false;
                syncControlLabels();
                status.setText("Penjaga sesi dihentikan.");
            } else {
                enableKeepAlive();
            }
        });

        copyTile.root.setOnClickListener(v -> {
            String url = web.getUrl();
            if (url != null && !url.isEmpty()) {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("URL", url));
                Toast.makeText(this, "Tautan disalin", Toast.LENGTH_SHORT).show();
            }
            closeDrawer();
        });

        shareTile.root.setOnClickListener(v -> {
            String url = web.getUrl();
            if (url != null && !url.isEmpty()) {
                Intent share = new Intent(Intent.ACTION_SEND);
                share.setType("text/plain");
                share.putExtra(Intent.EXTRA_TEXT, url);
                startActivity(Intent.createChooser(share, "Bagikan tautan"));
            }
            closeDrawer();
        });

        resetTile.root.setOnClickListener(v -> {
            closeDrawer();
            new AlertDialog.Builder(this)
                    .setTitle("Mulai sesi baru?")
                    .setMessage("Riwayat tab saat ini akan diganti dengan halaman awal.")
                    .setPositiveButton("Reset", (d, w) -> resetSession())
                    .setNegativeButton("Batal", null)
                    .show();
        });
    }

    private static final class BentoTile {
        final LinearLayout root;
        final TextView icon;
        final TextView title;
        final TextView subtitle;

        BentoTile(LinearLayout root, TextView icon, TextView title, TextView subtitle) {
            this.root = root;
            this.icon = icon;
            this.title = title;
            this.subtitle = subtitle;
        }
    }

    private BentoTile createBentoTile(String iconChar, String titleText, String subtitleText) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(12), dp(12), dp(12));
        box.setClickable(true);
        box.setFocusable(true);

        TextView icon = new TextView(this);
        icon.setText(iconChar);
        icon.setTextSize(18);
        icon.setPadding(0, 0, 0, dp(6));
        box.addView(icon);

        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextSize(13);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        box.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText(subtitleText);
        subtitle.setTextSize(11);
        subtitle.setPadding(0, dp(2), 0, 0);
        box.addView(subtitle);

        return new BentoTile(box, icon, title, subtitle);
    }

    private LinearLayout bentoRow(View left, View right) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lpLeft = new LinearLayout.LayoutParams(0, -1, 1);
        lpLeft.setMarginEnd(dp(4));
        LinearLayout.LayoutParams lpRight = new LinearLayout.LayoutParams(0, -1, 1);
        lpRight.setMarginStart(dp(4));
        row.addView(left, lpLeft);
        row.addView(right, lpRight);
        return row;
    }

    private LinearLayout.LayoutParams marginTopParams(int topDp, int heightDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, heightDp < 0 ? heightDp : dp(heightDp));
        params.setMargins(0, dp(topDp), 0, 0);
        return params;
    }

    private void openDrawer() {
        hideKeyboard();
        drawerScrim.setVisibility(View.VISIBLE);
        sidePanel.setVisibility(View.VISIBLE);
    }

    private void closeDrawer() {
        drawerScrim.setVisibility(View.GONE);
        sidePanel.setVisibility(View.GONE);
    }

    private void updateClearButton() {
        if (clearAddress == null || address == null) return;
        boolean show = address.hasFocus() && address.getText().length() > 0;
        clearAddress.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private int themeBg() { return darkTheme ? 0xff000000 : 0xffffffff; }
    private int themeFg() { return darkTheme ? 0xffffffff : 0xff000000; }
    private int themeMuted() { return darkTheme ? 0xb3ffffff : 0x99000000; }
    private int themeBorder() { return darkTheme ? 0x38ffffff : 0x33000000; }

    private void applyTheme() {
        int bg = themeBg();
        int fg = themeFg();
        int muted = themeMuted();
        int border = themeBorder();

        if (rootFrame != null) rootFrame.setBackgroundColor(bg);
        if (chrome != null) chrome.setBackgroundColor(bg);
        if (sidePanel != null) sidePanel.setBackgroundColor(bg);
        if (drawerScrim != null) drawerScrim.setBackgroundColor(darkTheme ? 0xaa000000 : 0x66000000);

        if (addressBox != null) addressBox.setBackground(borderedRound(bg, border, dp(12)));
        if (address != null) {
            address.setTextColor(fg);
            address.setHintTextColor(muted);
        }
        if (clearAddress != null) clearAddress.setTextColor(muted);
        if (status != null) status.setTextColor(muted);

        if (brandIcon != null) brandIcon.setColorFilter(fg);
        if (headingText != null) headingText.setTextColor(fg);
        if (captionText != null) captionText.setTextColor(muted);
        if (localHintText != null) localHintText.setTextColor(muted);

        if (progressBar != null) {
            progressBar.setProgressTintList(ColorStateList.valueOf(fg));
            progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(border));
        }

        styleButton(menuBtn, bg, fg, border);
        styleButton(goBtn, fg, bg, fg);
        styleButton(backBtn, bg, fg, border);
        styleButton(forwardBtn, bg, fg, border);
        styleButton(reloadBtn, bg, fg, border);
        styleButton(closeDrawerBtn, bg, fg, border);
        styleButton(revealChrome, 0xff000000, 0xffffffff, 0x38ffffff);

        styleTile(shareTile, false);
        styleTile(copyTile, false);
        styleTile(themeTile, false);
        styleTile(chromeTile, false);
        styleTile(resetTile, false);

        Window window = getWindow();
        window.setStatusBarColor(bg);
        window.setNavigationBarColor(bg);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(darkTheme ? 0 : mask, mask);
            }
        } else {
            View decor = window.getDecorView();
            int flags = decor.getSystemUiVisibility();
            if (darkTheme) {
                flags &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            } else {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(flags);
        }
        syncControlLabels();
    }

    private void styleTile(BentoTile tile, boolean active) {
        if (tile == null) return;
        int bg = themeBg();
        int fg = themeFg();
        int muted = themeMuted();
        int border = themeBorder();
        int fill = active ? fg : bg;
        int text = active ? bg : fg;
        int sub = active ? (darkTheme ? 0xb3000000 : 0xb3ffffff) : muted;
        tile.root.setBackground(borderedRound(fill, active ? fg : border, dp(14)));
        tile.icon.setTextColor(text);
        tile.title.setTextColor(text);
        tile.subtitle.setTextColor(sub);
    }

    private void syncControlLabels() {
        if (themeTile != null) {
            themeTile.subtitle.setText(darkTheme ? "Hitam AMOLED" : "Putih");
            styleTile(themeTile, false);
        }
        if (chromeTile != null) {
            chromeTile.subtitle.setText(chromeVisible ? "Sembunyikan" : "Tampilkan");
            styleTile(chromeTile, !chromeVisible);
        }
        if (desktopTile != null) {
            desktopTile.subtitle.setText(desktopMode ? "Aktif" : "Nonaktif");
            styleTile(desktopTile, desktopMode);
        }
        if (keepTile != null) {
            keepTile.subtitle.setText(keepAliveEnabled ? "Aktif" : "Nonaktif");
            styleTile(keepTile, keepAliveEnabled);
        }
        if (shieldTile != null) {
            shieldTile.subtitle.setText(shieldEnabled
                    ? "Aktif • visibilitas & fullscreen terkunci"
                    : "Nonaktif • halaman berikutnya normal");
            styleTile(shieldTile, shieldEnabled);
        }
        updateNavButtons();
    }

    private void updateNavButtons() {
        if (web == null) return;
        if (backBtn != null) {
            boolean canBack = web.canGoBack();
            backBtn.setEnabled(canBack);
            backBtn.setAlpha(canBack ? 1f : 0.35f);
        }
        if (forwardBtn != null) {
            boolean canFwd = web.canGoForward();
            forwardBtn.setEnabled(canFwd);
            forwardBtn.setAlpha(canFwd ? 1f : 0.35f);
        }
        if (reloadBtn != null) {
            reloadBtn.setText(pageLoading ? "✕" : "↻");
            reloadBtn.setContentDescription(pageLoading ? "Hentikan" : "Muat ulang");
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + .5f);
    }

    private GradientDrawable borderedRound(int fillColor, int strokeColor, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fillColor);
        drawable.setStroke(dp(1), strokeColor);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private void styleButton(Button button, int fillColor, int textColor, int strokeColor) {
        if (button == null) return;
        button.setTextColor(textColor);
        button.setTextSize(14);
        button.setAllCaps(false);
        button.setBackground(borderedRound(fillColor, strokeColor, dp(12)));
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && address != null) imm.hideSoftInputFromWindow(address.getWindowToken(), 0);
        if (address != null) address.clearFocus();
    }

    private void setChromeVisible(boolean visible) {
        chromeVisible = visible;
        if (chrome != null) chrome.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (revealChrome != null) revealChrome.setVisibility(visible ? View.GONE : View.VISIBLE);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupWebView() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setSafeBrowsingEnabled(true);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setGeolocationEnabled(false);
        s.setOffscreenPreRaster(true);
        defaultUserAgent = s.getUserAgentString();
        applyUserAgent();

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(web, false);

        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String scheme = uri.getScheme();
                if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
                    if (isBlockedHttp(uri)) {
                        status.setText("HTTP publik diblokir. Gunakan HTTPS atau alamat lokal.");
                        return true;
                    }
                    return false;
                }
                if ("about".equalsIgnoreCase(scheme)) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (Exception e) {
                    status.setText("Tautan tidak didukung: " + scheme);
                }
                return true;
            }

            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (isBlockedHttp(request.getUrl())) {
                    return new WebResourceResponse("text/plain", "UTF-8", 403, "Cleartext blocked",
                            Collections.emptyMap(),
                            new ByteArrayInputStream("Blocked: HTTP only permitted on localhost/LAN.".getBytes()));
                }
                return null;
            }

            @Override public void onPageStarted(WebView view, String url, Bitmap icon) {
                pageLoading = true;
                if (!address.hasFocus()) address.setText(url);
                updateNavButtons();
                if (shieldEnabled && !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    view.evaluateJavascript(SESSION_SHIELD, null);
                }
            }

            @Override public void onPageFinished(WebView view, String url) {
                pageLoading = false;
                if (!address.hasFocus() && url != null) address.setText(url);
                updateNavButtons();
                saveLastUrl(url);
            }

            @Override public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                if (!address.hasFocus() && url != null) address.setText(url);
                updateNavButtons();
                saveLastUrl(url);
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    pageLoading = false;
                    updateNavButtons();
                    status.setText("Gagal memuat: " + error.getDescription());
                }
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView view, int newProgress) {
                if (progressBar == null) return;
                if (newProgress < 100) {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(newProgress);
                } else {
                    progressBar.setVisibility(View.GONE);
                }
            }
            @Override public void onShowCustomView(View view, CustomViewCallback callback) { showFullscreen(view, callback); }
            @Override public void onHideCustomView() { hideFullscreen(); }
            @Override public void onReceivedTitle(WebView v, String title) { if (title != null) setTitle(title); }
            @Override public void onPermissionRequest(PermissionRequest request) { request.deny(); }
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                callback.onReceiveValue(null);
                return true;
            }
        });

        web.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) ->
                Toast.makeText(this, "Unduhan file dinonaktifkan di mode privat.", Toast.LENGTH_SHORT).show());

        applyShieldScript();
    }

    private void applyUserAgent() {
        if (web == null) return;
        WebSettings s = web.getSettings();
        s.setUserAgentString(desktopMode ? DESKTOP_UA : defaultUserAgent);
    }

    private void applyShieldScript() {
        if (web == null || !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return;
        if (shieldEnabled && shieldScriptHandler == null) {
            shieldScriptHandler = WebViewCompat.addDocumentStartJavaScript(
                    web, SESSION_SHIELD, Collections.singleton("*"));
        } else if (!shieldEnabled && shieldScriptHandler != null) {
            shieldScriptHandler.remove();
            shieldScriptHandler = null;
        }
    }

    private void loadAddress() {
        String value = address.getText().toString().trim();
        if (value.isEmpty()) return;
        if (!value.matches("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")) {
            value = isLocalAddress(value) ? "http://" + value
                    : (value.contains(".") && !value.contains(" ")) ? "https://" + value
                    : "https://www.google.com/search?q=" + Uri.encode(value);
        }
        Uri uri = Uri.parse(value);
        if (isBlockedHttp(uri)) {
            status.setText("HTTP publik diblokir. Gunakan HTTPS atau alamat lokal.");
            return;
        }
        hideKeyboard();
        web.loadUrl(value);
    }

    private boolean isBlockedHttp(Uri uri) {
        return "http".equalsIgnoreCase(uri.getScheme()) && !isLocalHost(uri.getHost());
    }

    private boolean isLocalAddress(String value) {
        String host = value.replaceFirst("^https?://", "").replaceFirst("[/:].*$", "");
        return isLocalHost(host);
    }

    private boolean isLocalHost(String host) {
        if (host == null) return false;
        if (host.equalsIgnoreCase("localhost") || host.equals("::1") || host.startsWith("127.")) return true;
        if (host.startsWith("10.") || host.startsWith("192.168.") || host.startsWith("169.254.")) return true;
        if (host.startsWith("172.")) {
            String[] bits = host.split("\\.");
            if (bits.length > 1) {
                try {
                    int second = Integer.parseInt(bits[1]);
                    return second >= 16 && second <= 31;
                } catch (NumberFormatException ignored) {}
            }
        }
        return false;
    }

    private void showFullscreen(View view, WebChromeClient.CustomViewCallback callback) {
        if (customView != null) {
            callback.onCustomViewHidden();
            return;
        }
        customView = view;
        customCallback = callback;
        pageFullscreen = true;
        ((ViewGroup) getWindow().getDecorView()).addView(view, new ViewGroup.LayoutParams(-1, -1));
        immersive();
    }

    private void hideFullscreen() {
        if (customView == null) return;
        ((ViewGroup) getWindow().getDecorView()).removeView(customView);
        customView = null;
        pageFullscreen = false;
        if (customCallback != null) customCallback.onCustomViewHidden();
        customCallback = null;
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        applyTheme();
    }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override protected void onResume() {
        super.onResume();
        keepAliveEnabled = SessionService.isRunning();
        syncControlLabels();
        if (pageFullscreen) web.postDelayed(this::immersive, 250);
    }

    @Override protected void onPause() {
        super.onPause();
        /* Deliberately do not call WebView.onPause() or pauseTimers(). */
    }

    @Override protected void onStop() {
        super.onStop();
        /* Keep the current renderer intact and also persist state to disk. */
        persistSessionToDisk();
        savePrefs();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (pageFullscreen && hasFocus) web.postDelayed(this::immersive, 120);
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        Bundle webState = new Bundle();
        web.saveState(webState);
        outState.putBundle("web_state", webState);
        outState.putBoolean(KEY_SHIELD, shieldEnabled);
        outState.putBoolean(KEY_CHROME, chromeVisible);
        outState.putBoolean(KEY_DESKTOP, desktopMode);
        outState.putBoolean(KEY_DARK_THEME, darkTheme);
        super.onSaveInstanceState(outState);
    }

    private void savePrefs() {
        SharedPreferences.Editor editor = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit();
        editor.putBoolean(KEY_SHIELD, shieldEnabled);
        editor.putBoolean(KEY_CHROME, chromeVisible);
        editor.putBoolean(KEY_DESKTOP, desktopMode);
        editor.putBoolean(KEY_DARK_THEME, darkTheme);
        if (web != null && web.getUrl() != null && !web.getUrl().isEmpty()) {
            editor.putString(KEY_LAST_URL, web.getUrl());
        }
        editor.apply();
    }

    private void saveLastUrl(String url) {
        if (url == null || url.isEmpty() || "about:blank".equals(url)) return;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putString(KEY_LAST_URL, url).apply();
    }

    private void persistSessionToDisk() {
        if (web == null) return;
        Bundle webState = new Bundle();
        if (web.saveState(webState) == null) return;
        Parcel parcel = Parcel.obtain();
        try {
            parcel.writeBundle(webState);
            byte[] bytes = parcel.marshall();
            File tmp = new File(getFilesDir(), SESSION_FILE + ".tmp");
            File target = new File(getFilesDir(), SESSION_FILE);
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(bytes);
            }
            if (!tmp.renameTo(target)) {
                // Fallback if rename fails
                try (FileOutputStream fos = new FileOutputStream(target)) {
                    fos.write(bytes);
                }
                tmp.delete();
            }
        } catch (Exception ignored) {
        } finally {
            parcel.recycle();
        }
    }

    private Bundle loadSessionFromDisk() {
        File file = new File(getFilesDir(), SESSION_FILE);
        if (!file.exists() || file.length() == 0) return null;
        Parcel parcel = Parcel.obtain();
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] bytes = new byte[(int) file.length()];
            int offset = 0;
            while (offset < bytes.length) {
                int read = fis.read(bytes, offset, bytes.length - offset);
                if (read < 0) break;
                offset += read;
            }
            parcel.unmarshall(bytes, 0, offset);
            parcel.setDataPosition(0);
            return parcel.readBundle(getClassLoader());
        } catch (Exception ignored) {
            return null;
        } finally {
            parcel.recycle();
        }
    }

    private void resetSession() {
        File file = new File(getFilesDir(), SESSION_FILE);
        if (file.exists()) file.delete();
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().remove(KEY_LAST_URL).apply();
        web.clearHistory();
        web.loadUrl(DEFAULT_HOME_URL);
        status.setText("Sesi baru dimulai.");
    }

    private void enableKeepAlive() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 10);
        }
        Intent serviceIntent = new Intent(this, SessionService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent);
        else startService(serviceIntent);

        keepAliveEnabled = true;
        syncControlLabels();
        status.setText("Sesi dijaga • notifikasi aktif.");

        PowerManager pm = getSystemService(PowerManager.class);
        if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
            try {
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {}
        }
    }

    @Override public void onBackPressed() {
        if (customView != null) {
            hideFullscreen();
            return;
        }
        if (sidePanel != null && sidePanel.getVisibility() == View.VISIBLE) {
            closeDrawer();
            return;
        }
        if (web.canGoBack()) {
            web.goBack();
        } else {
            // Move task to back instead of finishing so the live WebView session stays intact.
            moveTaskToBack(true);
        }
    }
}
