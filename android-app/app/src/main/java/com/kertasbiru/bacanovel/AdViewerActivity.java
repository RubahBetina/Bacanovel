package com.kertasbiru.bacanovel;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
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
import androidx.appcompat.app.AppCompatActivity;

public class AdViewerActivity extends AppCompatActivity {

    public static final String EXTRA_AD_URL = "extra_ad_url";
    private WebView adWebView;
    private ProgressBar progressBar;
    private LinearLayout fallbackBox;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean pageFinishedLoading = false;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String adUrl = getIntent().getStringExtra(EXTRA_AD_URL);
        if (adUrl == null || adUrl.trim().isEmpty()) {
            finish();
            return;
        }

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setBackgroundColor(Color.WHITE);

        // Toolbar atas dengan tombol Tutup (X) yang aman kembali ke novel
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setBackgroundColor(0xFF1D4ED8);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(24, 18, 24, 18);

        TextView closeBtn = new TextView(this);
        closeBtn.setText("✕  Tutup");
        closeBtn.setTextColor(Color.WHITE);
        closeBtn.setTextSize(15);
        closeBtn.setPadding(8, 8, 24, 8);
        closeBtn.setOnClickListener(v -> finish());

        TextView titleView = new TextView(this);
        titleView.setText("Iklan Sponsor");
        titleView.setTextColor(Color.WHITE);
        titleView.setTextSize(14);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        );
        titleView.setLayoutParams(titleParams);

        topBar.addView(closeBtn);
        topBar.addView(titleView);
        container.addView(topBar);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgress(10);
        container.addView(progressBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 8
        ));

        FrameLayout contentHost = new FrameLayout(this);
        contentHost.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        adWebView = new WebView(this);
        WebSettings settings = adWebView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);

        fallbackBox = new LinearLayout(this);
        fallbackBox.setOrientation(LinearLayout.VERTICAL);
        fallbackBox.setGravity(Gravity.CENTER);
        fallbackBox.setPadding(48, 48, 48, 48);
        fallbackBox.setBackgroundColor(0xFFF3F8FE);
        fallbackBox.setVisibility(View.GONE);

        TextView fallbackMsg = new TextView(this);
        fallbackMsg.setText("Halaman iklan butuh waktu lama atau diblokir jaringan.\nKamu tetap bisa kembali ke novel.");
        fallbackMsg.setGravity(Gravity.CENTER);
        fallbackMsg.setTextColor(0xFF162B4D);
        fallbackMsg.setTextSize(14);

        Button backToNovelBtn = new Button(this);
        backToNovelBtn.setText("Tutup & Kembali ke Novel");
        backToNovelBtn.setOnClickListener(v -> finish());

        fallbackBox.addView(fallbackMsg);
        fallbackBox.addView(backToNovelBtn);

        contentHost.addView(adWebView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        contentHost.addView(fallbackBox, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        container.addView(contentHost);
        setContentView(container);

        adWebView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
                if (newProgress >= 100) {
                    progressBar.setVisibility(View.GONE);
                } else {
                    progressBar.setVisibility(View.VISIBLE);
                }
            }
        });

        adWebView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                fallbackBox.setVisibility(View.GONE);
                super.onPageStarted(view, url, favicon);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                pageFinishedLoading = true;
                progressBar.setVisibility(View.GONE);
                super.onPageFinished(view, url);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    progressBar.setVisibility(View.GONE);
                    fallbackBox.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri == null) return false;
                String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase() : "";
                if (!scheme.equals("http") && !scheme.equals("https")) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (Exception ignored) {
                    }
                    return true;
                }
                return false;
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finish();
            }
        });

        // Timeout pengaman 10 detik agar layar putih tidak menggantung tanpa opsi keluar
        handler.postDelayed(() -> {
            if (!pageFinishedLoading && !isFinishing()) {
                progressBar.setVisibility(View.GONE);
                fallbackBox.setVisibility(View.VISIBLE);
            }
        }, 10000);

        adWebView.loadUrl(adUrl);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (adWebView != null) {
            adWebView.destroy();
        }
        super.onDestroy();
    }
}
