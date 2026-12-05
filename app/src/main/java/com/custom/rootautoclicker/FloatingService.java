package com.custom.rootautoclicker;

import android.app.AlertDialog;
import android.app.Service;
import android.content.Intent;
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
    private WindowManager windowManager;
    private LinearLayout controlPanel;
    private WindowManager.LayoutParams panelParams;

    private boolean isPlaying = false;
    private boolean isHidden = false;
    private boolean isMinimized = false;

    private TextView btnPlay, btnAddTap, btnAddSwipe, btnRemove, btnHide, btnMinimize, btnClose;

    private static class TargetItem {
        TextView viewStart;
        WindowManager.LayoutParams paramsStart;
        TextView viewEnd;
        WindowManager.LayoutParams paramsEnd;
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
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        createControlPanel();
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
        bg.setCornerRadius(44f);
        bg.setStroke(2, Color.parseColor("#555555"));
        controlPanel.setBackground(bg);

        TextView dragHandle = createIconButton("⋮⋮", Color.LTGRAY);
        controlPanel.addView(dragHandle);

        btnPlay = createIconButton("▶", Color.parseColor("#00E676"));
        btnPlay.setOnClickListener(v -> togglePlay());
        controlPanel.addView(btnPlay);

        btnAddTap = createIconButton("+", Color.WHITE);
        btnAddTap.setOnClickListener(v -> addTarget("TAP"));
        controlPanel.addView(btnAddTap);

        btnAddSwipe = createIconButton("⇅", Color.parseColor("#CE93D8"));
        btnAddSwipe.setOnClickListener(v -> addTarget("SWIPE"));
        controlPanel.addView(btnAddSwipe);

        btnRemove = createIconButton("−", Color.WHITE);
        btnRemove.setOnClickListener(v -> removeLastTarget());
        controlPanel.addView(btnRemove);

        btnHide = createIconButton("👁", Color.WHITE);
        btnHide.setOnClickListener(v -> toggleHideTargets());
        controlPanel.addView(btnHide);

        btnMinimize = createIconButton("◧", Color.parseColor("#4FC3F7"));
        btnMinimize.setOnClickListener(v -> toggleMinimize());
        controlPanel.addView(btnMinimize);

        btnClose = createIconButton("✕", Color.parseColor("#FF5252"));
        btnClose.setOnClickListener(v -> stopSelf());
        controlPanel.addView(btnClose);

        panelParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                getLayoutFlag(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        panelParams.gravity = Gravity.TOP | Gravity.START;
        panelParams.x = 24;
        panelParams.y = 260;

        dragHandle.setOnTouchListener(new View.OnTouchListener() {
            private int initialX, initialY;
            private float initialTouchX, initialTouchY;
            private long downTime;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = panelParams.x;
                        initialY = panelParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        downTime = System.currentTimeMillis();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        panelParams.x = initialX + (int) (event.getRawX() - initialTouchX);
                        panelParams.y = initialY + (int) (event.getRawY() - initialTouchY);
                        windowManager.updateViewLayout(controlPanel, panelParams);
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (isMinimized && System.currentTimeMillis() - downTime < 220 &&
                            Math.abs(event.getRawX() - initialTouchX) < 15 &&
                            Math.abs(event.getRawY() - initialTouchY) < 15) {
                            toggleMinimize();
                        }
                        return true;
                }
                return false;
            }
        });

        windowManager.addView(controlPanel, panelParams);
    }

    private void toggleMinimize() {
        isMinimized = !isMinimized;
        int vis = isMinimized ? View.GONE : View.VISIBLE;
        btnAddTap.setVisibility(vis);
        btnAddSwipe.setVisibility(vis);
        btnRemove.setVisibility(vis);
        btnHide.setVisibility(vis);
        btnClose.setVisibility(vis);
        btnMinimize.setText(isMinimized ? "◨" : "◧");
    }

    private TextView createIconButton(String text, int textColor) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(textColor);
        tv.setTextSize(19f);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(14, 15, 14, 15);
        return tv;
    }

    private TextView buildNodeView(String label, int fillColor, int size) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(14f);
        tv.setGravity(Gravity.CENTER);
        tv.setWidth(size);
        tv.setHeight(size);
        tv.setBackground(createCircleBg(fillColor, Color.WHITE));
        return tv;
    }

    private WindowManager.LayoutParams buildNodeParams(int size, int x, int y) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                size, size,
                getLayoutFlag(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        p.gravity = Gravity.TOP | Gravity.START;
        p.x = x;
        p.y = y;
        return p;
    }

    private void attachNodeTouch(TextView view, WindowManager.LayoutParams params, TargetItem item) {
        view.setOnTouchListener(new View.OnTouchListener() {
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
                        windowManager.updateViewLayout(view, params);
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (System.currentTimeMillis() - downTime < 220 &&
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
        int size = 104;

        TargetItem item = new TargetItem();
        item.id = id;
        item.type = type;
        item.delayMs = 50;

        if (type.equals("TAP")) {
            TextView tv = buildNodeView(String.valueOf(id), Color.parseColor("#B32979FF"), size);
            WindowManager.LayoutParams p = buildNodeParams(size, 420 + (id * 25), 550 + (id * 25));
            item.viewStart = tv;
            item.paramsStart = p;
            attachNodeTouch(tv, p, item);
            windowManager.addView(tv, p);
            if (isHidden) tv.setVisibility(View.GONE);
        } else {
            TextView tvS = buildNodeView(id + "S", Color.parseColor("#B3AA00FF"), size);
            WindowManager.LayoutParams pS = buildNodeParams(size, 420 + (id * 25), 680);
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
