package com.reminduntildone.ui;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.reminduntildone.RemindApp;
import com.reminduntildone.data.AttachmentStorage;
import com.reminduntildone.data.ReminderRepository;
import com.reminduntildone.model.Attachment;
import com.reminduntildone.provider.AttachmentFileProvider;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class AttachmentViewerActivity extends Activity {
    public static final String EXTRA_ITEM_ID = "item_id";
    public static final String EXTRA_ATTACHMENT_UUID = "attachment_uuid";

    private Attachment attachment;
    private ReminderRepository repo;

    private ImageView imageView;
    private TextView textContentView;
    private ScrollView textScroll;
    private LinearLayout pdfControls;
    private TextView pdfPageTv;
    private EditText contextEt;

    private ParcelFileDescriptor pdfPfd;
    private PdfRenderer pdfRenderer;
    private int currentPage = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        UiTheme.applyActivityTheme(this, false);
        super.onCreate(savedInstanceState);

        repo = ReminderRepository.getInstance(this);
        long itemId = getIntent().getLongExtra(EXTRA_ITEM_ID, -1L);
        String attUuid = getIntent().getStringExtra(EXTRA_ATTACHMENT_UUID);

        for (Attachment a : repo.getAttachmentsForItem(itemId)) {
            if (a.uuid.equals(attUuid)) {
                attachment = a;
                break;
            }
        }
        if (attachment == null) {
            Toast.makeText(this, "Attachment not found", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        buildUi();
        loadContent();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            if (pdfRenderer != null) pdfRenderer.close();
            if (pdfPfd != null) pdfPfd.close();
        } catch (Exception ignored) {
        }
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiTheme.bgScreen(this));
        root.setFitsSystemWindows(true);

        // Top Bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(UiTheme.bgBar(this));
        int hPad = UiTheme.dp(this, 14);
        topBar.setPadding(hPad, UiTheme.dp(this, 12), hPad, UiTheme.dp(this, 12));

        TextView backBtn = new TextView(this);
        backBtn.setText("Back");
        backBtn.setTextSize(15f);
        backBtn.setTypeface(Typeface.DEFAULT_BOLD);
        backBtn.setTextColor(UiTheme.primary(this));
        backBtn.setPadding(0, UiTheme.dp(this, 4), UiTheme.dp(this, 12), UiTheme.dp(this, 4));
        backBtn.setOnClickListener(v -> finish());
        topBar.addView(backBtn);

        TextView titleTv = new TextView(this);
        titleTv.setText(attachment.displayName);
        titleTv.setTextSize(15.5f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setTextColor(UiTheme.textPrimary(this));
        titleTv.setSingleLine(true);
        topBar.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView extBtn = new TextView(this);
        extBtn.setText("External App");
        extBtn.setTextSize(12.5f);
        extBtn.setTypeface(Typeface.DEFAULT_BOLD);
        extBtn.setTextColor(UiTheme.primary(this));
        extBtn.setBackground(UiTheme.rippleCard(this, UiTheme.primarySoft(this), 0, 10));
        extBtn.setPadding(UiTheme.dp(this, 10), UiTheme.dp(this, 6), UiTheme.dp(this, 10), UiTheme.dp(this, 6));
        extBtn.setOnClickListener(v -> AttachmentOpener.openExternal(this, attachment));
        topBar.addView(extBtn);
        root.addView(topBar);

        // Viewer body
        android.widget.FrameLayout viewerFrame = new android.widget.FrameLayout(this);
        imageView = new ImageView(this);
        imageView.setAdjustViewBounds(true);
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imageView.setPadding(hPad, hPad, hPad, hPad);
        imageView.setVisibility(View.GONE);
        viewerFrame.addView(imageView, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        textScroll = new ScrollView(this);
        textScroll.setVisibility(View.GONE);
        textContentView = new TextView(this);
        textContentView.setTextSize(14f);
        textContentView.setTextColor(UiTheme.textPrimary(this));
        textContentView.setTextIsSelectable(true);
        textContentView.setPadding(hPad, hPad, hPad, hPad);
        textScroll.addView(textContentView);
        viewerFrame.addView(textScroll, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        root.addView(viewerFrame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // PDF page navigation bar
        pdfControls = new LinearLayout(this);
        pdfControls.setOrientation(LinearLayout.HORIZONTAL);
        pdfControls.setGravity(Gravity.CENTER);
        pdfControls.setBackgroundColor(UiTheme.bgBar(this));
        pdfControls.setPadding(hPad, UiTheme.dp(this, 8), hPad, UiTheme.dp(this, 8));
        pdfControls.setVisibility(View.GONE);

        TextView prevBtn = makeNavChip("Prev", v -> showPdfPage(currentPage - 1));
        pdfPageTv = new TextView(this);
        pdfPageTv.setTextSize(13f);
        pdfPageTv.setTypeface(Typeface.DEFAULT_BOLD);
        pdfPageTv.setTextColor(UiTheme.textPrimary(this));
        pdfPageTv.setPadding(UiTheme.dp(this, 16), 0, UiTheme.dp(this, 16), 0);
        TextView nextBtn = makeNavChip("Next", v -> showPdfPage(currentPage + 1));
        TextView markPageBtn = makeNavChip("Use Page #", v -> {
            contextEt.setText("Page " + (currentPage + 1));
        });

        pdfControls.addView(prevBtn);
        pdfControls.addView(pdfPageTv);
        pdfControls.addView(nextBtn);
        pdfControls.addView(markPageBtn);
        root.addView(pdfControls);

        // Pinned "Where I left off" bar
        LinearLayout ctxBar = new LinearLayout(this);
        ctxBar.setOrientation(LinearLayout.HORIZONTAL);
        ctxBar.setGravity(Gravity.CENTER_VERTICAL);
        ctxBar.setBackgroundColor(UiTheme.bgCard(this));
        ctxBar.setPadding(hPad, UiTheme.dp(this, 10), hPad, UiTheme.dp(this, 12));

        contextEt = new EditText(this);
        contextEt.setHint("Where I left off (e.g., Page 4, section 2)...");
        contextEt.setText(attachment.contextNote != null ? attachment.contextNote : "");
        contextEt.setTextSize(13.5f);
        contextEt.setTextColor(UiTheme.textPrimary(this));
        contextEt.setHintTextColor(UiTheme.textMuted(this));
        ctxBar.addView(contextEt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView saveCtxBtn = new TextView(this);
        saveCtxBtn.setText("Save Note");
        saveCtxBtn.setTextSize(13f);
        saveCtxBtn.setTypeface(Typeface.DEFAULT_BOLD);
        saveCtxBtn.setTextColor(0xFFFFFFFF);
        saveCtxBtn.setBackground(UiTheme.rippleCard(this, UiTheme.teal(this), 0, 10));
        saveCtxBtn.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 8), UiTheme.dp(this, 12), UiTheme.dp(this, 8));
        saveCtxBtn.setOnClickListener(v -> {
            attachment.contextNote = contextEt.getText().toString().trim();
            repo.saveAttachment(attachment);
            Intent i = new Intent(RemindApp.ACTION_DATA_CHANGED);
            i.setPackage(getPackageName());
            sendBroadcast(i);
            Toast.makeText(this, "Context note saved", Toast.LENGTH_SHORT).show();
        });
        ctxBar.addView(saveCtxBtn);
        root.addView(ctxBar);

        setContentView(root);
    }

    private TextView makeNavChip(String label, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(12.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(UiTheme.primary(this));
        tv.setBackground(UiTheme.rippleCard(this, UiTheme.primarySoft(this), 0, 10));
        tv.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 6), UiTheme.dp(this, 12), UiTheme.dp(this, 6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = UiTheme.dp(this, 6);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(click);
        return tv;
    }

    private Uri resolveUri() {
        if (attachment.type == Attachment.Type.INTERNAL_COPY) {
            return AttachmentFileProvider.uriForStoredName(attachment.uriOrPath);
        }
        return Uri.parse(attachment.uriOrPath);
    }

    private void loadContent() {
        String mime = attachment.mimeType != null ? attachment.mimeType.toLowerCase() : "";
        String name = attachment.displayName != null ? attachment.displayName.toLowerCase() : "";

        try {
            if (mime.startsWith("image/") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png")) {
                try (InputStream is = openStream()) {
                    Bitmap bmp = BitmapFactory.decodeStream(is);
                    if (bmp != null) {
                        imageView.setImageBitmap(bmp);
                        imageView.setVisibility(View.VISIBLE);
                        return;
                    }
                }
            } else if (mime.equals("application/pdf") || name.endsWith(".pdf")) {
                if (attachment.type == Attachment.Type.INTERNAL_COPY) {
                    File f = AttachmentStorage.getInternalFile(this, attachment.uriOrPath);
                    if (f != null && f.exists()) {
                        pdfPfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
                    }
                } else {
                    pdfPfd = getContentResolver().openFileDescriptor(resolveUri(), "r");
                }
                if (pdfPfd != null) {
                    pdfRenderer = new PdfRenderer(pdfPfd);
                    if (pdfRenderer.getPageCount() > 0) {
                        imageView.setVisibility(View.VISIBLE);
                        pdfControls.setVisibility(View.VISIBLE);
                        showPdfPage(0);
                        return;
                    }
                }
            } else if (mime.startsWith("text/") || name.endsWith(".txt") || name.endsWith(".md") || name.endsWith(".json")) {
                StringBuilder sb = new StringBuilder();
                try (InputStream is = openStream();
                     BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null && sb.length() < 200_000) {
                        sb.append(line).append('\n');
                    }
                }
                textContentView.setText(sb.toString());
                textScroll.setVisibility(View.VISIBLE);
                return;
            }
        } catch (Exception e) {
            Toast.makeText(this, "Preview unavailable, opening externally...", Toast.LENGTH_SHORT).show();
        }
        AttachmentOpener.openExternal(this, attachment);
        finish();
    }

    private InputStream openStream() throws Exception {
        if (attachment.type == Attachment.Type.INTERNAL_COPY) {
            File f = AttachmentStorage.getInternalFile(this, attachment.uriOrPath);
            if (f == null || !f.exists()) throw new IllegalStateException("File missing");
            return new java.io.FileInputStream(f);
        }
        return getContentResolver().openInputStream(resolveUri());
    }

    private void showPdfPage(int index) {
        if (pdfRenderer == null) return;
        int total = pdfRenderer.getPageCount();
        if (index < 0 || index >= total) return;
        currentPage = index;
        try (PdfRenderer.Page page = pdfRenderer.openPage(index)) {
            int width = Math.max(800, page.getWidth() * 2);
            int height = Math.max(1000, page.getHeight() * 2);
            Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            bmp.eraseColor(0xFFFFFFFF);
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            imageView.setImageBitmap(bmp);
            pdfPageTv.setText("Page " + (currentPage + 1) + " / " + total);
        }
    }
}
