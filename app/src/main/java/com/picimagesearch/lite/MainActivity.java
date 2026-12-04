package com.picimagesearch.lite;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.graphics.Typeface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URI;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    private static final int PICK_IMAGE = 41;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView status;
    private Button choose;
    private ProgressBar progress;
    private Uri selectedImage;
    private View mainView;
    private WebView productWebView;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(28, 36, 28, 24);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(0xFFF7F8FA);

        TextView title = new TextView(this);
        title.setText("Image Product Finder");
        title.setTextSize(25);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(0xFF172033);
        root.addView(title);

        TextView intro = new TextView(this);
        intro.setText("ابحث بصورة على الإنترنت، ثم جرّب روابط المنتجات الموجودة على AliExpress.");
        intro.setTextSize(16);
        intro.setTextColor(0xFF465064);
        intro.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, -2);
        ip.topMargin = 18;
        root.addView(intro, ip);

        choose = new Button(this);
        choose.setText("اختيار صورة والبحث");
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.topMargin = 28;
        root.addView(choose, cp);
        choose.setOnClickListener(v -> pickImage());

        progress = new ProgressBar(this);
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, -2);
        pp.topMargin = 22;
        root.addView(progress, pp);

        status = new TextView(this);
        status.setText("اختر صورة منتج للبدء.");
        status.setTextSize(15);
        status.setTextColor(0xFF263247);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = 22;
        root.addView(status, sp);
        mainView = root;
        setContentView(root);
    }

    private void pickImage() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i, PICK_IMAGE);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_IMAGE && resultCode == RESULT_OK && data != null) {
            selectedImage = data.getData();
            if (selectedImage != null) search(selectedImage);
        }
    }

    private void search(Uri image) {
        choose.setEnabled(false);
        progress.setVisibility(View.VISIBLE);
        status.setText("جارٍ رفع الصورة إلى محرك البحث...");
        worker.execute(() -> {
            try {
                SearchResult result = yandexSearch(image);
                List<String> products = new ArrayList<>();
                for (String candidate : result.aliexpressUrls) {
                    if (isProductUrl(candidate) && isProductReachable(candidate)
                            && !products.contains(candidate)) products.add(candidate);
                }
                final List<String> foundProducts = products;
                runOnUiThread(() -> {
                    progress.setVisibility(View.GONE);
                    choose.setEnabled(true);
                    if (!foundProducts.isEmpty()) showProductLinks(foundProducts);
                    else status.setText("لم يتم العثور على روابط منتجات صالحة على AliExpress.");
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    progress.setVisibility(View.GONE);
                    choose.setEnabled(true);
                    status.setText("تعذّر إكمال البحث: " + safeMessage(e) + "\nقد يمنع محرك البحث الطلبات الآلية أحيانًا.");
                });
            }
        });
    }

    private static class SearchResult {
        String resultsPage;
        Set<String> aliexpressUrls = new LinkedHashSet<>();
    }

    private SearchResult yandexSearch(Uri image) throws Exception {
        String boundary = "----PicImageSearchBoundary7MA4YWxk";
        HttpURLConnection c = (HttpURLConnection) new URL("https://yandex.com/images/search?rpt=imageview&cbir_page=sites").openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(25000);
        c.setReadTimeout(35000);
        c.setInstanceFollowRedirects(true);
        c.setDoOutput(true);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/125.0 Mobile Safari/537.36");
        c.setRequestProperty("Accept", "text/html,application/xhtml+xml");
        c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
        byte[] imageBytes = makeUploadImage(image);
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        write(body, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"prg\"\r\n\r\n1\r\n");
        write(body, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"upfile\"; filename=\"search.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n");
        body.write(imageBytes);
        write(body, "\r\n--" + boundary + "--\r\n");
        byte[] requestBody = body.toByteArray();
        c.setFixedLengthStreamingMode(requestBody.length);
        try (OutputStream out = c.getOutputStream()) {
            out.write(requestBody);
            out.flush();
        }
        int code = c.getResponseCode();
        InputStream stream = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String html = readAll(stream);
        SearchResult result = new SearchResult();
        result.resultsPage = c.getURL().toString();
        Matcher m = Pattern.compile("https?://[^\\\"'<>\\s]+", Pattern.CASE_INSENSITIVE).matcher(html);
        while (m.find()) {
            String u = decode(m.group());
            if (isAliExpress(u) && isProductUrl(u)) result.aliexpressUrls.add(cleanUrl(u));
        }
        Matcher href = Pattern.compile("href=[\\\"']([^\\\"']+)[\\\"']", Pattern.CASE_INSENSITIVE).matcher(html);
        while (href.find()) {
            String u = decode(href.group(1));
            if (u.startsWith("//")) u = "https:" + u;
            if (u.startsWith("http") && isAliExpress(u) && isProductUrl(u)) result.aliexpressUrls.add(cleanUrl(u));
        }
        c.disconnect();
        if (code >= 400 && html.isEmpty()) throw new Exception("Yandex HTTP " + code);
        return result;
    }

    // Resize and recompress uploads so large camera photos do not trigger HTTP 413.
    private byte[] makeUploadImage(Uri image) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(image)) {
            if (in == null) throw new Exception("تعذرت قراءة الصورة");
            BitmapFactory.decodeStream(in, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0)
            throw new Exception("صيغة الصورة غير مدعومة");
        int sample = 1;
        while (Math.max(bounds.outWidth / sample, bounds.outHeight / sample) > 1400)
            sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        Bitmap bitmap;
        try (InputStream in = getContentResolver().openInputStream(image)) {
            if (in == null) throw new Exception("تعذرت قراءة الصورة");
            bitmap = BitmapFactory.decodeStream(in, null, options);
        }
        if (bitmap == null) throw new Exception("تعذر تجهيز الصورة");
        try {
            int quality = 82;
            ByteArrayOutputStream compressed = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, compressed);
            while (compressed.size() > 1200 * 1024 && quality > 48) {
                quality -= 8;
                compressed.reset();
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, compressed);
            }
            return compressed.toByteArray();
        } finally {
            bitmap.recycle();
        }
    }

    private boolean isProductUrl(String candidate) {
        try {
            URI uri = new URI(candidate);
            String host = uri.getHost();
            String path = uri.getPath();
            return host != null && (host.equalsIgnoreCase("aliexpress.com")
                    || host.toLowerCase().endsWith(".aliexpress.com"))
                    && path != null && (path.contains("/item/") || path.matches(".*/i/[0-9]+[.]html"));
        } catch (Exception ignored) { return false; }
    }

    // Show only verified AliExpress product URLs; hide search and category pages.
    private void showProductLinks(List<String> urls) {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(24, 28, 24, 20);
        page.setBackgroundColor(0xFFF7F8FA);

        TextView heading = new TextView(this);
        heading.setText("روابط المنتجات على AliExpress");
        heading.setTextSize(20);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setTextColor(0xFF172033);
        page.addView(heading);

        ScrollView scroll = new ScrollView(this);
        LinearLayout links = new LinearLayout(this);
        links.setOrientation(LinearLayout.VERTICAL);
        for (String url : urls) {
            TextView link = new TextView(this);
            link.setText(url);
            link.setTextSize(14);
            link.setTextColor(0xFF1267B2);
            link.setTextIsSelectable(true);
            link.setPadding(12, 16, 12, 16);
            links.addView(link, new LinearLayout.LayoutParams(-1, -2));
            link.setOnClickListener(v -> open(url));
            View separator = new View(this);
            separator.setBackgroundColor(0xFFD9DEE7);
            links.addView(separator, new LinearLayout.LayoutParams(-1, 1));
        }
        scroll.addView(links);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        Button back = new Button(this);
        back.setText("بحث عن صورة أخرى");
        page.addView(back, new LinearLayout.LayoutParams(-1, -2));
        back.setOnClickListener(v -> setContentView(mainView));
        setContentView(page);
    }

    private boolean isProductReachable(String candidate) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(candidate).openConnection();
            c.setRequestMethod("GET");
            c.setInstanceFollowRedirects(true);
            c.setConnectTimeout(12000);
            c.setReadTimeout(15000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/125.0 Mobile Safari/537.36");
            int code = c.getResponseCode();
            String finalUrl = c.getURL().toString();
            c.disconnect();
            return code >= 200 && code < 400 && isAliExpress(finalUrl)
                    && (finalUrl.contains("/item/") || finalUrl.matches(".*/i/\\d+\\.html.*"));
        } catch (Exception ignored) { return false; }
    }

    private static boolean isAliExpress(String u) {
        try {
            String host = new URI(u).getHost();
            return host != null && (host.equalsIgnoreCase("aliexpress.com")
                    || host.toLowerCase().endsWith(".aliexpress.com"));
        } catch (Exception ignored) { return false; }
    }

    private static String cleanUrl(String u) {
        return u.replace("&amp;", "&").replace("\\u0026", "&").replaceAll("[),.;]+$", "");
    }
    private static String decode(String s) {
        return s.replace("&amp;", "&").replace("\\u003d", "=").replace("\\u0026", "&")
                .replace("\\/", "/").replace("&quot;", "\"").replace("&#39;", "'");
    }
    private static void write(OutputStream out, String s) throws Exception { out.write(s.getBytes("UTF-8")); }
    private static String readAll(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int n;
        while ((n = in.read(buf)) != -1) b.write(buf, 0, n);
        return b.toString("UTF-8");
    }
    private static String safeMessage(Exception e) {
        String m = e.getMessage(); return m == null ? e.getClass().getSimpleName() : m;
    }
    // Keep product pages inside the app instead of launching an external browser.
    private void open(String url) {
        try {
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setBackgroundColor(0xFFFFFFFF);

            Button back = new Button(this);
            back.setText("رجوع إلى البحث");
            page.addView(back, new LinearLayout.LayoutParams(-1, -2));

            productWebView = new WebView(this);
            productWebView.getSettings().setJavaScriptEnabled(true);
            productWebView.getSettings().setDomStorageEnabled(true);
            productWebView.getSettings().setLoadWithOverviewMode(true);
            productWebView.getSettings().setUseWideViewPort(true);
            productWebView.setWebViewClient(new WebViewClient());
            productWebView.setWebChromeClient(new WebChromeClient());
            page.addView(productWebView, new LinearLayout.LayoutParams(-1, 0, 1));

            back.setOnClickListener(v -> {
                if (productWebView != null) {
                    productWebView.stopLoading();
                    productWebView.destroy();
                    productWebView = null;
                }
                setContentView(mainView);
            });

            setContentView(page);
            productWebView.loadUrl(url);
        } catch (Exception e) {
            status.setText("تعذّر فتح صفحة المنتج داخل التطبيق: " + safeMessage(e));
            setContentView(mainView);
        }
    }

    @Override public void onBackPressed() {
        if (productWebView != null && productWebView.canGoBack()) {
            productWebView.goBack();
        } else if (productWebView != null) {
            productWebView.stopLoading();
            productWebView.destroy();
            productWebView = null;
            setContentView(mainView);
        } else {
            super.onBackPressed();
        }
    }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }
}
