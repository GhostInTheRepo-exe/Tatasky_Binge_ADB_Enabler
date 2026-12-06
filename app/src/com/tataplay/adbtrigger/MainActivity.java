package com.tataplay.adbtrigger;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.StateSet;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Android TV utility activity for toggling ADB debugging on the Tata Play Binge+
 * (Technicolor usw4026tat) set-top box via the operator launcher gateway.
 */
public class MainActivity extends Activity {
    private static final String ACTION_LAUNCHER_CONTROL = "tv.accedo.studio.paytv.tatasky.LAUNCHER_ACTION";
    private static final String PKG_LAUNCHER = "tv.accedo.studio.paytv.tatasky";
    private static final String ACTION_TECH_DEV_ENABLE = "technicolor.intent.action.DEVELOPER_ENABLE";
    private static final String PKG_ADB_ENABLER = "com.technicolor.tv.settings.device.adbenabler";

    private static final int POLL_INTERVAL_MS = 2000;
    private static final int PULSE_DELAY_MS = 500;
    private static final int VERIFY_DELAY_MS = 900;

    private LinearLayout badgeContainer;
    private TextView liveStateBadge;
    private TextView actionLogText;
    private TextView propAdbEnabledText;
    private TextView permStatusText;
    private TextView activeModeText;
    private Button autoBootBtn;
    private Handler handler;

    private final Runnable statusChecker = new Runnable() {
        @Override
        public void run() {
            refreshLiveStatus();
            if (handler != null) {
                handler.postDelayed(this, POLL_INTERVAL_MS);
            }
        }
    };

    private int dp(float dp) {
        return (int) (dp * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handler = new Handler(Looper.getMainLooper());

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);

        GradientDrawable windowBg = new GradientDrawable();
        windowBg.setColor(Color.parseColor("#121212"));
        getWindow().setBackgroundDrawable(windowBg);

        LinearLayout rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.HORIZONTAL);
        rootLayout.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        rootLayout.setWeightSum(100f);
        rootLayout.setPadding(dp(28), dp(20), dp(28), dp(20));

        // LEFT PANEL: Controls (40%)
        ScrollView leftScrollView = new ScrollView(this);
        leftScrollView.setVerticalScrollBarEnabled(false);
        leftScrollView.setFillViewport(true);
        LinearLayout.LayoutParams leftScrollParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 40f);
        leftScrollParams.setMargins(0, 0, dp(14), 0);
        leftScrollView.setLayoutParams(leftScrollParams);

        LinearLayout leftPanel = createCardPanel(16, 16);

        TextView brandTitle = new TextView(this);
        brandTitle.setText("Tata Play Binge+ ADB");
        brandTitle.setTextSize(16);
        brandTitle.setTextColor(Color.parseColor("#FFFFFF"));
        brandTitle.setTypeface(Typeface.DEFAULT_BOLD);
        brandTitle.setPadding(0, 0, 0, dp(6));
        leftPanel.addView(brandTitle);

        badgeContainer = new LinearLayout(this);
        badgeContainer.setOrientation(LinearLayout.HORIZONTAL);
        badgeContainer.setGravity(Gravity.CENTER_VERTICAL);
        badgeContainer.setPadding(dp(10), dp(6), dp(10), dp(6));

        liveStateBadge = new TextView(this);
        liveStateBadge.setText("SYSTEM ADB: CHECKING...");
        liveStateBadge.setTextSize(12);
        liveStateBadge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        liveStateBadge.setTextColor(Color.parseColor("#FFFFFF"));
        badgeContainer.addView(liveStateBadge);
        leftPanel.addView(badgeContainer);

        leftPanel.addView(createVerticalSpacer(dp(14)));

        TextView controlsLabel = new TextView(this);
        controlsLabel.setText("ACTIONS");
        controlsLabel.setTextSize(11);
        controlsLabel.setTextColor(Color.parseColor("#888888"));
        controlsLabel.setTypeface(Typeface.DEFAULT_BOLD);
        controlsLabel.setPadding(0, 0, 0, dp(6));
        leftPanel.addView(controlsLabel);

        Button forceOnBtn = createTvButton("1. Force ADB ON");
        forceOnBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setAdbEnabled(true);
            }
        });
        leftPanel.addView(forceOnBtn);

        leftPanel.addView(createVerticalSpacer(dp(10)));

        Button forceOffBtn = createTvButton("2. Force ADB OFF");
        forceOffBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setAdbEnabled(false);
            }
        });
        leftPanel.addView(forceOffBtn);

        leftPanel.addView(createVerticalSpacer(dp(10)));

        autoBootBtn = createTvButton("3. Auto-Enable on Boot: OFF");
        autoBootBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleAutoBoot();
            }
        });
        leftPanel.addView(autoBootBtn);

        leftPanel.addView(createVerticalSpacer(dp(12)));

        actionLogText = new TextView(this);
        actionLogText.setText("Ready. Use remote D-pad to select Force ADB ON or OFF.");
        actionLogText.setTextSize(11);
        actionLogText.setTextColor(Color.parseColor("#AAAAAA"));
        actionLogText.setPadding(0, dp(4), 0, 0);
        actionLogText.setLineSpacing(dp(2), 1.0f);
        leftPanel.addView(actionLogText);

        leftScrollView.addView(leftPanel);
        rootLayout.addView(leftScrollView);

        // RIGHT PANEL: Specifications & Guide (60%)
        ScrollView rightScrollView = new ScrollView(this);
        rightScrollView.setVerticalScrollBarEnabled(false);
        rightScrollView.setFillViewport(true);
        rightScrollView.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 60f));

        LinearLayout rightPanel = createCardPanel(18, 16);

        rightPanel.addView(createSectionHeader("DEVICE SPECIFICATIONS"));
        rightPanel.addView(createInfoRow("Device Model:", Build.MANUFACTURER + " " + Build.MODEL));
        rightPanel.addView(createInfoRow("Android OS:", "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"));
        rightPanel.addView(createInfoRow("Security Patch:", Build.VERSION.SECURITY_PATCH));

        propAdbEnabledText = createInfoRow("Settings.Global.adb_enabled:", "Reading...");
        rightPanel.addView(propAdbEnabledText);
        permStatusText = createInfoRow("WRITE_SECURE_SETTINGS:", "Checking...");
        rightPanel.addView(permStatusText);
        activeModeText = createInfoRow("Active Toggle Path:", "Checking...");
        rightPanel.addView(activeModeText);
        rightPanel.addView(createInfoRow("Launcher Gateway:", ACTION_LAUNCHER_CONTROL));
        rightPanel.addView(createInfoRow("Privileged Target:", PKG_ADB_ENABLER));
        rightPanel.addView(createInfoRow("Wireless Debugging:", "NOT SUPPORTED (Omitted by OEM)"));

        rightPanel.addView(createVerticalSpacer(dp(10)));
        rightPanel.addView(createSectionHeader("USB CABLE CONNECTION GUIDE"));

        rightPanel.addView(createInstructionCard(
                "Step 1: Set USB Mode to Client",
                "- Open Settings -> Device Preferences -> Developer Options.\n"
                + "- Set 'Change USB Mode' to 'Client' (persist.sys.usb.config.mode = client).\n"
                + "- Host mode is for flash drives; Client mode is required for PC connection."
        ));

        rightPanel.addView(createVerticalSpacer(dp(5)));

        rightPanel.addView(createInstructionCard(
                "Step 2: Connect USB-A Cable to PC",
                "- Connect a USB-A male-to-male cable between PC and STB.\n"
                + "- On workstation terminal, run: adb devices\n"
                + "- Accept the RSA prompt on TV ('Always Allow')."
        ));

        rightPanel.addView(createVerticalSpacer(dp(5)));

        rightPanel.addView(createInstructionCard(
                "Step 3: Launcherless & De-Telemetry Setup (Recommended)",
                "- After first USB connection, run once from PC:\n"
                + "  adb shell pm grant com.tataplay.adbtrigger android.permission.WRITE_SECURE_SETTINGS\n"
                + "- Disable KPI telemetry: adb shell pm disable-user --user 0 tv.accedo.studio.kpi.tataplay\n"
                + "- Once GRANTED, ADB toggles work directly without the stock launcher."
        ));

        rightScrollView.addView(rightPanel);
        rootLayout.addView(rightScrollView);

        setContentView(rootLayout);
        forceOnBtn.requestFocus();
        refreshAutoBootButton();
        refreshLiveStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAutoBootButton();
        refreshLiveStatus();
        if (handler != null) {
            handler.removeCallbacks(statusChecker);
            handler.post(statusChecker);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (handler != null) {
            handler.removeCallbacks(statusChecker);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (handler != null) {
            handler.removeCallbacksAndMessages(null);
            handler = null;
        }
    }

    private LinearLayout createCardPanel(int padX, int padY) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.parseColor("#1C1C1C"));
        cardBg.setCornerRadius(dp(6));
        cardBg.setStroke(dp(1), Color.parseColor("#333333"));
        panel.setBackground(cardBg);
        panel.setPadding(dp(padX), dp(padY), dp(padX), dp(padY));
        return panel;
    }

    private boolean hasWriteSecureSettings() {
        return checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void refreshAutoBootButton() {
        if (autoBootBtn == null) {
            return;
        }
        SharedPreferences prefs = getSharedPreferences(BootReceiver.PREFS_NAME, MODE_PRIVATE);
        boolean enabled = prefs.getBoolean(BootReceiver.KEY_AUTO_BOOT, false);
        autoBootBtn.setText("3. Auto-Enable on Boot: " + (enabled ? "ON" : "OFF"));
    }

    private void toggleAutoBoot() {
        if (!hasWriteSecureSettings()) {
            String msg = "Grant WRITE_SECURE_SETTINGS via ADB first to use Auto-Enable on Boot.";
            actionLogText.setText(msg);
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
            return;
        }
        SharedPreferences prefs = getSharedPreferences(BootReceiver.PREFS_NAME, MODE_PRIVATE);
        boolean next = !prefs.getBoolean(BootReceiver.KEY_AUTO_BOOT, false);
        prefs.edit().putBoolean(BootReceiver.KEY_AUTO_BOOT, next).apply();
        refreshAutoBootButton();
        String msg = "Auto-Enable ADB on Boot: " + (next ? "ENABLED" : "DISABLED");
        actionLogText.setText(msg);
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    /**
     * Toggles ADB directly via WRITE_SECURE_SETTINGS when granted, falling back
     * to the operator launcher broadcast gateway for zero-ADB initial bootstrap.
     */
    private void setAdbEnabled(final boolean enable) {
        final String actionLabel = enable ? "Force ADB ON" : "Force ADB OFF";

        if (hasWriteSecureSettings()) {
            try {
                boolean ok = Settings.Global.putInt(
                        getContentResolver(),
                        Settings.Global.ADB_ENABLED,
                        enable ? 1 : 0
                );
                int state = refreshLiveStatus();
                String msg = ok
                        ? actionLabel + ": Direct WRITE_SECURE_SETTINGS OK (adb_enabled = " + state + ")."
                        : actionLabel + ": putInt returned false (adb_enabled = " + state + ").";
                actionLogText.setText(msg);
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                return;
            } catch (SecurityException se) {
                actionLogText.setText("Direct write denied; falling back to broadcast...");
            }
        }

        actionLogText.setText("Dispatched " + actionLabel + " via launcher gateway...");

        if (!sendAdbBroadcasts(enable, actionLabel + " sent!")) {
            return;
        }

        if (handler == null) {
            return;
        }

        // Send a confirmation pulse to handle cases where the launcher receiver is cold-started.
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                sendAdbBroadcasts(enable, null);
            }
        }, PULSE_DELAY_MS);

        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                int state = refreshLiveStatus();
                int expected = enable ? 1 : 0;
                if (state == expected) {
                    actionLogText.setText(actionLabel + ": Verified (adb_enabled = " + state + ").");
                } else {
                    actionLogText.setText(actionLabel + ": Dispatched, but adb_enabled is " + state
                            + ". Grant WRITE_SECURE_SETTINGS via ADB for launcherless mode.");
                }
            }
        }, VERIFY_DELAY_MS);
    }

    private boolean sendAdbBroadcasts(boolean enable, String toastMessage) {
        try {
            Intent launcherIntent = new Intent(ACTION_LAUNCHER_CONTROL);
            launcherIntent.setPackage(PKG_LAUNCHER);
            launcherIntent.putExtra("LauncherControlActionParams", "ADB_TOGGLE");
            launcherIntent.putExtra("extraParams", "{\"enableAdb\":" + enable + "}");
            launcherIntent.putExtra("requestID", "adb_trigger_" + System.currentTimeMillis());
            sendBroadcast(launcherIntent);

            // Best-effort direct broadcast fallback to the Technicolor system receiver.
            try {
                Intent directIntent = new Intent(ACTION_TECH_DEV_ENABLE);
                directIntent.setPackage(PKG_ADB_ENABLER);
                directIntent.putExtra("toggle_value", enable);
                sendBroadcast(directIntent);
            } catch (Throwable ignored) {
            }

            if (toastMessage != null) {
                actionLogText.setText(toastMessage);
                Toast.makeText(this, toastMessage, Toast.LENGTH_SHORT).show();
            }
            return true;
        } catch (Exception e) {
            String err = "Error: " + e.getMessage();
            actionLogText.setText(err);
            Toast.makeText(this, err, Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    private Button createTvButton(String label) {
        final Button btn = new Button(this);
        btn.setText(label);
        btn.setTextSize(12);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        btn.setPadding(dp(12), dp(8), dp(12), dp(8));
        btn.setMinHeight(dp(36));
        btn.setMinimumHeight(dp(36));
        btn.setFocusable(true);
        btn.setFocusableInTouchMode(true);

        StateListDrawable sld = new StateListDrawable();

        GradientDrawable focusedBg = new GradientDrawable();
        focusedBg.setColor(Color.parseColor("#FFFFFF"));
        focusedBg.setCornerRadius(dp(4));

        GradientDrawable normalBg = new GradientDrawable();
        normalBg.setColor(Color.parseColor("#282828"));
        normalBg.setCornerRadius(dp(4));
        normalBg.setStroke(dp(1), Color.parseColor("#444444"));

        sld.addState(new int[]{android.R.attr.state_focused}, focusedBg);
        sld.addState(StateSet.WILD_CARD, normalBg);
        btn.setBackground(sld);

        btn.setTextColor(Color.parseColor("#FFFFFF"));
        btn.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                btn.setTextColor(hasFocus ? Color.parseColor("#000000") : Color.parseColor("#FFFFFF"));
            }
        });

        return btn;
    }

    private TextView createSectionHeader(String title) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(10);
        tv.setTextColor(Color.parseColor("#888888"));
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, 0, 0, dp(3));
        return tv;
    }

    private TextView createInfoRow(String label, String value) {
        TextView tv = new TextView(this);
        tv.setText(label + " " + value);
        tv.setTextSize(10);
        tv.setTextColor(Color.parseColor("#CCCCCC"));
        tv.setPadding(0, dp(1), 0, dp(1));
        return tv;
    }

    private LinearLayout createInstructionCard(String title, String body) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.parseColor("#141414"));
        cardBg.setCornerRadius(dp(4));
        cardBg.setStroke(dp(1), Color.parseColor("#2E2E2E"));
        card.setBackground(cardBg);
        card.setPadding(dp(10), dp(6), dp(10), dp(6));

        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextSize(10);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setTextColor(Color.parseColor("#FFFFFF"));
        titleView.setPadding(0, 0, 0, dp(2));
        card.addView(titleView);

        TextView bodyView = new TextView(this);
        bodyView.setText(body);
        bodyView.setTextSize(10);
        bodyView.setTextColor(Color.parseColor("#888888"));
        bodyView.setLineSpacing(dp(1), 1.0f);
        card.addView(bodyView);

        return card;
    }

    private View createVerticalSpacer(int height) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height));
        return v;
    }

    private int refreshLiveStatus() {
        int state = -1;
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(4));

        try {
            state = Settings.Global.getInt(getContentResolver(), Settings.Global.ADB_ENABLED, -1);

            if (state == 1) {
                liveStateBadge.setText("SYSTEM ADB: ENABLED (1)");
                badgeBg.setColor(Color.parseColor("#15803D"));
                badgeBg.setStroke(dp(1), Color.parseColor("#22C55E"));
                if (propAdbEnabledText != null) {
                    propAdbEnabledText.setText("Settings.Global.adb_enabled: 1 (ACTIVE)");
                }
            } else if (state == 0) {
                liveStateBadge.setText("SYSTEM ADB: DISABLED (0)");
                badgeBg.setColor(Color.parseColor("#B91C1C"));
                badgeBg.setStroke(dp(1), Color.parseColor("#EF4444"));
                if (propAdbEnabledText != null) {
                    propAdbEnabledText.setText("Settings.Global.adb_enabled: 0 (INACTIVE)");
                }
            } else {
                liveStateBadge.setText("SYSTEM ADB: UNKNOWN (" + state + ")");
                badgeBg.setColor(Color.parseColor("#333333"));
                badgeBg.setStroke(dp(1), Color.parseColor("#555555"));
                if (propAdbEnabledText != null) {
                    propAdbEnabledText.setText("Settings.Global.adb_enabled: " + state);
                }
            }
        } catch (Exception e) {
            liveStateBadge.setText("SYSTEM ADB: " + e.getMessage());
            badgeBg.setColor(Color.parseColor("#333333"));
        }

        boolean hasDirectPerm = hasWriteSecureSettings();
        if (permStatusText != null) {
            permStatusText.setText("WRITE_SECURE_SETTINGS: "
                    + (hasDirectPerm ? "GRANTED (Launcherless Ready)" : "NOT GRANTED (Run pm grant)"));
        }
        if (activeModeText != null) {
            activeModeText.setText("Active Toggle Path: "
                    + (hasDirectPerm ? "Direct Settings.Global.putInt" : "LauncherControlReceiver Fallback"));
        }

        liveStateBadge.setTextColor(Color.parseColor("#FFFFFF"));
        if (badgeContainer != null) {
            badgeContainer.setBackground(badgeBg);
        }
        return state;
    }
}
