package com.custom.rootautoclicker;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

public class FloatingService extends Service {
    private WindowManager windowManager;
    private LinearLayout controlPanel;
    private WindowManager.LayoutParams panelParams;
    private final List<TargetItem> targets = new ArrayList<>();
    private boolean isRunning = false;
    private boolean isHidden = false;
    private TextView btnPlay;

    static class TargetItem {
        TextView view;
        WindowManager.LayoutParams params;
        int delayMs = 80;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        startForegroundNotification();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        createControlPanel();
    }

    private void startForegroundNotification() {
        String channelId = "root_autoclick_channel";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(channelId, "Root Auto Clicker", NotificationManager.IMPORTANCE_LOW);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
            Notification notification = new Notification.Builder(this, channelId)
                    .setContentTitle("Root Auto Clicker ทำงานอยู่")
                    .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                    .build();
            startForeground(101, notification);
        }
    }

    private void createControlPanel() {
        controlPanel = new LinearLayout(this);
        controlPanel.setOrientation(LinearLayout.VERTICAL);
        controlPanel.setPadding(16, 20, 16, 20);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#E61E1E1E"));
        bg.setCornerRadius(36f);
        bg.setStroke(2, Color.parseColor("#444444"));
        controlPanel.setBackground(bg);

        TextView dragHandle = createIconBtn("⋮⋮", "#888888");
        btnPlay = createIconBtn("▶", "#00E676");
        TextView btnAdd = createIconBtn("+", "#29B6F6");
        TextView btnRemove = createIconBtn("−", "#FF7043");
        TextView btnHide = createIconBtn("👁", "#FFFFFF");

        controlPanel.addView(dragHandle);
        controlPanel.addView(btnPlay);
        controlPanel.addView(btnAdd);
        controlPanel.addView(btnRemove);
        controlPanel.addView(btnHide);

        int layoutFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        panelParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        panelParams.gravity = Gravity.TOP | Gravity.START;
        panelParams.x = 30;
        panelParams.y = 300;

        windowManager.addView(controlPanel, panelParams);

        dragHandle.setOnTouchListener(new View.OnTouchListener() {
            private int initialX, initialY;
            private float initialTouchX, initialTouchY;
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = panelParams.x;
                        initialY = panelParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        panelParams.x = initialX + (int) (event.getRawX() - initialTouchX);
                        panelParams.y = initialY + (int) (event.getRawY() - initialTouchY);
                        windowManager.updateViewLayout(controlPanel, panelParams);
                        return true;
                }
                return false;
            }
        });

        btnAdd.setOnClickListener(v -> addTarget());
        btnRemove.setOnClickListener(v -> removeLastTarget());
        btnHide.setOnClickListener(v -> toggleHideTargets());
        btnPlay.setOnClickListener(v -> toggleRunning());
    }

    private TextView createIconBtn(String text, String colorHex) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor(colorHex));
        tv.setTextSize(20f);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(18, 22, 18, 22);
        return tv;
    }

    private void addTarget() {
        int index = targets.size() + 1;
        TextView circle = new TextView(this);
        circle.setText(String.valueOf(index));
        circle.setTextColor(Color.WHITE);
        circle.setTextSize(16f);
        circle.setGravity(Gravity.CENTER);
        circle.setWidth(110);
        circle.setHeight(110);

        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(Color.parseColor("#880288D1"));
        shape.setStroke(5, Color.parseColor("#4FC3F7"));
        circle.setBackground(shape);

        int layoutFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                110, 110, layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 400 + (index * 40);
        params.y = 600 + (index * 40);

        TargetItem item = new TargetItem();
        item.view = circle;
        item.params = params;
        targets.add(item);

        windowManager.addView(circle, params);

        circle.setOnTouchListener(new View.OnTouchListener() {
            private int initialX, initialY;
            private float initialTouchX, initialTouchY;
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = params.x;
                        initialY = params.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        params.x = initialX + (int) (event.getRawX() - initialTouchX);
                        params.y = initialY + (int) (event.getRawY() - initialTouchY);
                        windowManager.updateViewLayout(circle, params);
                        if (isRunning) syncToRootModule(true);
                        return true;
                }
                return false;
            }
        });
    }

    private void removeLastTarget() {
        if (!targets.isEmpty()) {
            TargetItem last = targets.remove(targets.size() - 1);
            windowManager.removeView(last.view);
            if (isRunning) syncToRootModule(!targets.isEmpty());
        }
    }

    private void toggleHideTargets() {
        isHidden = !isHidden;
        for (TargetItem item : targets) {
            item.view.setVisibility(isHidden ? View.GONE : View.VISIBLE);
        }
    }

    private void toggleRunning() {
        if (targets.isEmpty()) return;
        isRunning = !isRunning;
        btnPlay.setText(isRunning ? "⏸" : "▶");
        btnPlay.setTextColor(Color.parseColor(isRunning ? "#FF5252" : "#00E676"));
        syncToRootModule(isRunning);
    }
    
        private void syncToRootModule(boolean active) {
        StringBuilder sb = new StringBuilder();
        sb.append(active ? "1\n" : "0\n");
        for (TargetItem item : targets) {
            int centerX = item.params.x + 55;
            int centerY = item.params.y + 55;
            sb.append("tap ").append(centerX).append(" ").append(centerY).append(" ").append(item.delayMs).append("\n");
        }
        String cmd = "printf '" + sb.toString().replace("\n", "\\n") + "' > /data/adb/modules/root_autoclick/config.txt";
        try {
            Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
        } catch (Exception ignored) {}
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        syncToRootModule(false);
        if (controlPanel != null) windowManager.removeView(controlPanel);
        for (TargetItem item : targets) {
            windowManager.removeView(item.view);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
