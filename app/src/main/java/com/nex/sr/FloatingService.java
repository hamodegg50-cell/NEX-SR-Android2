package com.nex.sr;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.*;
import java.io.*;

public class FloatingService extends Service {
    public static boolean isRecActive = false;
    private WindowManager wm;
    private LinearLayout capsule;
    private Button btnRec, btnMic, btnSet, btnClose;
    private TextView txtTimer;
    private boolean isRecording = false, micOn = false;
    private int qualityMode = 0; // 0: 540p, 1: Native, 2: 1080p
    private MediaProjection mp;
    private VirtualDisplay vd;
    private MediaRecorder mr;
    private Handler handler = new Handler(Looper.getMainLooper());
    private int seconds = 0;
    private ParcelFileDescriptor pfd;

    private Runnable timerTask = new Runnable() {
        @Override public void run() {
            if (isRecording) {
                seconds++;
                txtTimer.setText(String.format("%02d:%02d", seconds / 60, seconds % 60));
                handler.postDelayed(this, 1000);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        String chId = "nex_sr_ch";
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(chId, "NEX SR", NotificationManager.IMPORTANCE_LOW));
        }
        startForeground(1, new Notification.Builder(this, chId)
            .setContentTitle("NEX SR جاهز")
            .setContentText("الكبسولة العائمة نشطة")
            .setSmallIcon(R.drawable.ic_tile).build());
        buildCapsule();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "STOP_REC".equals(intent.getAction())) {
            if (isRecording) stopRec();
            return START_NOT_STICKY;
        }
        if (MainActivity.projectionData != null && !isRecording) {
            startRec();
        }
        return START_NOT_STICKY;
    }

    private void buildCapsule() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        capsule = new LinearLayout(this);
        capsule.setOrientation(LinearLayout.HORIZONTAL);
        capsule.setGravity(Gravity.CENTER_VERTICAL);
        capsule.setPadding(18, 10, 18, 10);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#E610141F"));
        bg.setCornerRadius(60f);
        bg.setStroke(2, Color.parseColor("#00BEFF"));
        capsule.setBackground(bg);

        btnRec = makeBtn("● بدء", "#FF3B30");
        txtTimer = new TextView(this);
        txtTimer.setText("00:00");
        txtTimer.setTextColor(Color.parseColor("#FFCD00"));
        txtTimer.setTextSize(13f);
        txtTimer.setPadding(10, 0, 10, 0);
        txtTimer.setVisibility(View.GONE);

        btnMic = makeBtn("🎙 مغلق", "#8E8E93");
        btnSet = makeBtn("⚙ 540p", "#00BEFF");
        btnClose = makeBtn("✕", "#FFFFFF");

        btnRec.setOnClickListener(v -> { if (isRecording) stopRec(); else startRec(); });
        btnMic.setOnClickListener(v -> {
            micOn = !micOn;
            btnMic.setText(micOn ? "🎙 مفتوح" : "🎙 مغلق");
            btnMic.setTextColor(Color.parseColor(micOn ? "#FFCD00" : "#8E8E93"));
        });
        btnSet.setOnClickListener(v -> {
            qualityMode = (qualityMode + 1) % 3;
            String[] names = {"⚙ 540p", "⚙ الشاشة", "⚙ 1080p"};
            btnSet.setText(names[qualityMode]);
        });
        btnClose.setOnClickListener(v -> stopSelf());

        capsule.addView(btnRec); capsule.addView(txtTimer); capsule.addView(btnMic); capsule.addView(btnSet); capsule.addView(btnClose);

        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.x = 40; p.y = 180;

        capsule.setOnTouchListener(new View.OnTouchListener() {
            int ix, iy; float tx, ty;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) { ix = p.x; iy = p.y; tx = e.getRawX(); ty = e.getRawY(); }
                else if (e.getAction() == MotionEvent.ACTION_MOVE) { p.x = ix + (int)(e.getRawX() - tx); p.y = iy + (int)(e.getRawY() - ty); wm.updateViewLayout(capsule, p); }
                return false;
            }
        });
        wm.addView(capsule, p);
    }

    private Button makeBtn(String t, String col) {
        Button b = new Button(this);
        b.setText(t); b.setTextColor(Color.parseColor(col)); b.setTextSize(12f);
        b.setBackgroundColor(Color.TRANSPARENT); b.setPadding(12, 4, 12, 4);
        b.setMinWidth(0); b.setMinimumWidth(0);
        return b;
    }

    private void startRec() {
        try {
            if (MainActivity.projectionData == null) {
                Intent i = new Intent(this, MainActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return;
            }
            DisplayMetrics dm = new DisplayMetrics(); wm.getDefaultDisplay().getRealMetrics(dm);
            int w = dm.widthPixels, h = dm.heightPixels;
            if (qualityMode == 0) { float r = (float) w / h; if (w > h) { h = 540; w = ((int)(540 * r) / 2) * 2; } else { w = 540; h = ((int)(540 / r) / 2) * 2; } }
            else if (qualityMode == 2) { float r = (float) w / h; if (w > h) { h = 1080; w = ((int)(1080 * r) / 2) * 2; } else { w = 1080; h = ((int)(1080 / r) / 2) * 2; } }
            else { w = (w / 2) * 2; h = (h / 2) * 2; }

            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Video.Media.DISPLAY_NAME, "NEX_SR_" + System.currentTimeMillis() + ".mp4");
            cv.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
            if (Build.VERSION.SDK_INT >= 29) cv.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/FF RS");
            pfd = getContentResolver().openFileDescriptor(getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv), "rw");

            mr = new MediaRecorder();
            if (micOn) mr.setAudioSource(MediaRecorder.AudioSource.MIC);
            mr.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            mr.setOutputFile(pfd.getFileDescriptor());
            mr.setVideoSize(w, h); mr.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            if (micOn) mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                        mr.setVideoEncodingBitRate(qualityMode == 0 ? 2500000 : 6000000);
            mr.setVideoFrameRate(30);
            mr.prepare();

            MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            mp = mpm.getMediaProjection(MainActivity.projectionCode, MainActivity.projectionData);
            MainActivity.projectionData = null;
            mp.registerCallback(new MediaProjection.Callback() {
                @Override public void onStop() { if (isRecording) stopRec(); }
            }, handler);
            vd = mp.createVirtualDisplay("NEX_SR", w, h, dm.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, mr.getSurface(), null, null);

                @Override public void onStop() { if (isRecording) stopRec(); }
            }, handler);
            vd = mp.createVirtualDisplay("NEX_SR", w, h, dm.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, mr.getSurface(), null, null);
            mr.start();

            isRecording = true; isRecActive = true; seconds = 0;
            btnRec.setText("■ إيقاف"); txtTimer.setVisibility(View.VISIBLE); btnSet.setVisibility(View.GONE); btnClose.setVisibility(View.GONE);
            handler.postDelayed(timerTask, 1000);
        } catch (Exception e) {
            MainActivity.projectionData = null;
            Toast.makeText(this, "اضغط بدء مرة أخرى لمنح الإذن", Toast.LENGTH_SHORT).show();
        }
    }

    private void stopRec() {
        isRecording = false; isRecActive = false;
        handler.removeCallbacks(timerTask);
        btnRec.setText("● بدء"); txtTimer.setVisibility(View.GONE); btnSet.setVisibility(View.VISIBLE); btnClose.setVisibility(View.VISIBLE);
        try {
            if (mr != null) { mr.stop(); mr.reset(); mr.release(); mr = null; }
            if (vd != null) { vd.release(); vd = null; }
            if (mp != null) { mp.stop(); mp = null; }
            if (pfd != null) { pfd.close(); pfd = null; }
            Toast.makeText(this, "✔ تم الحفظ في الاستوديو (Movies/FF RS)", Toast.LENGTH_LONG).show();
        } catch (Exception e) {}
    }

    @Override public void onDestroy() { if (isRecording) stopRec(); if (capsule != null) wm.removeView(capsule); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
