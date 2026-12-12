package com.edupulse.personal;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.text.DateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.Map;
import java.util.TreeMap;
import java.util.HashMap;

public final class DashboardActivity extends Activity {
    private static final int BACKGROUND = Color.rgb(242, 245, 242);
    private static final int INK = Color.rgb(19, 46, 39);
    private static final int MUTED = Color.rgb(74, 98, 90);
    private static final int GREEN = Color.rgb(36, 100, 84);
    private static final int RED = Color.rgb(151, 49, 50);
    private static final int AMBER = Color.rgb(129, 82, 19);
    private static final int LINE = Color.rgb(221, 231, 225);

    private final Handler updates = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            String state = refreshState();
            if (!state.equals(lastState)) render(true);
            updates.postDelayed(this, 1500);
        }
    };

    private SharedPreferences settings;
    private MessageStore store;
    private ScrollView scroll;
    private LinearLayout content;
    private String conversation;
    private String lastState = "";
    private boolean flaggedOnly;
    private boolean groupsOnly;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        settings = AppSettings.get(this);
        store = MessageStore.get(this);
        conversation = saved == null ? target(getIntent()) : saved.getString("conversation");
        flaggedOnly = saved == null ? conversation != null : saved.getBoolean("flaggedOnly");
        groupsOnly = saved != null && saved.getBoolean("groupsOnly");
        setupLayout();
        render(false);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        conversation = target(intent);
        flaggedOnly = conversation != null;
        render(false);
    }

    private String target(Intent intent) {
        if (intent.getData() == null || !"edupulse".equals(intent.getData().getScheme())) return null;
        return intent.getData().getLastPathSegment();
    }

    @Override
    protected void onSaveInstanceState(Bundle saved) {
        saved.putString("conversation", conversation);
        saved.putBoolean("flaggedOnly", flaggedOnly);
        saved.putBoolean("groupsOnly", groupsOnly);
        super.onSaveInstanceState(saved);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (notificationAccess()) AnalysisJob.schedule(this);
        render(true);
        updates.postDelayed(refresh, 1500);
    }

    @Override
    protected void onPause() {
        updates.removeCallbacks(refresh);
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (conversation == null) {
            super.onBackPressed();
            return;
        }
        conversation = null;
        render(false);
    }

    private void setupLayout() {
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BACKGROUND);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(16), dp(22), dp(28));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars()
                    | android.view.WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        setContentView(scroll);
    }

    private String refreshState() {
        return store.revision() + ":" + notificationAccess() + ":"
                + settings.getBoolean(AppSettings.ENABLED, false) + ":"
                + settings.getString(AppSettings.CONNECTION_ERROR, "");
    }

    private boolean notificationAccess() {
        return getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(
                new ComponentName(this, WhatsAppListener.class));
    }

    private void render(boolean preserveScroll) {
        String state = refreshState();
        int position = preserveScroll ? scroll.getScrollY() : 0;
        content.removeAllViews();
        if (conversation != null) {
            try (Cursor detail = store.details(conversation)) {
                if (detail.moveToFirst()) {
                    renderConversation(detail);
                } else {
                    conversation = null;
                    renderDashboard();
                }
            }
        } else {
            renderDashboard();
        }
        lastState = state;
        scroll.post(() -> scroll.scrollTo(0, position));
    }

    private void renderDashboard() {
        LinearLayout header = horizontal();
        TextView wordmark = text("EduPulse", 22, GREEN, true);
        header.addView(wordmark, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(button("Settings", this::showSettings));
        content.addView(header);
        add(content, "Conversations", 33, INK, true);
        add(content, "Analytics for WhatsApp messages captured on this device.", 15, MUTED, false);

        boolean enabled = settings.getBoolean(AppSettings.ENABLED, false);
        boolean access = notificationAccess();
        LinearLayout status = card();
        add(status, enabled && access ? "Monitoring active" : "Monitoring paused", 17, INK, true);
        if (!enabled) {
            add(status, "Connect your analysis server to get started.", 14, MUTED, false);
            status.addView(button("Connect server", this::showSettings));
        }
        if (!access) {
            if (enabled) add(status, "EduPulse needs notification access to receive WhatsApp messages.", 14, MUTED, false);
            status.addView(button("Grant notification access",
                    () -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))));
        }
        String error = settings.getString(AppSettings.CONNECTION_ERROR, "");
        if (!error.isEmpty() && enabled) add(status, error + " · queued messages will retry", 14, AMBER, false);

        content.addView(button(groupsOnly ? "Show all conversations" : "Show WhatsApp groups only", () -> {
            groupsOnly = !groupsOnly;
            render(false);
        }));

        boolean any = false;
        try (Cursor groups = store.conversations()) {
            while (groups.moveToNext()) {
                String id = groups.getString(0);
                String kind = groups.getString(2);
                if (groupsOnly && !kind.equals("Group")) continue;
                any = true;
                LinearLayout row = card();
                add(row, groups.getString(1), 19, INK, true);
                add(row, kind + " · Last captured " + date(groups.getLong(3)), 13, MUTED, false);
                int captured = groups.getInt(4);
                int analyzed = groups.getInt(5);
                int failed = groups.getInt(8);
                String pending = captured - analyzed - failed > 0
                        ? " · " + (captured - analyzed - failed) + " pending" : "";
                String errors = failed > 0 ? " · " + failed + " failed" : "";
                add(row, analyzed + " analyzed · " + groups.getInt(6) + " high · "
                        + groups.getInt(7) + " review" + pending + errors,
                        14, groups.getInt(6) > 0 ? RED : GREEN, true);
                row.setFocusable(true);
                row.setOnClickListener(view -> {
                    conversation = id;
                    flaggedOnly = false;
                    render(false);
                });
            }
        }
        if (!any) {
            LinearLayout empty = card();
            add(empty, groupsOnly ? "No groups captured yet" : "No conversations captured yet", 18, INK, true);
            add(empty, "New incoming text appears when WhatsApp posts a notification with a message preview.",
                    14, MUTED, false);
        }
    }

    private void renderConversation(Cursor group) {
        content.addView(button("‹ Conversations", () -> {
            conversation = null;
            render(false);
        }));
        add(content, group.getString(0), 31, INK, true);
        String kind = group.getString(1);
        add(content, kind + " · Last captured " + date(group.getLong(2)), 14, MUTED, false);
        if (!kind.equals("Unassigned")) {
            Switch alerts = new Switch(this);
            alerts.setText(R.string.high_severity_alerts);
            alerts.setChecked(group.getInt(3) == 1);
            alerts.setOnCheckedChangeListener((button, checked) -> {
                store.setAlerts(conversation, checked);
                if (checked && Build.VERSION.SDK_INT >= 33
                        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 200);
                }
            });
            content.addView(alerts);
        } else {
            add(content, "WhatsApp did not identify these conversations in their notifications.", 14, MUTED, false);
        }

        renderStats(conversation);
        if (!kind.equals("Unassigned")) renderTopics(group.getString(4));
        content.addView(button(flaggedOnly ? "Show all captured messages" : "Show flagged messages only", () -> {
            flaggedOnly = !flaggedOnly;
            render(false);
        }));
        add(content, flaggedOnly ? "Flagged messages" : "Recent messages", 23, INK, true);
        try (Cursor recent = store.recent(conversation, flaggedOnly)) {
            if (recent.getCount() == 0) {
                add(content, "No messages to show.", 14, MUTED, false);
            }
            while (recent.moveToNext()) renderMessage(recent);
        }
    }

    private void renderStats(String id) {
        Map<String, Integer> emotions = new HashMap<>();
        Map<String, Integer> intents = new HashMap<>();
        Map<String, Integer> languages = new HashMap<>();
        Map<LocalDate, int[]> trend = new TreeMap<>();
        LocalDate earliest = LocalDate.now().minusDays(6);
        int high = 0;
        int review = 0;
        int sum = 0;
        int total = 0;
        try (Cursor stats = store.stats(id)) {
            while (stats.moveToNext()) {
                JSONObject result = json(stats.getString(0));
                long time = stats.getLong(1);
                int severity = stats.getInt(2);
                String risk = stats.getString(3);
                total++;
                sum += severity;
                if ("RED".equals(risk)) high++;
                if ("YELLOW".equals(risk)) review++;
                count(emotions, result.optString("emotion"));
                count(intents, result.optString("primary_category"));
                count(languages, result.optString("language"));
                LocalDate day = new Date(time).toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
                if (!day.isBefore(earliest)) {
                    int[] values = trend.computeIfAbsent(day, key -> new int[2]);
                    values[0] += severity;
                    values[1]++;
                }
            }
        }
        LinearLayout overview = card();
        add(overview, "Severity", 20, INK, true);
        int average = total == 0 ? 0 : Math.round((float) sum / total);
        String severity = total == 0 ? "Awaiting analysis" : average + " / 100 average";
        add(overview, severity, 28, high > 0 ? RED : GREEN, true);
        add(overview, total + " analyzed · " + high + " high · " + review + " review", 14, MUTED, false);
        if (!trend.isEmpty()) {
            add(overview, "Daily severity · last 7 days", 14, INK, true);
            DateTimeFormatter dayFormat = DateTimeFormatter.ofPattern("EEE d");
            for (Map.Entry<LocalDate, int[]> day : trend.entrySet()) {
                int[] values = day.getValue();
                bar(overview, day.getKey().format(dayFormat), Math.round((float) values[0] / values[1]));
            }
        }
        if (total > 0) {
            LinearLayout breakdown = card();
            add(breakdown, "Message breakdown", 20, INK, true);
            distribution(breakdown, "Emotion", emotions);
            distribution(breakdown, "Intent", intents);
            distribution(breakdown, "Language", languages);
        }
    }

    private void renderTopics(String saved) {
        LinearLayout topics = card();
        add(topics, "Recurring topics", 20, INK, true);
        try {
            JSONArray list = new JSONArray(saved);
            if (list.length() == 0) {
                add(topics, "Topics appear when enough similar messages have been analyzed.", 14, MUTED, false);
            }
            for (int index = 0; index < list.length(); index++) {
                JSONObject topic = list.getJSONObject(index);
                add(topics, join(topic.getJSONArray("terms")) + " · " + topic.getInt("count"),
                        15, INK, false);
            }
        } catch (JSONException error) {
            add(topics, "Topic results are unavailable.", 14, MUTED, false);
        }
    }

    private void renderMessage(Cursor message) {
        LinearLayout row = card();
        String sender = message.getString(0);
        add(row, (sender.isEmpty() ? "WhatsApp" : sender) + " · " + date(message.getLong(2)), 13, MUTED, true);
        add(row, message.getString(1), 15, INK, false);
        String state = message.getString(3);
        if (!state.equals("done")) {
            add(row, state.equals("pending") ? "Awaiting analysis" : "Analysis failed", 13, AMBER, false);
            return;
        }
        JSONObject result = json(message.getString(4));
        String risk = message.getString(5);
        int color = "RED".equals(risk) ? RED : "YELLOW".equals(risk) ? AMBER : GREEN;
        add(row, risk + " · " + result.optInt("message_severity") + "/100 · "
                + result.optString("primary_category") + " · " + result.optString("emotion"), 13, color, true);
        add(row, "Toxicity " + percent(result, "toxicity") + " · Threat " + percent(result, "threat")
                + " · Insult " + percent(result, "insult") + " · Severe toxicity "
                + percent(result, "severe_toxicity"), 13, MUTED, false);
        JSONArray signals = result.optJSONArray("matched_signals");
        if (signals != null && signals.length() > 0) add(row, join(signals), 13, MUTED, false);
        if (result.optBoolean("model_excerpt")) {
            add(row, "Model scores use the start and end of this long message.", 13, MUTED, false);
        }
    }

    private void showSettings() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(24), dp(8), dp(24), dp(8));
        EditText url = field(form, "Analysis server URL", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setText(settings.getString(AppSettings.URL, ""));
        EditText key = field(form, "API key", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setText(settings.getString(AppSettings.TOKEN, ""));
        add(form, "While monitoring is on, captured message text is sent to this server for scoring. Your dashboard "
                + "and conversation history are stored on this phone.", 14, MUTED, false);
        boolean enabled = settings.getBoolean(AppSettings.ENABLED, false);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Monitoring settings")
                .setView(form)
                .setPositiveButton("Connect and enable", null)
                .setNegativeButton("Close", null)
                .setNeutralButton(enabled ? "Pause" : "Clear history", (window, which) -> {
                    if (enabled) pauseMonitoring();
                    else clearHistory();
                })
                .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String address = url.getText().toString().trim();
            String secret = key.getText().toString().trim();
            AnalysisClient client;
            try {
                client = new AnalysisClient(address, secret);
            } catch (IllegalArgumentException error) {
                url.setError("Enter an HTTPS address and an API key");
                return;
            }
            Button connect = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            connect.setEnabled(false);
            connect.setText(R.string.connecting);
            new Thread(() -> {
                try {
                    if (!client.request("/mobile/connection", null).getBoolean("connected")) {
                        throw new IOException("Unexpected server response");
                    }
                    runOnUiThread(() -> {
                        if (!dialog.isShowing() || isDestroyed()) return;
                        AnalysisJob.cancel(this);
                        SharedPreferences.Editor editor = settings.edit().putString(AppSettings.URL, address)
                                .putString(AppSettings.TOKEN, secret).putBoolean(AppSettings.ENABLED, true)
                                .remove(AppSettings.CONNECTION_ERROR);
                        if (!enabled) editor.putLong(AppSettings.STARTED_AT, System.currentTimeMillis());
                        editor.apply();
                        AnalysisJob.schedule(this);
                        dialog.dismiss();
                        render(true);
                    });
                } catch (IOException | JSONException error) {
                    runOnUiThread(() -> {
                        if (!dialog.isShowing() || isDestroyed()) return;
                        url.setError(error instanceof AnalysisClient.HttpFailure
                                ? error.getMessage() : "Could not connect to the analysis server");
                        connect.setEnabled(true);
                        connect.setText(R.string.connect_and_enable);
                    });
                }
            }, "edupulse-connection").start();
        });
    }

    private void pauseMonitoring() {
        settings.edit().putBoolean(AppSettings.ENABLED, false).apply();
        AnalysisJob.cancel(this);
        getSystemService(NotificationManager.class).cancelAll();
        render(true);
    }

    private void clearHistory() {
        new AlertDialog.Builder(this).setTitle("Clear history on this phone?")
                .setMessage("This deletes captured messages, queued analyses, and dashboard results.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Clear history", (dialog, which) -> {
                    store.clear();
                    getSystemService(NotificationManager.class).cancelAll();
                    conversation = null;
                    render(false);
                }).show();
    }

    private void distribution(LinearLayout parent, String label, Map<String, Integer> values) {
        if (values.isEmpty()) return;
        add(parent, label, 14, INK, true);
        values.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .forEach(value -> add(parent, value.getKey() + "  ·  " + value.getValue(), 14, MUTED, false));
    }

    private void bar(LinearLayout box, String name, int value) {
        LinearLayout row = horizontal();
        row.addView(text(name, 13, MUTED, false), new LinearLayout.LayoutParams(dp(68), -2));
        android.widget.ProgressBar progress = new android.widget.ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgress(value);
        progress.setContentDescription(name + " severity " + value + " out of 100");
        row.addView(progress, new LinearLayout.LayoutParams(0, dp(8), 1));
        TextView score = text("  " + value, 13, INK, true);
        row.addView(score);
        box.addView(row);
    }

    private static void count(Map<String, Integer> values, String key) {
        if (!key.isEmpty()) values.put(key, values.getOrDefault(key, 0) + 1);
    }

    private static String percent(JSONObject result, String key) {
        return Math.round(result.optDouble(key, 0) * 100) + "%";
    }

    private static String join(JSONArray values) {
        StringBuilder result = new StringBuilder();
        for (int index = 0; index < values.length(); index++) {
            if (index > 0) result.append(", ");
            result.append(values.optString(index));
        }
        return result.toString();
    }

    private static JSONObject json(String value) {
        try {
            return new JSONObject(value);
        } catch (JSONException ignored) {
            return new JSONObject();
        }
    }

    private static String date(long time) {
        return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(time));
    }

    private LinearLayout horizontal() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(android.view.Gravity.CENTER_VERTICAL);
        return layout;
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(12), dp(16), dp(14));
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(Color.WHITE);
        fill.setCornerRadius(dp(16));
        fill.setStroke(dp(1), LINE);
        card.setBackground(fill);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(12), 0, dp(4));
        content.addView(card, params);
        return card;
    }

    private EditText field(LinearLayout parent, String hint, int inputType) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setInputType(inputType);
        field.setSingleLine(true);
        parent.addView(field, new LinearLayout.LayoutParams(-1, -2));
        return field;
    }

    private Button button(String label, Runnable action) {
        Button button = new Button(this, null, android.R.attr.borderlessButtonStyle);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(GREEN);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        if (bold) text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return text;
    }

    private void add(LinearLayout parent, String value, int size, int color, boolean bold) {
        TextView text = text(value, size, color, bold);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(4);
        parent.addView(text, params);
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }
}
