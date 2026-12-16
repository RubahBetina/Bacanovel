package com.kertasbiru.bacanovel;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.unity3d.ads.IUnityAdsInitializationListener;
import com.unity3d.ads.IUnityAdsLoadListener;
import com.unity3d.ads.IUnityAdsShowListener;
import com.unity3d.ads.UnityAds;
import com.unity3d.ads.UnityAdsLoadOptions;
import com.unity3d.ads.UnityAdsShowOptions;
import com.unity3d.services.banners.BannerErrorInfo;
import com.unity3d.services.banners.BannerView;
import com.unity3d.services.banners.UnityBannerSize;

import org.json.JSONObject;

public class MainActivity extends AppCompatActivity {

    public static final String EXTRA_OPEN_NOVEL = "openNovel";
    public static final String EXTRA_OPEN_CHAPTER = "openChapter";

    private WebView webView;
    private ProgressBar progressBar;
    private LinearLayout offlineOverlay;
    private TextView offlineStatusHint;
    private FrameLayout bannerContainer;
    private BannerView bannerView;
    private Uri appBaseUri;
    private String baseAppUrl;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Runnable adTimeoutRunnable;
    private String unityGameId;
    private String unityAdUnitId;
    private String unityBannerUnitId;
    private boolean unityTestMode;
    private boolean unityInitialized = false;
    private boolean unityAdReady = false;
    private boolean unityAdLoading = false;
    private boolean bannerLoaded = false;
    private boolean bannerShouldShow = true;
    private boolean hasMainFrameError = false;
    private String pendingChapterId = null;
    private String activeAdChapterId = null;

    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                NovelUpdateNotifier.markPermissionAsked(this);
                if (granted) {
                    NovelUpdateNotifier.scheduleBackgroundCheck(this);
                }
                notifyJsNotificationPermission();
            });

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Kunci anti-screenshot & anti-rekam layar di level OS Android
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
        );

        super.onCreate(savedInstanceState);

        baseAppUrl = getString(R.string.kertasbiru_url).trim();
        appBaseUri = Uri.parse(baseAppUrl);
        unityGameId = getString(R.string.unity_game_id).trim();
        unityAdUnitId = getString(R.string.unity_ad_unit_id).trim();
        unityBannerUnitId = getString(R.string.unity_banner_unit_id).trim();
        unityTestMode = getResources().getBoolean(R.bool.unity_test_mode);

        NovelUpdateNotifier.ensureChannel(this);
        NovelUpdateNotifier.scheduleBackgroundCheck(this);

        LinearLayout rootColumn = new LinearLayout(this);
        rootColumn.setOrientation(LinearLayout.VERTICAL);
        rootColumn.setBackgroundColor(0xFFF3F8FE);

        FrameLayout webHost = new FrameLayout(this);
        webHost.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        webView = new WebView(this);
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setIndeterminate(true);
        progressBar.setVisibility(View.VISIBLE);

        FrameLayout.LayoutParams progressParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                10
        );
        webHost.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        webHost.addView(progressBar, progressParams);

        offlineOverlay = buildOfflineOverlay();
        offlineOverlay.setVisibility(View.GONE);
        webHost.addView(offlineOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        bannerContainer = new FrameLayout(this);
        bannerContainer.setBackgroundColor(0xFFE3EFFD);
        bannerContainer.setVisibility(View.GONE);
        bannerContainer.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        rootColumn.addView(webHost);
        rootColumn.addView(bannerContainer);
        setContentView(rootColumn);

        initUnityAds();
        registerNetworkWatcher();

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        String defaultUa = settings.getUserAgentString();
        settings.setUserAgentString((defaultUa != null ? defaultUa : "") + " KertasBiruAPK/1.0");

        webView.addJavascriptInterface(new AndroidAdBridge(), "KertasBiruAndroid");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri == null) return false;
                String host = uri.getHost() != null ? uri.getHost() : "";
                String baseHost = appBaseUri.getHost() != null ? appBaseUri.getHost() : "";

                // Tautan internal tetap di dalam WebView berproteksi FLAG_SECURE
                if (host.equalsIgnoreCase(baseHost)) {
                    return false;
                }

                // Tautan eksternal dibuka di penampil internal agar menutup iklan selalu kembali ke novel
                openExternalUrl(uri);
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                hasMainFrameError = false;
                progressBar.setVisibility(View.VISIBLE);
                super.onPageStarted(view, url, favicon);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (request != null && request.isForMainFrame()) {
                    hasMainFrameError = true;
                    progressBar.setVisibility(View.GONE);
                    showOfflineOverlay("Tidak ada koneksi internet. Periksa Wi-Fi atau data seluler.");
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                progressBar.setVisibility(View.GONE);
                if (!hasMainFrameError) {
                    hideOfflineOverlay();
                }
                super.onPageFinished(view, url);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                WebView.HitTestResult result = view.getHitTestResult();
                if (result != null && result.getExtra() != null) {
                    openExternalUrl(Uri.parse(result.getExtra()));
                    return false;
                }

                WebView tempWebView = new WebView(MainActivity.this);
                tempWebView.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                        if (request.getUrl() != null) {
                            openExternalUrl(request.getUrl());
                        }
                        v.destroy();
                        return true;
                    }
                });
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(tempWebView);
                resultMsg.sendToTarget();
                return true;
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (webView != null && webView.canGoBack()) {
                    webView.goBack();
                } else {
                    finish();
                }
            }
        });

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(buildLaunchUrl(getIntent()));
        }

        mainHandler.postDelayed(this::requestNotificationPermissionOnFirstLaunch, 900);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent == null || webView == null) return;
        String novelId = intent.getStringExtra(EXTRA_OPEN_NOVEL);
        String chapterId = intent.getStringExtra(EXTRA_OPEN_CHAPTER);
        if ((novelId != null && !novelId.isEmpty()) || (chapterId != null && !chapterId.isEmpty())) {
            String safeNovel = JSONObject.quote(novelId != null ? novelId : "");
            String safeChapter = JSONObject.quote(chapterId != null ? chapterId : "");
            String js = "window.__kbOpenFromNotification && window.__kbOpenFromNotification("
                    + safeNovel + ", " + safeChapter + ");";
            webView.evaluateJavascript(js, null);
        }
    }

    private String buildLaunchUrl(Intent intent) {
        if (intent == null) return baseAppUrl;
        String novelId = intent.getStringExtra(EXTRA_OPEN_NOVEL);
        String chapterId = intent.getStringExtra(EXTRA_OPEN_CHAPTER);
        if ((novelId == null || novelId.isEmpty()) && (chapterId == null || chapterId.isEmpty())) {
            return baseAppUrl;
        }
        Uri.Builder builder = appBaseUri.buildUpon();
        if (novelId != null && !novelId.isEmpty()) {
            builder.appendQueryParameter("openNovel", novelId);
        }
        if (chapterId != null && !chapterId.isEmpty()) {
            builder.appendQueryParameter("openChapter", chapterId);
        }
        return builder.build().toString();
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()
        ));
    }

    private LinearLayout buildOfflineOverlay() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER);
        container.setBackgroundColor(0xFFF3F8FE);
        container.setPadding(dp(24), dp(24), dp(24), dp(24));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(22), dp(24), dp(22), dp(24));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(0xFFFFFFFF);
        cardBg.setCornerRadius(dp(18));
        cardBg.setStroke(dp(1), 0xFFD4E4FC);
        card.setBackground(cardBg);

        TextView badge = new TextView(this);
        badge.setText("MODE OFFLINE");
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        badge.setTextColor(0xFFD97706);
        badge.setTypeface(null, android.graphics.Typeface.BOLD);
        badge.setPadding(dp(12), dp(5), dp(12), dp(5));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(0xFFFEF3C7);
        badgeBg.setCornerRadius(dp(99));
        badge.setBackground(badgeBg);

        TextView title = new TextView(this);
        title.setText("Tidak Ada Koneksi Internet");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTextColor(0xFF1E3250);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        titleLp.topMargin = dp(14);
        title.setLayoutParams(titleLp);

        TextView desc = new TextView(this);
        desc.setText("Pastikan Wi-Fi atau data selulermu aktif untuk membuka perpustakaan novel Kertas Biru.");
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        desc.setTextColor(0xFF567091);
        desc.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        descLp.topMargin = dp(8);
        desc.setLayoutParams(descLp);

        offlineStatusHint = new TextView(this);
        offlineStatusHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        offlineStatusHint.setTextColor(0xFFD97706);
        offlineStatusHint.setGravity(Gravity.CENTER);
        offlineStatusHint.setVisibility(View.GONE);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        hintLp.topMargin = dp(8);
        offlineStatusHint.setLayoutParams(hintLp);

        Button retryBtn = new Button(this);
        retryBtn.setText("Coba Muat Ulang");
        retryBtn.setAllCaps(false);
        retryBtn.setTextColor(0xFFFFFFFF);
        retryBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        retryBtn.setTypeface(null, android.graphics.Typeface.BOLD);
        retryBtn.setPadding(dp(22), dp(10), dp(22), dp(10));
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setColor(0xFF2563EB);
        btnBg.setCornerRadius(dp(12));
        retryBtn.setBackground(btnBg);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        btnLp.topMargin = dp(18);
        retryBtn.setLayoutParams(btnLp);
        retryBtn.setOnClickListener(v -> retryLoadFromOffline());

        card.addView(badge);
        card.addView(title);
        card.addView(desc);
        card.addView(offlineStatusHint);
        card.addView(retryBtn);

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        container.addView(card, cardLp);
        return container;
    }

    private void showOfflineOverlay(String hint) {
        if (offlineOverlay == null) return;
        if (offlineStatusHint != null) {
            if (hint != null && !hint.trim().isEmpty()) {
                offlineStatusHint.setText(hint.trim());
                offlineStatusHint.setVisibility(View.VISIBLE);
            } else {
                offlineStatusHint.setVisibility(View.GONE);
            }
        }
        offlineOverlay.setVisibility(View.VISIBLE);
    }

    private void hideOfflineOverlay() {
        if (offlineOverlay != null && offlineOverlay.getVisibility() != View.GONE) {
            offlineOverlay.setVisibility(View.GONE);
        }
        if (offlineStatusHint != null) {
            offlineStatusHint.setVisibility(View.GONE);
        }
    }

    private boolean isNetworkAvailable() {
        if (connectivityManager == null) {
            connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        }
        if (connectivityManager == null) return true;
        Network active = connectivityManager.getActiveNetwork();
        if (active == null) return false;
        NetworkCapabilities caps = connectivityManager.getNetworkCapabilities(active);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private void retryLoadFromOffline() {
        if (!isNetworkAvailable()) {
            showOfflineOverlay("Masih belum ada jaringan internet. Coba aktifkan Wi-Fi atau data.");
            return;
        }
        hasMainFrameError = false;
        hideOfflineOverlay();
        progressBar.setVisibility(View.VISIBLE);
        if (webView != null) {
            webView.loadUrl(baseAppUrl);
        }
    }

    private void registerNetworkWatcher() {
        try {
            connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (connectivityManager == null) return;
            NetworkRequest req = new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build();
            networkCallback = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    mainHandler.post(() -> {
                        if (offlineOverlay != null && offlineOverlay.getVisibility() == View.VISIBLE) {
                            retryLoadFromOffline();
                        }
                        if (!unityInitialized) {
                            initUnityAds();
                        } else {
                            if (!unityAdReady && !unityAdLoading) loadRewardedAd();
                            if (bannerView == null) loadBannerAd();
                        }
                    });
                }
            };
            connectivityManager.registerNetworkCallback(req, networkCallback);
        } catch (Exception ignored) {
        }
    }

    private void requestNotificationPermissionOnFirstLaunch() {
        if (isFinishing() || isDestroyed()) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (!NovelUpdateNotifier.hasNotificationPermission(this)
                    && !NovelUpdateNotifier.hasAskedPermissionBefore(this)) {
                NovelUpdateNotifier.markPermissionAsked(this);
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }

    private void triggerPermissionRequestFromUi() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (NovelUpdateNotifier.hasNotificationPermission(this)) {
                notifyJsNotificationPermission();
                return;
            }
            if (!NovelUpdateNotifier.hasAskedPermissionBefore(this)
                    || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                NovelUpdateNotifier.markPermissionAsked(this);
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
                return;
            }
        } else if (NovelUpdateNotifier.hasNotificationPermission(this)) {
            notifyJsNotificationPermission();
            return;
        }

        // Jika sebelumnya ditolak permanen atau Android < 13 dimatikan di pengaturan, buka Setelan Notifikasi
        try {
            Intent settingsIntent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(settingsIntent);
        } catch (Exception ignored) {
        }
    }

    private void notifyJsNotificationPermission() {
        if (webView == null) return;
        String state = JSONObject.quote(NovelUpdateNotifier.getPermissionState(this));
        webView.evaluateJavascript(
                "window.__kbAndroidNotifPerm && window.__kbAndroidNotifPerm(" + state + ");",
                null
        );
    }

    private void initUnityAds() {
        if (unityGameId.isEmpty()) return;
        UnityAds.initialize(getApplicationContext(), unityGameId, unityTestMode, new IUnityAdsInitializationListener() {
            @Override
            public void onInitializationComplete() {
                mainHandler.post(() -> {
                    unityInitialized = true;
                    loadRewardedAd();
                    loadBannerAd();
                });
            }

            @Override
            public void onInitializationFailed(UnityAds.UnityAdsInitializationError error, String message) {
                mainHandler.post(() -> unityInitialized = false);
            }
        });
    }

    private void updateBannerContainerVisibility() {
        if (bannerContainer == null) return;
        bannerContainer.setVisibility(bannerLoaded && bannerShouldShow ? View.VISIBLE : View.GONE);
    }

    private void loadBannerAd() {
        if (!unityInitialized || unityBannerUnitId.isEmpty() || bannerView != null) return;
        bannerView = new BannerView(MainActivity.this, unityBannerUnitId, new UnityBannerSize(320, 50));
        bannerView.setListener(new BannerView.IListener() {
            @Override
            public void onBannerLoaded(BannerView loadedView) {
                mainHandler.post(() -> {
                    bannerLoaded = true;
                    if (bannerContainer != null && loadedView.getParent() == null) {
                        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.WRAP_CONTENT,
                                FrameLayout.LayoutParams.WRAP_CONTENT,
                                Gravity.CENTER_HORIZONTAL
                        );
                        bannerContainer.addView(loadedView, lp);
                    }
                    updateBannerContainerVisibility();
                });
            }

            @Override
            public void onBannerShown(BannerView bannerAdView) {
            }

            @Override
            public void onBannerClick(BannerView bannerAdView) {
            }

            @Override
            public void onBannerFailedToLoad(BannerView bannerAdView, BannerErrorInfo errorInfo) {
                mainHandler.post(() -> {
                    bannerLoaded = false;
                    updateBannerContainerVisibility();
                });
            }

            @Override
            public void onBannerLeftApplication(BannerView bannerAdView) {
            }
        });
        bannerView.load();
    }

    private void cancelAdTimeout() {
        if (adTimeoutRunnable != null) {
            mainHandler.removeCallbacks(adTimeoutRunnable);
            adTimeoutRunnable = null;
        }
    }

    private void loadRewardedAd() {
        if (!unityInitialized || unityAdUnitId.isEmpty() || unityAdLoading || unityAdReady) return;
        unityAdLoading = true;
        UnityAds.load(unityAdUnitId, new UnityAdsLoadOptions(), new IUnityAdsLoadListener() {
            @Override
            public void onUnityAdsAdLoaded(String placementId) {
                mainHandler.post(() -> {
                    unityAdLoading = false;
                    unityAdReady = true;
                    if (pendingChapterId != null) {
                        String chapterToShow = pendingChapterId;
                        pendingChapterId = null;
                        cancelAdTimeout();
                        showLoadedUnityAd(chapterToShow);
                    }
                });
            }

            @Override
            public void onUnityAdsFailedToLoad(String placementId, UnityAds.UnityAdsLoadError error, String message) {
                mainHandler.post(() -> {
                    unityAdLoading = false;
                    unityAdReady = false;
                    if (pendingChapterId != null) {
                        String failedChapter = pendingChapterId;
                        pendingChapterId = null;
                        cancelAdTimeout();
                        notifyJsAdResult(failedChapter, false, "Iklan video sedang belum tersedia. Coba lagi sebentar.");
                    }
                });
            }
        });
    }

    private void showLoadedUnityAd(String chapterId) {
        if (isFinishing() || isDestroyed()) return;
        unityAdReady = false;
        activeAdChapterId = chapterId;

        UnityAds.show(MainActivity.this, unityAdUnitId, new UnityAdsShowOptions(), new IUnityAdsShowListener() {
            @Override
            public void onUnityAdsShowStart(String placementId) {
            }

            @Override
            public void onUnityAdsShowClick(String placementId) {
            }

            @Override
            public void onUnityAdsShowComplete(String placementId, UnityAds.UnityAdsShowCompletionState state) {
                mainHandler.post(() -> {
                    String targetId = activeAdChapterId;
                    activeAdChapterId = null;
                    loadRewardedAd();
                    if (state == UnityAds.UnityAdsShowCompletionState.COMPLETED) {
                        notifyJsAdResult(targetId, true, "");
                    } else {
                        notifyJsAdResult(
                                targetId,
                                false,
                                "Video iklan harus ditonton sampai selesai (tanpa di-skip) untuk membuka bab ini."
                        );
                    }
                });
            }

            @Override
            public void onUnityAdsShowFailure(String placementId, UnityAds.UnityAdsShowError error, String message) {
                mainHandler.post(() -> {
                    String targetId = activeAdChapterId;
                    activeAdChapterId = null;
                    loadRewardedAd();
                    notifyJsAdResult(targetId, false, "Gagal memutar video iklan. Silakan coba lagi.");
                });
            }
        });
    }

    private void notifyJsAdResult(String chapterId, boolean rewarded, String message) {
        if (webView == null) return;
        String safeChapter = JSONObject.quote(chapterId != null ? chapterId : "");
        String safeMessage = JSONObject.quote(message != null ? message : "");
        String js = "window.__kbAndroidAdResult && window.__kbAndroidAdResult("
                + safeChapter + ", " + rewarded + ", " + safeMessage + ");";
        webView.evaluateJavascript(js, null);
    }

    private boolean isTrustedPageOrigin() {
        if (webView == null || appBaseUri == null) return false;
        String currentUrl = webView.getUrl();
        if (currentUrl == null) return false;
        Uri cur = Uri.parse(currentUrl);
        String curHost = cur.getHost() != null ? cur.getHost() : "";
        String baseHost = appBaseUri.getHost() != null ? appBaseUri.getHost() : "";
        return "https".equalsIgnoreCase(cur.getScheme()) && curHost.equalsIgnoreCase(baseHost);
    }

    public class AndroidAdBridge {
        @JavascriptInterface
        public boolean isAndroidApp() {
            return true;
        }

        @JavascriptInterface
        public String getNotificationPermissionState() {
            return NovelUpdateNotifier.getPermissionState(MainActivity.this);
        }

        @JavascriptInterface
        public void requestNotificationPermission() {
            mainHandler.post(() -> {
                if (!isTrustedPageOrigin()) return;
                triggerPermissionRequestFromUi();
            });
        }

        @JavascriptInterface
        public void showLocalNotification(
                String postId,
                String title,
                String body,
                String novelId,
                String chapterId,
                boolean isBookmarkUpdate
        ) {
            mainHandler.post(() -> {
                if (!isTrustedPageOrigin()) return;
                NovelUpdateNotifier.showUpdateNotification(
                        MainActivity.this,
                        postId,
                        title,
                        body,
                        novelId,
                        chapterId,
                        isBookmarkUpdate
                );
            });
        }

        @JavascriptInterface
        public void syncWatchState(String bookmarksJson, String knownIdsJson) {
            if (webView == null) return;
            mainHandler.post(() -> {
                if (!isTrustedPageOrigin()) return;
                NovelUpdateNotifier.saveWatchState(MainActivity.this, bookmarksJson, knownIdsJson);
            });
        }

        @JavascriptInterface
        public void setBannerVisible(boolean visible) {
            mainHandler.post(() -> {
                if (!isTrustedPageOrigin()) return;
                bannerShouldShow = visible;
                updateBannerContainerVisibility();
            });
        }

        @JavascriptInterface
        public void showRewardedAd(String chapterId, String fallbackUrl) {
            mainHandler.post(() -> {
                if (!isTrustedPageOrigin()) return;
                if (chapterId == null || chapterId.trim().isEmpty()) return;

                if (unityAdReady) {
                    showLoadedUnityAd(chapterId);
                    return;
                }

                pendingChapterId = chapterId;
                if (!unityInitialized) {
                    initUnityAds();
                } else {
                    loadRewardedAd();
                }

                cancelAdTimeout();
                adTimeoutRunnable = () -> {
                    if (pendingChapterId != null) {
                        String timedOutChapter = pendingChapterId;
                        pendingChapterId = null;
                        notifyJsAdResult(
                                timedOutChapter,
                                false,
                                "Iklan video butuh waktu terlalu lama atau belum tersedia. Silakan coba lagi."
                        );
                    }
                };
                mainHandler.postDelayed(adTimeoutRunnable, 7000);
            });
        }
    }

    private void openExternalUrl(Uri uri) {
        if (uri == null) return;
        String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase() : "";
        if (scheme.equals("http") || scheme.equals("https")) {
            Intent intent = new Intent(this, AdViewerActivity.class);
            intent.putExtra(AdViewerActivity.EXTRA_AD_URL, uri.toString());
            startActivity(intent);
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            startActivity(intent);
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        notifyJsNotificationPermission();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) {
            webView.saveState(outState);
        }
    }

    @Override
    protected void onDestroy() {
        cancelAdTimeout();
        mainHandler.removeCallbacksAndMessages(null);
        if (connectivityManager != null && networkCallback != null) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback);
            } catch (Exception ignored) {
            }
            networkCallback = null;
        }
        if (bannerView != null) {
            bannerView.destroy();
            bannerView = null;
        }
        super.onDestroy();
    }
}
