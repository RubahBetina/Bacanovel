package com.kertasbiru.bacanovel;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;

import androidx.activity.OnBackPressedCallback;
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

    private WebView webView;
    private ProgressBar progressBar;
    private FrameLayout bannerContainer;
    private BannerView bannerView;
    private Uri appBaseUri;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private String unityGameId;
    private String unityAdUnitId;
    private String unityBannerUnitId;
    private boolean unityTestMode;
    private boolean unityInitialized = false;
    private boolean unityAdReady = false;
    private boolean unityAdLoading = false;
    private boolean bannerLoaded = false;
    private boolean bannerShouldShow = true;
    private String pendingChapterId = null;
    private String activeAdChapterId = null;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Kunci anti-screenshot & anti-rekam layar di level OS Android
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
        );

        super.onCreate(savedInstanceState);

        String appUrl = getString(R.string.kertasbiru_url).trim();
        appBaseUri = Uri.parse(appUrl);
        unityGameId = getString(R.string.unity_game_id).trim();
        unityAdUnitId = getString(R.string.unity_ad_unit_id).trim();
        unityBannerUnitId = getString(R.string.unity_banner_unit_id).trim();
        unityTestMode = getResources().getBoolean(R.bool.unity_test_mode);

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

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);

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
                progressBar.setVisibility(View.VISIBLE);
                super.onPageStarted(view, url, favicon);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                progressBar.setVisibility(View.GONE);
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
            webView.loadUrl(appUrl);
        }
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
                        mainHandler.removeCallbacksAndMessages(null);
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
                        mainHandler.removeCallbacksAndMessages(null);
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

                mainHandler.removeCallbacksAndMessages(null);
                mainHandler.postDelayed(() -> {
                    if (pendingChapterId != null) {
                        String timedOutChapter = pendingChapterId;
                        pendingChapterId = null;
                        notifyJsAdResult(
                                timedOutChapter,
                                false,
                                "Iklan video butuh waktu terlalu lama atau belum tersedia. Silakan coba lagi."
                        );
                    }
                }, 7000);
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
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) {
            webView.saveState(outState);
        }
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        if (bannerView != null) {
            bannerView.destroy();
            bannerView = null;
        }
        super.onDestroy();
    }
}
