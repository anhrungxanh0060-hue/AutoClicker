package com.example.autoclickmacro;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class MainActivity extends Activity {
    private static final int REQUEST_EXPORT = 100;
    private static final int REQUEST_IMPORT = 101;
    private static final int PAD = 18;

    private final List<MacroStep> steps = new ArrayList<>();
    private LinearLayout stepList;
    private EditText nameInput;
    private EditText loopsInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildScreen();
        loadMacro();
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(PAD), dp(PAD), dp(PAD), dp(28));
        scroll.addView(page);
        setContentView(scroll);

        TextView title = text("Auto Clicker Macro", 26, true);
        page.addView(title);
        page.addView(text("Create a macro, enable the accessibility service, then run it over another app.",
                14, false), margin(0, 6, 0, 16));

        page.addView(text("Macro name", 14, true));
        nameInput = new EditText(this);
        nameInput.setSingleLine(true);
        nameInput.setText("My macro");
        page.addView(nameInput, margin(0, 4, 0, 12));

        page.addView(text("Repeat count (1–1,000)", 14, true));
        loopsInput = new EditText(this);
        loopsInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        loopsInput.setText("1");
        page.addView(loopsInput, margin(0, 4, 0, 12));

        TextView permissionHelp = text(
                "Accessibility permission is required so Android can perform the gestures you explicitly run.",
                13, false);
        page.addView(permissionHelp, margin(0, 0, 0, 8));

        Button accessibilityButton = button("Enable accessibility service");
        accessibilityButton.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        page.addView(accessibilityButton, fullWidth());

        Button controlsButton = button("Show floating controls");
        controlsButton.setOnClickListener(v -> sendServiceCommand(MacroAccessibilityService.ACTION_SHOW));
        page.addView(controlsButton, margin(0, 8, 0, 0));

        Button runButton = button("Run macro");
        runButton.setOnClickListener(v -> {
            if (saveMacro()) {
                sendServiceCommand(MacroAccessibilityService.ACTION_RUN);
            }
        });
        page.addView(runButton, margin(0, 8, 0, 0));

        Button stopButton = button("Stop macro");
        stopButton.setOnClickListener(v -> sendServiceCommand(MacroAccessibilityService.ACTION_STOP));
        page.addView(stopButton, margin(0, 8, 0, 16));

        TextView stepsHeading = text("Steps", 20, true);
        page.addView(stepsHeading, margin(0, 0, 0, 4));
        stepList = new LinearLayout(this);
        stepList.setOrientation(LinearLayout.VERTICAL);
        page.addView(stepList, margin(0, 0, 0, 12));

        page.addView(text("Add a step", 16, true), margin(0, 0, 0, 6));
        addActionButton(page, "Tap", () -> promptTap());
        addActionButton(page, "Long press", () -> promptHold());
        addActionButton(page, "Swipe", () -> promptSwipe());
        addActionButton(page, "Wait", () -> promptWait());

        LinearLayout fileActions = new LinearLayout(this);
        fileActions.setOrientation(LinearLayout.HORIZONTAL);
        Button export = button("Export");
        export.setOnClickListener(v -> exportMacro());
        Button importButton = button("Import");
        importButton.setOnClickListener(v -> importMacro());
        fileActions.addView(export, new LinearLayout.LayoutParams(0, dp(48), 1f));
        fileActions.addView(importButton, new LinearLayout.LayoutParams(0, dp(48), 1f));
        page.addView(fileActions, margin(0, 16, 0, 0));

        page.addView(text(
                "Coordinates are percentages of the screen. OCR, image matching, conditional steps, and time-based loops are not included in this starter version.",
                12, false), margin(0, 18, 0, 0));
    }

    private void addActionButton(LinearLayout parent, String title, Runnable action) {
        Button button = button("+ " + title);
        button.setOnClickListener(v -> action.run());
        parent.addView(button, margin(0, 4, 0, 0));
    }

    private void promptTap() {
        EditText[] fields = coordinateFields(new String[]{"X (%)", "Y (%)"},
                new String[]{"50", "50"});
        showForm("Add tap", fields, values -> addStep(MacroStep.tap(
                percent(values[0]), percent(values[1]))));
    }

    private void promptHold() {
        EditText[] fields = coordinateFields(new String[]{"X (%)", "Y (%)", "Hold (ms)"},
                new String[]{"50", "50", "800"});
        showForm("Add long press", fields, values -> addStep(MacroStep.hold(
                percent(values[0]), percent(values[1]), number(values[2], 800))));
    }

    private void promptSwipe() {
        EditText[] fields = coordinateFields(
                new String[]{"Start X (%)", "Start Y (%)", "End X (%)", "End Y (%)", "Duration (ms)"},
                new String[]{"50", "75", "50", "25", "500"});
        showForm("Add swipe", fields, values -> addStep(MacroStep.swipe(
                percent(values[0]), percent(values[1]),
                percent(values[2]), percent(values[3]), number(values[4], 500))));
    }

    private void promptWait() {
        EditText[] fields = coordinateFields(new String[]{"Wait (ms)"}, new String[]{"1000"});
        showForm("Add wait", fields,
                values -> addStep(MacroStep.waitFor(number(values[0], 1000))));
    }

    private EditText[] coordinateFields(String[] labels, String[] defaults) {
        EditText[] fields = new EditText[labels.length];
        for (int i = 0; i < fields.length; i++) {
            fields[i] = new EditText(this);
            fields[i].setSingleLine(true);
            fields[i].setHint(labels[i]);
            fields[i].setText(defaults[i]);
            fields[i].setInputType(InputType.TYPE_CLASS_NUMBER
                    | (labels[i].contains("%") ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        }
        return fields;
    }

    private interface FormSubmit {
        void submit(String[] values);
    }

    private void showForm(String title, EditText[] fields, FormSubmit submit) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        for (EditText field : fields) {
            form.addView(field, margin(0, 4, 0, 4));
        }
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Add", (dialog, which) -> {
                    String[] values = new String[fields.length];
                    for (int i = 0; i < fields.length; i++) {
                        values[i] = fields[i].getText().toString();
                    }
                    try {
                        submit.submit(values);
                    } catch (NumberFormatException exception) {
                        toast("Enter valid numeric values.");
                    }
                })
                .show();
    }

    private void addStep(MacroStep step) {
        if (steps.size() >= 500) {
            toast("A macro can contain at most 500 steps.");
            return;
        }
        steps.add(step);
        refreshSteps();
        saveMacro();
    }

    private void refreshSteps() {
        stepList.removeAllViews();
        for (int i = 0; i < steps.size(); i++) {
            final int index = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView label = text((i + 1) + ". " + steps.get(i).describe(0, 0), 14, false);
            row.addView(label, new LinearLayout.LayoutParams(0, dp(48), 1f));
            Button remove = button("Remove");
            remove.setOnClickListener(v -> {
                steps.remove(index);
                refreshSteps();
                saveMacro();
            });
            row.addView(remove, new LinearLayout.LayoutParams(dp(96), dp(44)));
            stepList.addView(row);
        }
        if (steps.isEmpty()) {
            stepList.addView(text("No steps yet.", 14, false));
        }
    }

    private boolean saveMacro() {
        String name = nameInput.getText().toString().trim();
        if (name.isEmpty()) {
            name = "My macro";
            nameInput.setText(name);
        }
        int loops = (int) number(loopsInput.getText().toString(), 1);
        loops = Math.max(1, Math.min(loops, 1000));
        loopsInput.setText(String.valueOf(loops));
        try {
            MacroStore.save(this, new MacroStore.Macro(name, loops, steps));
            return true;
        } catch (JSONException exception) {
            toast("Could not save macro: " + exception.getMessage());
            return false;
        }
    }

    private void loadMacro() {
        try {
            MacroStore.Macro macro = MacroStore.load(this);
            nameInput.setText(macro.name);
            loopsInput.setText(String.valueOf(macro.loops));
            steps.clear();
            steps.addAll(macro.steps);
            refreshSteps();
        } catch (JSONException exception) {
            toast("Saved macro could not be read: " + exception.getMessage());
        }
    }

    private void exportMacro() {
        if (!saveMacro()) return;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, "macro.json");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, REQUEST_EXPORT);
    }

    private void importMacro() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("application/json");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, REQUEST_IMPORT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            if (requestCode == REQUEST_EXPORT) {
                try (OutputStream output = getContentResolver().openOutputStream(uri)) {
                    if (output == null) throw new IllegalStateException("Could not open destination");
                    output.write(new MacroStore.Macro(nameInput.getText().toString(),
                            (int) number(loopsInput.getText().toString(), 1), steps)
                            .toJson().toString(2).getBytes(StandardCharsets.UTF_8));
                }
                toast("Macro exported.");
            } else if (requestCode == REQUEST_IMPORT) {
                try (InputStream input = getContentResolver().openInputStream(uri);
                     BufferedReader reader = new BufferedReader(
                             new InputStreamReader(input, StandardCharsets.UTF_8))) {
                    StringBuilder content = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        content.append(line);
                    }
                    MacroStore.Macro macro = MacroStore.Macro.fromJson(
                            new JSONObject(content.toString()));
                    if (macro.steps.size() > 500) {
                        throw new JSONException("A macro can contain at most 500 steps");
                    }
                    steps.clear();
                    steps.addAll(macro.steps);
                    nameInput.setText(macro.name);
                    loopsInput.setText(String.valueOf(macro.loops));
                    refreshSteps();
                    saveMacro();
                    toast("Macro imported.");
                }
            }
        } catch (Exception exception) {
            toast("File operation failed: " + exception.getMessage());
        }
    }

    private void sendServiceCommand(String action) {
        if (!isAccessibilityServiceEnabled()) {
            new AlertDialog.Builder(this)
                    .setMessage("Enable Auto Clicker Macro in Android Accessibility settings first.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Open settings", (dialog, which) ->
                            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                    .show();
            return;
        }
        if (!saveMacro()) return;
        Intent command = new Intent(action).setPackage(getPackageName());
        sendBroadcast(command);
        if (MacroAccessibilityService.ACTION_RUN.equals(action)) {
            toast("Macro sent to the accessibility service.");
        }
    }

    private boolean isAccessibilityServiceEnabled() {
        AccessibilityManager manager =
                (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
        if (manager == null) return false;
        for (AccessibilityServiceInfo info :
                manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
            if (getPackageName().equals(info.getResolveInfo().serviceInfo.packageName)
                    && MacroAccessibilityService.class.getName()
                    .equals(info.getResolveInfo().serviceInfo.name)) {
                return true;
            }
        }
        return false;
    }

    private static float percent(String text) {
        return Math.max(0f, Math.min(100f, Float.parseFloat(text.trim()))) / 100f;
    }

    private static long number(String text, long fallback) {
        try {
            return Long.parseLong(text.trim());
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    private TextView text(String value, int sp, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(Color.rgb(28, 31, 39));
        if (bold) view.setTypeface(null, android.graphics.Typeface.BOLD);
        return view;
    }

    private Button button(String value) {
        Button button = new Button(this);
        button.setText(value);
        button.setAllCaps(false);
        return button;
    }

    private LinearLayout.LayoutParams fullWidth() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
    }

    private LinearLayout.LayoutParams margin(int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
