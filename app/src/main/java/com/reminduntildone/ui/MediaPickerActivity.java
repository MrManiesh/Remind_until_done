package com.reminduntildone.ui;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.LruCache;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.reminduntildone.R;
import com.reminduntildone.provider.AttachmentFileProvider;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MediaPickerActivity extends Activity {
    public static final String EXTRA_RESULT_URI = "result_uri";
    public static final String EXTRA_CAPTURE_PATH = "capture_path";
    public static final String EXTRA_CAPTURE_MIME = "capture_mime";

    private static final int REQ_CAMERA_PHOTO = 4001;
    private static final int REQ_CAMERA_VIDEO = 4002;
    private static final int REQ_SYSTEM_ALBUMS = 4003;
    private static final int REQ_GALLERY_PERM = 4004;

    private static final class MediaItem {
        final long id;
        final Uri uri;
        final boolean isVideo;
        final long durationMs;

        MediaItem(long id, Uri uri, boolean isVideo, long durationMs) {
            this.id = id;
            this.uri = uri;
            this.isVideo = isVideo;
            this.durationMs = durationMs;
        }
    }

    private final List<MediaItem> mediaList = new ArrayList<>();
    private final LruCache<Long, Bitmap> thumbCache = new LruCache<>(80);
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private GridView gridView;
    private LinearLayout permCard;
    private TextView emptyTv;
    private MediaAdapter adapter;

    private File pendingCaptureFile;
    private String pendingCaptureMime;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        UiTheme.applyActivityTheme(this, true);
        super.onCreate(savedInstanceState);
        buildUi();
        refreshGalleryState();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    private void buildUi() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setGravity(Gravity.BOTTOM);
        outer.setPadding(UiTheme.dp(this, 10), UiTheme.dp(this, 48), UiTheme.dp(this, 10), UiTheme.dp(this, 10));

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCard(this), UiTheme.borderSubtle(this), 22));
        int p = UiTheme.dp(this, 14);
        sheet.setPadding(p, UiTheme.dp(this, 12), p, p);

        // Top handle
        View handle = new View(this);
        handle.setBackground(UiTheme.cardDrawable(this, UiTheme.textMuted(this), 0, 3));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(UiTheme.dp(this, 40), UiTheme.dp(this, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = UiTheme.dp(this, 10);
        sheet.addView(handle, hlp);

        // Header row
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView titleTv = new TextView(this);
        titleTv.setText(R.string.media_picker_title);
        titleTv.setTextSize(17f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setTextColor(UiTheme.textPrimary(this));
        header.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView cancelBtn = new TextView(this);
        cancelBtn.setText(R.string.btn_cancel);
        cancelBtn.setTextSize(14f);
        cancelBtn.setTextColor(UiTheme.textSecondary(this));
        cancelBtn.setPadding(UiTheme.dp(this, 10), UiTheme.dp(this, 4), UiTheme.dp(this, 4), UiTheme.dp(this, 4));
        cancelBtn.setOnClickListener(v -> finish());
        header.addView(cancelBtn);
        sheet.addView(header);

        // Telegram-style Camera action row (Take Photo + Record Video)
        LinearLayout camRow = new LinearLayout(this);
        camRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams crp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        crp.topMargin = UiTheme.dp(this, 12);
        crp.bottomMargin = UiTheme.dp(this, 12);

        TextView photoCamBtn = makeCameraTile(
                getString(R.string.media_take_photo),
                UiTheme.primarySoft(this),
                UiTheme.primary(this),
                v -> launchCamera(false)
        );
        TextView videoCamBtn = makeCameraTile(
                getString(R.string.media_record_video),
                UiTheme.tealSoft(this),
                UiTheme.teal(this),
                v -> launchCamera(true)
        );

        LinearLayout.LayoutParams tile1Lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tile1Lp.rightMargin = UiTheme.dp(this, 8);
        camRow.addView(photoCamBtn, tile1Lp);
        camRow.addView(videoCamBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheet.addView(camRow, crp);

        // Permission card (shown if gallery permission not yet granted)
        permCard = new LinearLayout(this);
        permCard.setOrientation(LinearLayout.VERTICAL);
        permCard.setGravity(Gravity.CENTER);
        permCard.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCardAlt(this), UiTheme.borderSubtle(this), 14));
        permCard.setPadding(p, p, p, p);
        permCard.setVisibility(View.GONE);

        TextView permTv = new TextView(this);
        permTv.setText(R.string.media_grant_gallery);
        permTv.setTextSize(13f);
        permTv.setTextColor(UiTheme.textSecondary(this));
        permTv.setGravity(Gravity.CENTER);
        permCard.addView(permTv);

        TextView grantBtn = new TextView(this);
        grantBtn.setText(R.string.media_btn_grant);
        grantBtn.setTextSize(13f);
        grantBtn.setTypeface(Typeface.DEFAULT_BOLD);
        grantBtn.setTextColor(0xFFFFFFFF);
        grantBtn.setBackground(UiTheme.rippleCard(this, UiTheme.primary(this), 0, 10));
        grantBtn.setPadding(UiTheme.dp(this, 16), UiTheme.dp(this, 9), UiTheme.dp(this, 16), UiTheme.dp(this, 9));
        LinearLayout.LayoutParams gbp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gbp.topMargin = UiTheme.dp(this, 10);
        grantBtn.setOnClickListener(v -> requestGalleryPermission());
        permCard.addView(grantBtn, gbp);
        sheet.addView(permCard);

        // Empty text
        emptyTv = new TextView(this);
        emptyTv.setText(R.string.media_empty_gallery);
        emptyTv.setTextSize(13f);
        emptyTv.setTextColor(UiTheme.textSecondary(this));
        emptyTv.setGravity(Gravity.CENTER);
        emptyTv.setPadding(p, UiTheme.dp(this, 24), p, UiTheme.dp(this, 24));
        emptyTv.setVisibility(View.GONE);
        sheet.addView(emptyTv);

        // 3-column Recent Gallery Grid
        gridView = new GridView(this);
        gridView.setNumColumns(3);
        gridView.setHorizontalSpacing(UiTheme.dp(this, 6));
        gridView.setVerticalSpacing(UiTheme.dp(this, 6));
        gridView.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        adapter = new MediaAdapter();
        gridView.setAdapter(adapter);
        gridView.setOnItemClickListener((parent, view, position, id) -> {
            MediaItem mi = mediaList.get(position);
            Intent res = new Intent();
            res.putExtra(EXTRA_RESULT_URI, mi.uri.toString());
            setResult(RESULT_OK, res);
            finish();
        });
        int gridHeight = Math.min(
                UiTheme.dp(this, 320),
                (int) (getResources().getDisplayMetrics().heightPixels * 0.44f)
        );
        sheet.addView(gridView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, gridHeight));

        // Bottom "Browse All Albums" button (zero-permission system Photo Picker fallback)
        TextView albumsBtn = new TextView(this);
        albumsBtn.setText(R.string.media_browse_albums);
        albumsBtn.setGravity(Gravity.CENTER);
        albumsBtn.setTextSize(13.5f);
        albumsBtn.setTypeface(Typeface.DEFAULT_BOLD);
        albumsBtn.setTextColor(UiTheme.primary(this));
        albumsBtn.setBackground(UiTheme.rippleCard(this, UiTheme.primarySoft(this), 0, 12));
        albumsBtn.setPadding(UiTheme.dp(this, 14), UiTheme.dp(this, 11), UiTheme.dp(this, 14), UiTheme.dp(this, 11));
        LinearLayout.LayoutParams abp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        abp.topMargin = UiTheme.dp(this, 10);
        albumsBtn.setOnClickListener(v -> launchSystemAlbums());
        sheet.addView(albumsBtn, abp);

        outer.addView(sheet, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(outer);
    }

    private TextView makeCameraTile(String label, int bg, int fg, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(13.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(fg);
        tv.setBackground(UiTheme.rippleCard(this, bg, fg, 14));
        tv.setPadding(UiTheme.dp(this, 10), UiTheme.dp(this, 13), UiTheme.dp(this, 10), UiTheme.dp(this, 13));
        tv.setOnClickListener(click);
        return tv;
    }

    private boolean hasGalleryPermission() {
        if (Build.VERSION.SDK_INT >= 34) {
            return checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
                    || checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
                    || checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED;
        } else if (Build.VERSION.SDK_INT >= 33) {
            return checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
                    || checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED;
        } else {
            return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        }
    }

    private void requestGalleryPermission() {
        if (Build.VERSION.SDK_INT >= 34) {
            requestPermissions(new String[]{
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_VIDEO,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            }, REQ_GALLERY_PERM);
        } else if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_VIDEO
            }, REQ_GALLERY_PERM);
        } else {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_GALLERY_PERM);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_GALLERY_PERM) {
            refreshGalleryState();
        }
    }

    private void refreshGalleryState() {
        if (!hasGalleryPermission()) {
            permCard.setVisibility(View.VISIBLE);
            gridView.setVisibility(View.GONE);
            emptyTv.setVisibility(View.GONE);
            return;
        }
        permCard.setVisibility(View.GONE);
        loadRecentMedia();
    }

    private void loadRecentMedia() {
        executor.execute(() -> {
            List<MediaItem> loaded = new ArrayList<>();
            Uri collection = MediaStore.Files.getContentUri("external");
            String[] proj = new String[]{
                    MediaStore.Files.FileColumns._ID,
                    MediaStore.Files.FileColumns.MEDIA_TYPE,
                    "duration"
            };
            String sel = MediaStore.Files.FileColumns.MEDIA_TYPE + "=? OR "
                    + MediaStore.Files.FileColumns.MEDIA_TYPE + "=?";
            String[] args = new String[]{
                    String.valueOf(MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE),
                    String.valueOf(MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO)
            };
            String sort = MediaStore.Files.FileColumns.DATE_ADDED + " DESC";

            try (Cursor c = getContentResolver().query(collection, proj, sel, args, sort)) {
                if (c != null) {
                    int idCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID);
                    int typeCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE);
                    int durCol = c.getColumnIndex("duration");
                    while (c.moveToNext() && loaded.size() < 60) {
                        long id = c.getLong(idCol);
                        int mType = c.getInt(typeCol);
                        boolean isVid = (mType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO);
                        long dur = (durCol >= 0 && !c.isNull(durCol)) ? c.getLong(durCol) : 0L;
                        Uri base = isVid
                                ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                                : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                        Uri uri = ContentUris.withAppendedId(base, id);
                        loaded.add(new MediaItem(id, uri, isVid, dur));
                    }
                }
            } catch (Exception ignored) {
            }

            mainHandler.post(() -> {
                mediaList.clear();
                mediaList.addAll(loaded);
                adapter.notifyDataSetChanged();
                if (mediaList.isEmpty()) {
                    gridView.setVisibility(View.GONE);
                    emptyTv.setVisibility(View.VISIBLE);
                } else {
                    emptyTv.setVisibility(View.GONE);
                    gridView.setVisibility(View.VISIBLE);
                }
            });
        });
    }

    private void launchCamera(boolean isVideo) {
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String fileName = isVideo ? ("VID_" + stamp + ".mp4") : ("IMG_" + stamp + ".jpg");
        pendingCaptureMime = isVideo ? "video/mp4" : "image/jpeg";
        pendingCaptureFile = AttachmentFileProvider.getCaptureFile(this, fileName);
        if (pendingCaptureFile == null) return;

        Uri outputUri = AttachmentFileProvider.uriForCaptureName(fileName);
        Intent i = new Intent(isVideo ? MediaStore.ACTION_VIDEO_CAPTURE : MediaStore.ACTION_IMAGE_CAPTURE);
        i.putExtra(MediaStore.EXTRA_OUTPUT, outputUri);
        i.setClipData(ClipData.newRawUri("", outputUri));
        i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);

        try {
            startActivityForResult(i, isVideo ? REQ_CAMERA_VIDEO : REQ_CAMERA_PHOTO);
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.media_no_camera), Toast.LENGTH_SHORT).show();
        }
    }

    private void launchSystemAlbums() {
        Intent i;
        if (Build.VERSION.SDK_INT >= 33) {
            i = new Intent(MediaStore.ACTION_PICK_IMAGES);
            i.setType("*/*");
        } else {
            i = new Intent(Intent.ACTION_GET_CONTENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
        }
        try {
            startActivityForResult(i, REQ_SYSTEM_ALBUMS);
        } catch (Exception e) {
            Intent fallback = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            fallback.setType("image/* video/*");
            startActivityForResult(fallback, REQ_SYSTEM_ALBUMS);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK) {
            if ((requestCode == REQ_CAMERA_PHOTO || requestCode == REQ_CAMERA_VIDEO)
                    && pendingCaptureFile != null && pendingCaptureFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                pendingCaptureFile.delete();
            }
            return;
        }

        if (requestCode == REQ_SYSTEM_ALBUMS && data != null && data.getData() != null) {
            Intent res = new Intent();
            res.putExtra(EXTRA_RESULT_URI, data.getData().toString());
            setResult(RESULT_OK, res);
            finish();
        } else if (requestCode == REQ_CAMERA_PHOTO || requestCode == REQ_CAMERA_VIDEO) {
            if (pendingCaptureFile != null && pendingCaptureFile.exists() && pendingCaptureFile.length() > 0) {
                Intent res = new Intent();
                res.putExtra(EXTRA_CAPTURE_PATH, pendingCaptureFile.getAbsolutePath());
                res.putExtra(EXTRA_CAPTURE_MIME, pendingCaptureMime);
                setResult(RESULT_OK, res);
                finish();
            } else if (data != null && data.getData() != null) {
                Intent res = new Intent();
                res.putExtra(EXTRA_RESULT_URI, data.getData().toString());
                setResult(RESULT_OK, res);
                finish();
            }
        }
    }

    private class MediaAdapter extends BaseAdapter {
        @Override public int getCount() { return mediaList.size(); }
        @Override public Object getItem(int position) { return mediaList.get(position); }
        @Override public long getItemId(int position) { return mediaList.get(position).id; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            MediaItem mi = mediaList.get(position);
            int cellPx = Math.max(180, (parent.getWidth() - UiTheme.dp(MediaPickerActivity.this, 18)) / 3);

            FrameLayout frame = new FrameLayout(MediaPickerActivity.this);
            frame.setLayoutParams(new GridView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cellPx));
            frame.setBackgroundColor(UiTheme.bgCardAlt(MediaPickerActivity.this));

            ImageView iv = new ImageView(MediaPickerActivity.this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setTag(mi.id);
            frame.addView(iv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            Bitmap cached = thumbCache.get(mi.id);
            if (cached != null) {
                iv.setImageBitmap(cached);
            } else {
                executor.execute(() -> {
                    Bitmap bmp = loadThumb(mi);
                    if (bmp != null) {
                        thumbCache.put(mi.id, bmp);
                        mainHandler.post(() -> {
                            if (Long.valueOf(mi.id).equals(iv.getTag())) {
                                iv.setImageBitmap(bmp);
                            }
                        });
                    }
                });
            }

            if (mi.isVideo) {
                TextView badge = new TextView(MediaPickerActivity.this);
                long secs = Math.max(0L, mi.durationMs / 1000L);
                String durText = secs > 0
                        ? String.format(Locale.US, "%s · %d:%02d", getString(R.string.media_video_badge), secs / 60, secs % 60)
                        : getString(R.string.media_video_badge);
                badge.setText(durText);
                badge.setTextSize(10f);
                badge.setTypeface(Typeface.DEFAULT_BOLD);
                badge.setTextColor(0xFFFFFFFF);
                badge.setBackground(UiTheme.cardDrawable(MediaPickerActivity.this, 0xCC18181B, 0, 6));
                badge.setPadding(UiTheme.dp(MediaPickerActivity.this, 6), UiTheme.dp(MediaPickerActivity.this, 2),
                        UiTheme.dp(MediaPickerActivity.this, 6), UiTheme.dp(MediaPickerActivity.this, 2));
                FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                blp.gravity = Gravity.BOTTOM | Gravity.START;
                blp.leftMargin = UiTheme.dp(MediaPickerActivity.this, 5);
                blp.bottomMargin = UiTheme.dp(MediaPickerActivity.this, 5);
                frame.addView(badge, blp);
            }

            return frame;
        }
    }

    private Bitmap loadThumb(MediaItem mi) {
        try {
            ContentResolver cr = getContentResolver();
            if (Build.VERSION.SDK_INT >= 29) {
                return cr.loadThumbnail(mi.uri, new Size(240, 240), null);
            } else if (mi.isVideo) {
                return MediaStore.Video.Thumbnails.getThumbnail(
                        cr, mi.id, MediaStore.Video.Thumbnails.MINI_KIND, null);
            } else {
                return MediaStore.Images.Thumbnails.getThumbnail(
                        cr, mi.id, MediaStore.Images.Thumbnails.MINI_KIND, null);
            }
        } catch (Exception ignored) {
            return null;
        }
    }
}
