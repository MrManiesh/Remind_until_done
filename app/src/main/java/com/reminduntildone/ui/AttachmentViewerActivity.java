package com.reminduntildone.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.pdf.PdfRenderer;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import com.reminduntildone.R;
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
import java.util.Locale;

public class AttachmentViewerActivity extends Activity {
    public static final String EXTRA_ITEM_ID = "item_id";
    public static final String EXTRA_ATTACHMENT_UUID = "attachment_uuid";

    private Attachment attachment;
    private ReminderRepository repo;

    private ImageView imageView;
    private VideoView videoView;
    private LinearLayout audioPlayerCard;
    private TextView audioPlayBtn;
    private SeekBar audioSeekBar;
    private TextView audioTimeTv;
    private TextView textContentView;
    private ScrollView textScroll;
    private LinearLayout pdfControls;
    private TextView pdfPageTv;
    private EditText contextEt;

    private ParcelFileDescriptor pdfPfd;
    private PdfRenderer pdfRenderer;
    private int currentPage = 0;

    private MediaPlayer mediaPlayer;
    private final Handler audioHandler = new Handler(Looper.getMainLooper());
    private boolean userSeeking = false;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.wrap(newBase));
    }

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
            finish();
            return;
        }

        buildUi();
        loadContent();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        audioHandler.removeCallbacksAndMessages(null);
        try {
            if (mediaPlayer != null) {
                if (mediaPlayer.isPlaying()) mediaPlayer.stop();
                mediaPlayer.release();
                mediaPlayer = null;
            }
            if (videoView != null) videoView.stopPlayback();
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

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(UiTheme.bgBar(this));
        int hPad = UiTheme.dp(this, 14);
        topBar.setPadding(hPad, UiTheme.dp(this, 12), hPad, UiTheme.dp(this, 12));

        TextView backBtn = new TextView(this);
        backBtn.setText(R.string.btn_back);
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
        extBtn.setText(R.string.viewer_external);
        extBtn.setTextSize(12.5f);
        extBtn.setTypeface(Typeface.DEFAULT_BOLD);
        extBtn.setTextColor(UiTheme.primary(this));
        extBtn.setBackground(UiTheme.rippleCard(this, UiTheme.primarySoft(this), 0, 10));
        extBtn.setPadding(UiTheme.dp(this, 10), UiTheme.dp(this, 6), UiTheme.dp(this, 10), UiTheme.dp(this, 6));
        extBtn.setOnClickListener(v -> AttachmentOpener.openExternal(this, attachment));
        topBar.addView(extBtn);
        root.addView(topBar);

        android.widget.FrameLayout viewerFrame = new android.widget.FrameLayout(this);

        imageView = new ImageView(this);
        imageView.setAdjustViewBounds(true);
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imageView.setPadding(hPad, hPad, hPad, hPad);
        imageView.setVisibility(View.GONE);
        viewerFrame.addView(imageView, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        videoView = new VideoView(this);
        videoView.setVisibility(View.GONE);
        android.widget.FrameLayout.LayoutParams vLp = new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        vLp.gravity = Gravity.CENTER;
        viewerFrame.addView(videoView, vLp);

        audioPlayerCard = new LinearLayout(this);
        audioPlayerCard.setOrientation(LinearLayout.VERTICAL);
        audioPlayerCard.setGravity(Gravity.CENTER);
        audioPlayerCard.setPadding(UiTheme.dp(this, 24), UiTheme.dp(this, 24), UiTheme.dp(this, 24), UiTheme.dp(this, 24));
        audioPlayerCard.setVisibility(View.GONE);

        LinearLayout innerAudio = new LinearLayout(this);
        innerAudio.setOrientation(LinearLayout.VERTICAL);
        innerAudio.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCard(this), UiTheme.borderSubtle(this), 18));
        int ap = UiTheme.dp(this, 18);
        innerAudio.setPadding(ap, ap, ap, ap);

        TextView audioTitleTv = new TextView(this);
        audioTitleTv.setText(attachment.displayName);
        audioTitleTv.setTextSize(15f);
        audioTitleTv.setTypeface(Typeface.DEFAULT_BOLD);
        audioTitleTv.setTextColor(UiTheme.textPrimary(this));
        innerAudio.addView(audioTitleTv);

        audioTimeTv = new TextView(this);
        audioTimeTv.setText("00:00 / 00:00");
        audioTimeTv.setTextSize(13f);
        audioTimeTv.setTextColor(UiTheme.textSecondary(this));
        LinearLayout.LayoutParams atp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        atp.topMargin = UiTheme.dp(this, 8);
        innerAudio.addView(audioTimeTv, atp);

        audioSeekBar = new SeekBar(this);
        LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbp.topMargin = UiTheme.dp(this, 12);
        sbp.bottomMargin = UiTheme.dp(this, 12);
        innerAudio.addView(audioSeekBar, sbp);

        audioPlayBtn = new TextView(this);
        audioPlayBtn.setText(R.string.player_play);
        audioPlayBtn.setGravity(Gravity.CENTER);
        audioPlayBtn.setTextSize(15f);
        audioPlayBtn.setTypeface(Typeface.DEFAULT_BOLD);
        audioPlayBtn.setTextColor(0xFFFFFFFF);
        audioPlayBtn.setBackground(UiTheme.rippleCard(this, UiTheme.primary(this), 0, 12));
        audioPlayBtn.setPadding(UiTheme.dp(this, 16), UiTheme.dp(this, 11), UiTheme.dp(this, 16), UiTheme.dp(this, 11));
        audioPlayBtn.setOnClickListener(v -> toggleAudioPlayback());
        innerAudio.addView(audioPlayBtn);
        audioPlayerCard.addView(innerAudio, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        viewerFrame.addView(audioPlayerCard, new android.widget.FrameLayout.LayoutParams(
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

        pdfControls = new LinearLayout(this);
        pdfControls.setOrientation(LinearLayout.HORIZONTAL);
        pdfControls.setGravity(Gravity.CENTER);
        pdfControls.setBackgroundColor(UiTheme.bgBar(this));
        pdfControls.setPadding(hPad, UiTheme.dp(this, 8), hPad, UiTheme.dp(this, 8));
        pdfControls.setVisibility(View.GONE);

        TextView prevBtn = makeNavChip(getString(R.string.viewer_prev), v -> showPdfPage(currentPage - 1));
        pdfPageTv = new TextView(this);
        pdfPageTv.setTextSize(13f);
        pdfPageTv.setTypeface(Typeface.DEFAULT_BOLD);
        pdfPageTv.setTextColor(UiTheme.textPrimary(this));
        pdfPageTv.setPadding(UiTheme.dp(this, 16), 0, UiTheme.dp(this, 16), 0);
        TextView nextBtn = makeNavChip(getString(R.string.viewer_next), v -> showPdfPage(currentPage + 1));
        TextView markPageBtn = makeNavChip(getString(R.string.viewer_use_page), v ->
                contextEt.setText("Page " + (currentPage + 1)));

        pdfControls.addView(prevBtn);
        pdfControls.addView(pdfPageTv);
        pdfControls.addView(nextBtn);
        pdfControls.addView(markPageBtn);
        root.addView(pdfControls);

        LinearLayout ctxBar = new LinearLayout(this);
        ctxBar.setOrientation(LinearLayout.HORIZONTAL);
        ctxBar.setGravity(Gravity.CENTER_VERTICAL);
        ctxBar.setBackgroundColor(UiTheme.bgCard(this));
        ctxBar.setPadding(hPad, UiTheme.dp(this, 10), hPad, UiTheme.dp(this, 12));

        contextEt = new EditText(this);
        contextEt.setHint(R.string.viewer_ctx_hint);
        contextEt.setText(attachment.contextNote != null ? attachment.contextNote : "");
        contextEt.setTextSize(13.5f);
        contextEt.setTextColor(UiTheme.textPrimary(this));
        contextEt.setHintTextColor(UiTheme.textMuted(this));
        ctxBar.addView(contextEt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView saveCtxBtn = new TextView(this);
        saveCtxBtn.setText(R.string.viewer_save_note);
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
            Toast.makeText(this, getString(R.string.toast_ctx_saved), Toast.LENGTH_SHORT).show();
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
        try {
            if (AttachmentStorage.isImage(attachment)) {
                try (InputStream is = openStream()) {
                    Bitmap bmp = BitmapFactory.decodeStream(is);
                    if (bmp != null) {
                        imageView.setImageBitmap(bmp);
                        imageView.setVisibility(View.VISIBLE);
                        return;
                    }
                }
            } else if (AttachmentStorage.isVideo(attachment)) {
                videoView.setVisibility(View.VISIBLE);
                MediaController mc = new MediaController(this);
                mc.setAnchorView(videoView);
                videoView.setMediaController(mc);
                if (attachment.type == Attachment.Type.INTERNAL_COPY) {
                    File f = AttachmentStorage.getInternalFile(this, attachment.uriOrPath);
                    if (f == null || !f.exists()) throw new IllegalStateException("Video missing");
                    videoView.setVideoPath(f.getAbsolutePath());
                } else {
                    videoView.setVideoURI(resolveUri());
                }
                videoView.setOnPreparedListener(mp -> videoView.start());
                return;
            } else if (AttachmentStorage.isAudio(attachment)) {
                audioPlayerCard.setVisibility(View.VISIBLE);
                initAudioPlayer();
                return;
            } else if (AttachmentStorage.isPdf(attachment)) {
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
            } else if (AttachmentStorage.isText(attachment)) {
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
        } catch (Exception ignored) {
        }
        AttachmentOpener.openExternal(this, attachment);
        finish();
    }

    private void initAudioPlayer() throws Exception {
        mediaPlayer = new MediaPlayer();
        if (attachment.type == Attachment.Type.INTERNAL_COPY) {
            File f = AttachmentStorage.getInternalFile(this, attachment.uriOrPath);
            if (f == null || !f.exists()) throw new IllegalStateException("Audio missing");
            mediaPlayer.setDataSource(f.getAbsolutePath());
        } else {
            mediaPlayer.setDataSource(this, resolveUri());
        }
        mediaPlayer.prepare();
        int dur = Math.max(1, mediaPlayer.getDuration());
        audioSeekBar.setMax(dur);
        audioTimeTv.setText("00:00 / " + fmtMs(dur));
        mediaPlayer.setOnCompletionListener(mp -> {
            audioPlayBtn.setText(R.string.player_play);
            audioSeekBar.setProgress(0);
            audioTimeTv.setText("00:00 / " + fmtMs(dur));
        });
        audioSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && mediaPlayer != null) {
                    audioTimeTv.setText(fmtMs(progress) + " / " + fmtMs(dur));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { userSeeking = true; }
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                userSeeking = false;
                if (mediaPlayer != null) mediaPlayer.seekTo(seekBar.getProgress());
            }
        });
        audioHandler.post(new Runnable() {
            @Override
            public void run() {
                if (mediaPlayer != null) {
                    if (!userSeeking && mediaPlayer.isPlaying()) {
                        int pos = mediaPlayer.getCurrentPosition();
                        audioSeekBar.setProgress(pos);
                        audioTimeTv.setText(fmtMs(pos) + " / " + fmtMs(dur));
                    }
                    audioHandler.postDelayed(this, 250L);
                }
            }
        });
    }

    private void toggleAudioPlayback() {
        if (mediaPlayer == null) return;
        if (mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
            audioPlayBtn.setText(R.string.player_play);
        } else {
            mediaPlayer.start();
            audioPlayBtn.setText(R.string.player_pause);
        }
    }

    private String fmtMs(int ms) {
        int secs = Math.max(0, ms / 1000);
        return String.format(Locale.US, "%02d:%02d", secs / 60, secs % 60);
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
            pdfPageTv.setText((currentPage + 1) + " / " + total);
        }
    }
}
