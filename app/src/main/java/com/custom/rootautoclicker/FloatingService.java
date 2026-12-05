package com.custom.rootautoclicker;

import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class FloatingService extends Service {
    private static final String CHANNEL_ID = "root_autoclick_channel";
    private WindowManager windowManager;
    private LinearLayout controlPanel;
    private LinearLayout toolsContainer;
    private WindowManager.LayoutParams panelParams;

    private boolean isPlaying = false;
    private boolean isHidden = false;
    private boolean isMinimized = false;
    private TextView btnPlay, btnHide, btnMinimize;

    private static class TargetItem {
        TextView view;
        WindowManager.LayoutParams params;
        TextView endView;
        WindowManager.LayoutParams endParams;
        int id;
        String type;
        int delayMs;
    }

    private final List<TargetItem> targets = new ArrayList<>();

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        startForegroundNotification();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        createControlPanel();
    }

    private void startForegroundNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Root Auto Clicker Service",
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
            Notification notification = new Notification.Builder(this, CHANNEL_ID)
                    .setContentTitle("Root Auto Clicker กำลังทำงาน")
                    .setContentText("แตะแถบลอยบนหน้าจอเพื่อควบคุม")
                    .setSmallIcon(android.R.drawable.ic_menu_compass)
                    .build();

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(1001, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(1001, notification);
            }
        }
    }

    private int getLayoutFlag() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private GradientDrawable createCircleBg(int color, int borderColor) {
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(color);
        shape.setStroke(4, borderColor);
        return shape;
    }

    private void createControlPanel() {
        controlPanel = new LinearLayout(this);
        controlPanel.setOrientation(LinearLayout.VERTICAL);
        controlPanel.setPadding(12, 14, 12, 14);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#E61E1E1E"));
        bg.setCornerRadius(45f);
        bg.setStroke(2, Color.parseColor("#555555"));
        controlPanel.setBackground(bg);

        btnMinimize = createIconButton("◧", Color.parseColor("#4FC3F7"));
        controlPanel.addView(btnMinimize);

        toolsContainer = new LinearLayout(this);
        toolsContainer.setOrientation(LinearLayout.VERTICAL);

        btnPlay = createIconButton("▶", Color.parseColor("#00E676"));
        btnPlay.setOnClickListener(v -> togglePlay());
        toolsContainer.addView(btnPlay);

        TextView btnAddTap = createIconButton("+", Color.WHITE);
        btnAddTap.setOnClickListener(v -> addTarget("TAP"));
        toolsContainer.addView(btnAddTap);

        TextView btnAddSwipe = createIconButton("⇅", Color.parseColor("#CE93D8"));
        btnAddSwipe.setOnClickListener(v -> addTarget("SWIPE"));
        toolsContainer.addView(btnAddSwipe);

        TextView btnRemove = createIconButton("−", Color.WHITE);
        btnRemove.setOnClickListener(v -> removeLastTarget());
        toolsContainer.addView(btnRemove);

        btnHide = createIconButton("👁", Color.WHITE);
        btnHide.setOnClickListener(v -> toggleHideTargets());
        toolsContainer.addView(btnHide);

        TextView btnClose = createIconButton("✕", Color.parseColor("#FF5252"));
        btnClose.setOnClickListener(v -> stopSelf());
        toolsContainer.addView(btnClose);

        controlPanel.addView(toolsContainer);

        panelParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                getLayoutFlag(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        panelParams.gravity = Gravity.TOP | Gravity.START;
        panelParams.x = 30;
        panelParams.y = 250;

        btnMinimize.setOnTouchListener(new View.OnTouchListener() {
            private int initialX, initialY;
            private float initialTouchX, initialTouchY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = panelParams.x;
                        initialY = panelParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (event.getRawX() - initialTouchX);
                        int dy = (int) (event.getRawY() - initialTouchY);
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) moved = true;
                        panelParams.x = initialX + dx;
                        panelParams.y = initialY + dy;
                        windowManager.updateViewLayout(controlPanel, panelParams);
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) toggleMinimize();
                        return true;
                }
                return false;
            }
        });

        windowManager.addView(controlPanel, panelParams);
    }

    private void toggleMinimize() {
        isMinimized = !isMinimized;
        toolsContainer.setVisibility(isMinimized ? View.GONE : View.VISIBLE);
        btnMinimize.setText(isMinimized ? (isPlaying ? "⏸" : "▶") : "◧");
        btnMinimize.setTextColor(isMinimized ? (isPlaying ? Color.parseColor("#FFAB00") : Color.parseColor("#00E676")) : Color.parseColor("#4FC3F7"));
    }

    private TextView createIconButton(String text, int textColor) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(textColor);
        tv.setTextSize(20f);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(16, 16, 16, 16);
        return tv;
    }

    private TextView createTargetCircle(String label, int fillColor, int size) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(11f);
        tv.setGravity(Gravity.CENTER);
        tv.setWidth(size);
        tv.setHeight(size);
        tv.setBackground(createCircleBg(fillColor, Color.WHITE));
        return tv;
    }

    private String formatTargetLabel(TargetItem item) {
        if (item.type.equals("TAP")) {
            return item.id + "\n" + item.delayMs + "ms";
        } else {
            return item.id + "S\n" + item.delayMs + "ms";
        }
    }

    private void attachDragAndClick(TextView tv, WindowManager.LayoutParams params, TargetItem item, boolean allowDialog) {
        tv.setOnTouchListener(new View.OnTouchListener() {
            private int initialX, initialY;
            private float initialTouchX, initialTouchY;
            private long downTime;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (isPlaying) return false;
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = params.x;
                        initialY = params.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        downTime = System.currentTimeMillis();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        params.x = initialX + (int) (event.getRawX() - initialTouchX);
                        params.y = initialY + (int) (event.getRawY() - initialTouchY);
                        windowManager.updateViewLayout(tv, params);
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (allowDialog && System.currentTimeMillis() - downTime < 250 &&
                            Math.abs(event.getRawX() - initialTouchX) < 15 &&
                            Math.abs(event.getRawY() - initialTouchY) < 15) {
                            showDelayDialog(item);
                        }
                        return true;
                }
                return false;
            }
        });
    }

    private void addTarget(String type) {
        if (isPlaying) {
            Toast.makeText(this, "กดหยุดก่อนเพิ่มจุด", Toast.LENGTH_SHORT).show();
            return;
        }
        int id = targets.size() + 1;
        int size = 120;

        TargetItem item = new TargetItem();
        item.id = id;
        item.type = type;
        item.delayMs = type.equals("TAP") ? 40 : 250;

        int fillColor = type.equals("TAP") ? Color.parseColor("#B32979FF") : Color.parseColor("#B3AA00FF");
        TextView tv = createTargetCircle(formatTargetLabel(item), fillColor, size);

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                size, size, getLayoutFlag(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 400 + (id * 25);
        params.y = 500 + (id * 25);

        item.view = tv;
        item.params = params;
        attachDragAndClick(tv, params, item, true);
        targets.add(item);
        windowManager.addView(tv, params);

        if (type.equals("SWIPE")) {
            TextView endTv = createTargetCircle(id + "E", Color.parseColor("#B3E040FB"), size);
            WindowManager.LayoutParams endParams = new WindowManager.LayoutParams(
                    size, size, getLayoutFlag(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT
            );
            endParams.gravity = Gravity.TOP | Gravity.START;
            endParams.x = params.x;
            endParams.y = Math.max(100, params.y - 300);

            item.endView = endTv;
            item.endParams = endParams;
            attachDragAndClick(endTv, endParams, item, false);
            windowManager.addView(endTv, endParams);
            if (isHidden) endTv.setVisibility(View.GONE);
        }

        if (isHidden) tv.setVisibility(View.GONE);
    }

    private void showDelayDialog(TargetItem item) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        builder.setTitle("จุดที่ " + item.id + " (" + item.type + ")");

        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(item.delayMs));
        input.setHint(item.type.equals("TAP") ? "หน่วงเวลา (ms เช่น 20)" : "เวลาลากนิ้ว (ms เช่น 250)");
        builder.setView(input);

        builder.setPositiveButton("บันทึก", (dialog, which) -> {
            try {
                int val = Integer.parseInt(input.getText().toString().trim());
                item.delayMs = Math.max(5, val);
                item.view.setText(formatTargetLabel(item));
                Toast.makeText(this, "ตั้งเวลาจุด " + item.id + " = " + item.delayMs + " ms", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "กรุณากรอกตัวเลข", Toast.LENGTH_SHORT).show();
            }
        });

        builder.setNegativeButton("ยกเลิก", (dialog, which) -> dialog.cancel());

        AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setType(getLayoutFlag());
        }
        dialog.show();
    }

    private void removeLastTarget() {
        if (isPlaying || targets.isEmpty()) return;
        TargetItem last = targets.remove(targets.size() - 1);
        windowManager.removeView(last.view);
        if (last.endView != null) {
            windowManager.removeView(last.endView);
        }
    }

    private void toggleHideTargets() {
        isHidden = !isHidden;
        btnHide.setTextColor(isHidden ? Color.parseColor("#FFAB00") : Color.WHITE);
        int vis = isHidden ? View.GONE : View.VISIBLE;
        for (TargetItem item : targets) {
            item.view.setVisibility(vis);
            if (item.endView != null) item.endView.setVisibility(vis);
        }
    }

    private void togglePlay() {
        if (targets.isEmpty()) {
            Toast.makeText(this, "กรุณากด + เพื่อเพิ่มจุดคลิกก่อน", Toast.LENGTH_SHORT).show();
            return;
        }
        isPlaying = !isPlaying;
        if (isPlaying) {
            btnPlay.setText("⏸");
            btnPlay.setTextColor(Color.parseColor("#FFAB00"));
            if (isMinimized) btnMinimize.setText("⏸");
            setTargetsTouchable(false);
            syncToRootModule(true);
        } else {
            btnPlay.setText("▶");
            btnPlay.setTextColor(Color.parseColor("#00E676"));
            if (isMinimized) btnMinimize.setText("▶");
            setTargetsTouchable(true);
            syncToRootModule(false);
        }
    }

    private void setTargetsTouchable(boolean touchable) {
        for (TargetItem item : targets) {
            updateViewFlag(item.view, item.params, touchable);
            if (item.endView != null) {
                updateViewFlag(item.endView, item.endParams, touchable);
            }
        }
    }

    private void updateViewFlag(View v, WindowManager.LayoutParams p, boolean touchable) {
        if (touchable) {
            p.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        } else {
            p.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        windowManager.updateViewLayout(v, p);
    }

    private void syncToRootModule(boolean active) {
        new Thread(() -> {
            try {
                int[] loc = new int[2];
                StringBuilder sb = new StringBuilder();
                sb.append(active ? '1' : '0').append('\n');

                if (active) {
                    for (TargetItem item : targets) {
                        item.view.getLocationOnScreen(loc);
                        int sx = loc[0] + 60;
                        int sy = loc[1] + 60;
                        if (item.type.equals("SWIPE") && item.endView != null) {
                            item.endView.getLocationOnScreen(loc);
                            int ex = loc[0] + 60;
                            int ey = loc[1] + 60;
                            sb.append("swipe ").append(sx).append(' ').append(sy)
                              .append(' ').append(ex).append(' ').append(ey)
                              .append(' ').append(item.delayMs).append('\n');
                        } else {
                            sb.append("tap ").append(sx).append(' ').append(sy)
                              .append(' ').append(item.delayMs).append('\n');
                        }
                    }
                }

                Process su = Runtime.getRuntime().exec("su");
                OutputStream os = su.getOutputStream();
                String script = "mkdir -p /data/local/tmp/root_autoclick && " +
                                "cat << 'EOF' > /data/local/tmp/root_autoclick/config.txt\n" +
                                sb.toString() +
                                "EOF\n" +
                                "chmod 666 /data/local/tmp/root_autoclick/config.txt\nexit\n";
                os.write(script.getBytes(StandardCharsets.UTF_8));
                os.flush();
                su.waitFor();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        syncToRootModule(false);
        if (controlPanel != null) windowManager.removeView(controlPanel);
        for (TargetItem item : targets) {
            windowManager.removeView(item.view);
            if (item.endView != null) windowManager.removeView(item.endView);
        }
    }
}    WindowManager.LayoutParams pS = buildNodeParams(size, 420 + (id * 25), 680);
            TextView tvE = buildNodeView(id + "E", Color.parseColor("#B3FF6D00"), size);
            WindowManager.LayoutParams pE = buildNodeParams(size, 420 + (id * 25), 360);

            item.viewStart = tvS;
            item.paramsStart = pS;
            item.viewEnd = tvE;
            item.paramsEnd = pE;

            attachNodeTouch(tvS, pS, item);
            attachNodeTouch(tvE, pE, item);

            windowManager.addView(tvS, pS);
            windowManager.addView(tvE, pE);
            if (isHidden) {
                tvS.setVisibility(View.GONE);
                tvE.setVisibility(View.GONE);
            }
        }
        targets.add(item);
    }

    private void showDelayDialog(TargetItem item) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        builder.setTitle("ตั้งค่าจุดที่ " + item.id + " (" + item.type + ")");

        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(item.delayMs));
        input.setHint("หน่วงเวลา (ms เช่น 50)");
        builder.setView(input);

        builder.setPositiveButton("บันทึก", (dialog, which) -> {
            try {
                int val = Integer.parseInt(input.getText().toString().trim());
                item.delayMs = Math.max(15, val);
                Toast.makeText(this, "ตั้งเวลาจุด " + item.id + " = " + item.delayMs + " ms", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "กรุณากรอกตัวเลข", Toast.LENGTH_SHORT).show();
            }
        });

        builder.setNegativeButton("ยกเลิก", (dialog, which) -> dialog.cancel());

        AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setType(getLayoutFlag());
        }
        dialog.show();
    }

    private void removeLastTarget() {
        if (isPlaying || targets.isEmpty()) return;
        TargetItem last = targets.remove(targets.size() - 1);
        if (last.viewStart != null) windowManager.removeView(last.viewStart);
        if (last.viewEnd != null) windowManager.removeView(last.viewEnd);
    }

    private void toggleHideTargets() {
        isHidden = !isHidden;
        btnHide.setTextColor(isHidden ? Color.parseColor("#FFAB00") : Color.WHITE);
        int vis = isHidden ? View.GONE : View.VISIBLE;
        for (TargetItem item : targets) {
            if (item.viewStart != null) item.viewStart.setVisibility(vis);
            if (item.viewEnd != null) item.viewEnd.setVisibility(vis);
        }
    }

    private void togglePlay() {
        if (targets.isEmpty()) {
            Toast.makeText(this, "กด + เพื่อเพิ่มจุดคลิกก่อน", Toast.LENGTH_SHORT).show();
            return;
        }
        isPlaying = !isPlaying;
        if (isPlaying) {
            btnPlay.setText("⏸");
            btnPlay.setTextColor(Color.parseColor("#FFAB00"));
            setTargetsTouchable(false);
            syncToRootModule(true);
        } else {
            btnPlay.setText("▶");
            btnPlay.setTextColor(Color.parseColor("#00E676"));
            setTargetsTouchable(true);
            syncToRootModule(false);
        }
    }

    private void setTargetsTouchable(boolean touchable) {
        for (TargetItem item : targets) {
            updateFlag(item.viewStart, item.paramsStart, touchable);
            if (item.viewEnd != null) {
                updateFlag(item.viewEnd, item.paramsEnd, touchable);
            }
        }
    }

    private void updateFlag(TextView v, WindowManager.LayoutParams p, boolean touchable) {
        if (touchable) {
            p.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        } else {
            p.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        windowManager.updateViewLayout(v, p);
    }

    private void syncToRootModule(boolean active) {
        final StringBuilder sb = new StringBuilder();
        sb.append(active ? "1" : "0").append('\n');
        for (TargetItem item : targets) {
            int x1 = item.paramsStart.x + 52;
            int y1 = item.paramsStart.y + 52;
            int x2 = (item.paramsEnd != null) ? (item.paramsEnd.x + 52) : x1;
            int y2 = (item.paramsEnd != null) ? (item.paramsEnd.y + 52) : y1;
            sb.append(item.type.toLowerCase()).append(" ")
              .append(x1).append(" ")
              .append(y1).append(" ")
              .append(x2).append(" ")
              .append(y2).append(" ")
              .append(item.delayMs).append('\n');
        }
        final String payload = sb.toString();

        new Thread(() -> {
            try {
                Process su = Runtime.getRuntime().exec(new String[]{
                    "su", "-c",
                    "mkdir -p /data/local/tmp/root_autoclick && cat > /data/local/tmp/root_autoclick/config.txt && chmod 666 /data/local/tmp/root_autoclick/config.txt"
                });
                OutputStream os = su.getOutputStream();
                os.write(payload.getBytes(StandardCharsets.UTF_8));
                os.flush();
                os.close();
                su.waitFor();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        syncToRootModule(false);
        if (controlPanel != null) windowManager.removeView(controlPanel);
        for (TargetItem item : targets) {
            if (item.viewStart != null) windowManager.removeView(item.viewStart);
            if (item.viewEnd != null) windowManager.removeView(item.viewEnd);
        }
    }
}
