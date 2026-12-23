package com.example.autoclickmacro;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;

public final class MacroAccessibilityService extends AccessibilityService {
    static final String ACTION_SHOW = "com.example.autoclickmacro.SHOW";
    static final String ACTION_HIDE = "com.example.autoclickmacro.HIDE";
    static final String ACTION_RUN = "com.example.autoclickmacro.RUN";
    static final String ACTION_STOP = "com.example.autoclickmacro.STOP";
    private static final String ACTION_APPEND_TAP = "com.example.autoclickmacro.APPEND_TAP";
    private static final String ACTION_APPEND_HOLD = "com.example.autoclickmacro.APPEND_HOLD";
    private static final String ACTION_APPEND_SWIPE = "com.example.autoclickmacro.APPEND_SWIPE";
    private static final String ACTION_APPEND_WAIT = "com.example.autoclickmacro.APPEND_WAIT";
    private static final String ACTION_UNDO = "com.example.autoclickmacro.UNDO";

    private static final String PREFS = "macro_store";
    private static final String KEY_TARGET_X = "target_x";
    private static final String KEY_TARGET_Y = "target_y";
    private static final int MAX_STEPS = 500;
    private static final int MAX_LOOPS = 1000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<MacroStep> runningSteps = new ArrayList<>();
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (ACTION_SHOW.equals(action)) {
                showOverlay();
            } else if (ACTION_HIDE.equals(action)) {
                hideOverlay();
            } else if (ACTION_RUN.equals(action)) {
                showOverlay();
                startMacro();
            } else if (ACTION_STOP.equals(action)) {
                stopMacro();
            } else if (ACTION_APPEND_TAP.equals(action)) {
                appendOverlayStep(MacroStep.tap(targetX, targetY));
            } else if (ACTION_APPEND_HOLD.equals(action)) {
                appendOverlayStep(MacroStep.hold(targetX, targetY, 800));
            } else if (ACTION_APPEND_SWIPE.equals(action)) {
                appendOverlayStep(MacroStep.swipe(targetX, targetY,
                        targetX, Math.max(0f, targetY - 0.25f), 500));
            } else if (ACTION_APPEND_WAIT.equals(action)) {
                appendOverlayStep(MacroStep.waitFor(1000));
            } else if (ACTION_UNDO.equals(action)) {
                undoOverlayStep();
            }
        }
    };

    private WindowManager windowManager;
    private View controlPanel;
    private TextView statusView;
    private TextView runButton;
    private View targetView;
    private TextView stopBubble;
    private WindowManager.LayoutParams panelParams;
    private WindowManager.LayoutParams targetParams;
    private WindowManager.LayoutParams stopBubbleParams;
    private boolean receiverRegistered;
    private boolean running;
    private boolean controlsHiddenForRun;
    private int runToken;
    private int loopIndex;
    private int stepIndex;
    private int loopCount = 1;
    private float targetX = 0.5f;
    private float targetY = 0.5f;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_SHOW);
        filter.addAction(ACTION_HIDE);
        filter.addAction(ACTION_RUN);
        filter.addAction(ACTION_STOP);
        filter.addAction(ACTION_APPEND_TAP);
        filter.addAction(ACTION_APPEND_HOLD);
        filter.addAction(ACTION_APPEND_SWIPE);
        filter.addAction(ACTION_APPEND_WAIT);
        filter.addAction(ACTION_UNDO);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(receiver, filter);
        }
        receiverRegistered = true;
        loadTarget();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Gestures are started only by an explicit Run command.
    }

    @Override
    public void onInterrupt() {
        stopMacro();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        stopMacro();
        hideOverlay();
        if (receiverRegistered) {
            unregisterReceiver(receiver);
            receiverRegistered = false;
        }
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        stopMacro();
        hideOverlay();
        if (receiverRegistered) {
            unregisterReceiver(receiver);
            receiverRegistered = false;
        }
        super.onDestroy();
    }

    private void showOverlay() {
        if (windowManager == null) {
            windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        }
        if (controlPanel == null) createControlPanel();
        if (controlPanel.getParent() == null) {
            try {
                windowManager.addView(controlPanel, panelParams);
            } catch (WindowManager.BadTokenException exception) {
                toast("Could not display floating controls.");
                return;
            }
        }
        if (targetView == null) createTarget();
        if (targetView.getParent() == null) {
            try {
                windowManager.addView(targetView, targetParams);
            } catch (WindowManager.BadTokenException exception) {
                toast("Could not display the movable target.");
            }
        }
    }

    private void createControlPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(8), dp(6), dp(8), dp(6));
        panel.setBackground(roundBackground(0xEE20242C, dp(14)));

        TextView heading = overlayButton("Auto Macro  ·  Edit");
        heading.setTextColor(Color.WHITE);
        heading.setOnClickListener(v -> openEditor());
        panel.addView(heading, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38)));

        LinearLayout firstRow = overlayRow();
        firstRow.addView(overlayAction("+ Tap", ACTION_APPEND_TAP), rowParams());
        firstRow.addView(overlayAction("+ Hold", ACTION_APPEND_HOLD), rowParams());
        panel.addView(firstRow);

        LinearLayout secondRow = overlayRow();
        secondRow.addView(overlayAction("+ Swipe", ACTION_APPEND_SWIPE), rowParams());
        secondRow.addView(overlayAction("+ Wait", ACTION_APPEND_WAIT), rowParams());
        panel.addView(secondRow);

        LinearLayout thirdRow = overlayRow();
        thirdRow.addView(overlayAction("Undo", ACTION_UNDO), rowParams());
        runButton = overlayButton("Run");
        runButton.setOnClickListener(v -> startMacro());
        thirdRow.addView(runButton, rowParams());
        panel.addView(thirdRow);

        LinearLayout fourthRow = overlayRow();
        TextView stop = overlayButton("Stop");
        stop.setOnClickListener(v -> stopMacro());
        fourthRow.addView(stop, rowParams());
        TextView hide = overlayButton("Hide");
        hide.setOnClickListener(v -> hideOverlay());
        fourthRow.addView(hide, rowParams());
        panel.addView(fourthRow);

        statusView = new TextView(this);
        statusView.setText("Drag the target to position it");
        statusView.setTextColor(Color.WHITE);
        statusView.setTextSize(11);
        statusView.setPadding(dp(8), dp(4), dp(8), dp(2));
        panel.addView(statusView);

        controlPanel = panel;
        panelParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        panelParams.gravity = Gravity.TOP | Gravity.START;
        panelParams.x = dp(12);
        panelParams.y = dp(80);
    }

    private void createTarget() {
        TextView target = new TextView(this);
        target.setText("＋");
        target.setTextSize(24);
        target.setGravity(Gravity.CENTER);
        target.setTextColor(Color.WHITE);
        target.setBackground(roundBackground(0xEE3157D5, dp(28)));
        target.setElevation(dp(8));
        target.setOnTouchListener(new View.OnTouchListener() {
            private float downX;
            private float downY;
            private int startX;
            private int startY;

            @Override
            public boolean onTouch(View view, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = event.getRawX();
                        downY = event.getRawY();
                        startX = targetParams.x;
                        startY = targetParams.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        targetParams.x = startX + Math.round(event.getRawX() - downX);
                        targetParams.y = startY + Math.round(event.getRawY() - downY);
                        clampTargetPosition();
                        windowManager.updateViewLayout(targetView, targetParams);
                        updateTargetCoordinates();
                        return true;
                    case MotionEvent.ACTION_UP:
                        updateTargetCoordinates();
                        return true;
                    default:
                        return false;
                }
            }
        });
        targetView = target;
        int size = dp(56);
        targetParams = new WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        targetParams.gravity = Gravity.TOP | Gravity.START;
        int[] screen = screenSize();
        targetParams.x = Math.round(targetX * Math.max(0, screen[0] - size));
        targetParams.y = Math.round(targetY * Math.max(0, screen[1] - size));
    }

    private void clampTargetPosition() {
        int[] screen = screenSize();
        int size = dp(56);
        targetParams.x = Math.max(0, Math.min(targetParams.x, screen[0] - size));
        targetParams.y = Math.max(0, Math.min(targetParams.y, screen[1] - size));
    }

    private void updateTargetCoordinates() {
        int[] screen = screenSize();
        int size = dp(56);
        targetX = Math.max(0f, Math.min(1f, (targetParams.x + size / 2f) / screen[0]));
        targetY = Math.max(0f, Math.min(1f, (targetParams.y + size / 2f) / screen[1]));
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putFloat(KEY_TARGET_X, targetX)
                .putFloat(KEY_TARGET_Y, targetY)
                .apply();
        if (statusView != null && !running) {
            statusView.setText(String.format("Target: %d%%, %d%%",
                    Math.round(targetX * 100), Math.round(targetY * 100)));
        }
    }

    private void loadTarget() {
        targetX = getSharedPreferences(PREFS, MODE_PRIVATE).getFloat(KEY_TARGET_X, 0.5f);
        targetY = getSharedPreferences(PREFS, MODE_PRIVATE).getFloat(KEY_TARGET_Y, 0.5f);
    }

    private void appendOverlayStep(MacroStep step) {
        try {
            MacroStore.Macro macro = MacroStore.load(this);
            if (macro.steps.size() >= MAX_STEPS) {
                toast("A macro can contain at most 500 steps.");
                return;
            }
            macro.steps.add(step);
            MacroStore.save(this, macro);
            if (statusView != null) statusView.setText("Added " + step.type + " · " + macro.steps.size() + " steps");
        } catch (JSONException exception) {
            toast("Could not update macro: " + exception.getMessage());
        }
    }

    private void undoOverlayStep() {
        try {
            MacroStore.Macro macro = MacroStore.load(this);
            if (!macro.steps.isEmpty()) macro.steps.remove(macro.steps.size() - 1);
            MacroStore.save(this, macro);
            if (statusView != null) statusView.setText("Steps: " + macro.steps.size());
        } catch (JSONException exception) {
            toast("Could not update macro: " + exception.getMessage());
        }
    }

    private void startMacro() {
        if (running) return;
        try {
            MacroStore.Macro macro = MacroStore.load(this);
            if (macro.steps.isEmpty()) {
                toast("Add at least one step before running.");
                return;
            }
            runningSteps.clear();
            runningSteps.addAll(macro.steps);
            if (runningSteps.size() > MAX_STEPS) {
                toast("Macro exceeds the 500-step limit.");
                return;
            }
            loopCount = Math.max(1, Math.min(macro.loops, MAX_LOOPS));
            running = true;
            runToken++;
            loopIndex = 0;
            stepIndex = 0;
            hideControlsForRun();
            updateRunStatus();
            executeCurrentStep(runToken);
        } catch (JSONException exception) {
            toast("Could not load macro: " + exception.getMessage());
        }
    }

    private void executeCurrentStep(int token) {
        if (!running || token != runToken) return;
        if (stepIndex >= runningSteps.size()) {
            loopIndex++;
            if (loopIndex >= loopCount) {
                stopMacro();
                toast("Macro complete.");
                return;
            }
            stepIndex = 0;
        }
        updateRunStatus();
        MacroStep step = runningSteps.get(stepIndex);
        if (MacroStep.WAIT.equals(step.type)) {
            handler.postDelayed(() -> advance(token), step.durationMs);
            return;
        }
        dispatchStep(step, token);
    }

    private void dispatchStep(MacroStep step, int token) {
        int[] screen = screenSize();
        float startX = step.x * Math.max(1, screen[0] - 1);
        float startY = step.y * Math.max(1, screen[1] - 1);
        float endX = step.endX * Math.max(1, screen[0] - 1);
        float endY = step.endY * Math.max(1, screen[1] - 1);
        Path path = new Path();
        path.moveTo(startX, startY);
        path.lineTo(endX, endY);
        long duration = MacroStep.TAP.equals(step.type) ? 80 : step.durationMs;
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, duration))
                .build();
        boolean accepted = dispatchGesture(gesture, new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription completedGesture) {
                if (running && token == runToken) advance(token);
            }

            @Override
            public void onCancelled(GestureDescription cancelledGesture) {
                if (running && token == runToken) {
                    stopMacro();
                    toast("Gesture was cancelled.");
                }
            }
        }, handler);
        if (!accepted && running && token == runToken) {
            stopMacro();
            toast("Android could not start the gesture.");
        }
    }

    private void advance(int token) {
        if (!running || token != runToken) return;
        stepIndex++;
        executeCurrentStep(token);
    }

    private void stopMacro() {
        if (!running) return;
        running = false;
        runToken++;
        handler.removeCallbacksAndMessages(null);
        runningSteps.clear();
        restoreControlsAfterRun();
        if (statusView != null) statusView.setText("Stopped");
        if (runButton != null) runButton.setText("Run");
    }

    private void updateRunStatus() {
        if (statusView != null) {
            statusView.setText(String.format("Running %d/%d · step %d/%d",
                    loopIndex + 1, loopCount, stepIndex + 1, runningSteps.size()));
        }
        if (runButton != null) runButton.setText("Running");
    }

    private void hideOverlay() {
        stopMacro();
        removeStopBubble();
        if (windowManager != null) {
            if (controlPanel != null && controlPanel.getParent() != null) {
                windowManager.removeView(controlPanel);
            }
            if (targetView != null && targetView.getParent() != null) {
                windowManager.removeView(targetView);
            }
        }
        controlPanel = null;
        statusView = null;
        runButton = null;
        targetView = null;
    }

    private void hideControlsForRun() {
        if (windowManager == null) return;
        if (controlPanel != null && controlPanel.getParent() != null) {
            windowManager.removeView(controlPanel);
        }
        if (targetView != null && targetView.getParent() != null) {
            windowManager.removeView(targetView);
        }
        controlsHiddenForRun = true;
        createStopBubble();
    }

    private void restoreControlsAfterRun() {
        if (!controlsHiddenForRun || windowManager == null) return;
        controlsHiddenForRun = false;
        removeStopBubble();
        try {
            if (controlPanel != null && controlPanel.getParent() == null) {
                windowManager.addView(controlPanel, panelParams);
            }
            if (targetView != null && targetView.getParent() == null) {
                windowManager.addView(targetView, targetParams);
            }
        } catch (WindowManager.BadTokenException exception) {
            toast("Could not restore floating controls.");
        }
    }

    private void createStopBubble() {
        if (stopBubble != null && stopBubble.getParent() != null) return;
        stopBubble = overlayButton("Stop");
        stopBubble.setBackground(roundBackground(0xEEB3261E, dp(24)));
        stopBubble.setOnClickListener(v -> stopMacro());
        int size = dp(64);
        stopBubbleParams = new WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        stopBubbleParams.gravity = Gravity.TOP | Gravity.END;
        stopBubbleParams.x = dp(16);
        stopBubbleParams.y = dp(120);
        try {
            windowManager.addView(stopBubble, stopBubbleParams);
        } catch (WindowManager.BadTokenException exception) {
            stopBubble = null;
            toast("Could not display the stop control.");
        }
    }

    private void removeStopBubble() {
        if (windowManager != null && stopBubble != null && stopBubble.getParent() != null) {
            windowManager.removeView(stopBubble);
        }
        stopBubble = null;
    }

    private void openEditor() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
    }

    private void sendOverlayCommand(String action) {
        Intent intent = new Intent(action).setPackage(getPackageName());
        sendBroadcast(intent);
    }

    private LinearLayout overlayRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        return row;
    }

    private TextView overlayAction(String title, String action) {
        TextView view = overlayButton(title);
        view.setOnClickListener(v -> sendOverlayCommand(action));
        return view;
    }

    private TextView overlayButton(String title) {
        TextView view = new TextView(this);
        view.setText(title);
        view.setGravity(Gravity.CENTER);
        view.setTextColor(Color.WHITE);
        view.setTextSize(13);
        view.setPadding(dp(8), dp(6), dp(8), dp(6));
        view.setBackground(roundBackground(0xFF414957, dp(8)));
        return view;
    }

    private LinearLayout.LayoutParams rowParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, dp(38), 1f);
        params.setMargins(dp(2), dp(2), dp(2), dp(2));
        return params;
    }

    private GradientDrawable roundBackground(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private int[] screenSize() {
        android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
        return new int[]{metrics.widthPixels, metrics.heightPixels};
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
