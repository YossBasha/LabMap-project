package com.example.labmap;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.widget.SwitchCompat;

import java.util.Locale;

@SuppressLint("SetTextI18n")
public class DebugClockOverlay {
    private boolean useSimulatedClock = false;
    private int simulatedMinutesOfDay = 10 * 60 + 30;
    private int simulatedDayIndex = 0;
    private boolean expanded = false;

    public boolean isSimulated() {
        return useSimulatedClock;
    }

    public int getSimulatedMinutesOfDay() {
        return simulatedMinutesOfDay;
    }

    public int getSimulatedDayIndex() {
        return simulatedDayIndex;
    }

    public void attach(Activity activity, Runnable onClockChanged) {
        ViewGroup content = activity.findViewById(android.R.id.content);
        if (content == null) return;

        View existing = content.findViewWithTag("debug_clock_overlay");
        if (existing != null) {
            content.removeView(existing);
        }

        float density = activity.getResources().getDisplayMetrics().density;
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.parseColor("#E6161B18"));
        cardBg.setCornerRadius(Math.round(14 * density));
        cardBg.setStroke(Math.round(1 * density), Color.parseColor("#B8F87B"));

        FrameLayout.LayoutParams wrapperParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        if (expanded) {
            wrapperParams.gravity = Gravity.TOP | Gravity.END;
            wrapperParams.setMargins(dp(density, 12), dp(density, 56), dp(density, 12), dp(density, 12));
        } else {
            wrapperParams.gravity = Gravity.BOTTOM | Gravity.END;
            wrapperParams.setMargins(dp(density, 12), dp(density, 12), dp(density, 12), dp(density, 86));
        }

        LinearLayout container = new LinearLayout(activity);
        container.setTag("debug_clock_overlay");
        container.setOrientation(LinearLayout.VERTICAL);
        container.setBackground(cardBg);
        container.setPadding(dp(density, 12), dp(density, 8), dp(density, 12), dp(density, 8));
        container.setElevation(dp(density, 10));

        if (!expanded) {
            TextView pill = new TextView(activity);
            pill.setText(useSimulatedClock ? "⏱ " + formatMinutes(simulatedMinutesOfDay) : "⏱ Clock");
            pill.setTextColor(Color.parseColor("#B8F87B"));
            pill.setTextSize(12f);
            pill.setTypeface(null, Typeface.BOLD);
            pill.setOnClickListener(v -> {
                expanded = true;
                attach(activity, onClockChanged);
            });
            container.addView(pill);
            content.addView(container, wrapperParams);
            return;
        }

        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        SwitchCompat modeSwitch = new SwitchCompat(activity);
        modeSwitch.setText("Test Time ");
        modeSwitch.setTextColor(Color.WHITE);
        modeSwitch.setTextSize(12f);
        modeSwitch.setChecked(useSimulatedClock);

        TextView timeLabel = new TextView(activity);
        timeLabel.setTextColor(Color.parseColor("#B8F87B"));
        timeLabel.setTextSize(12f);
        timeLabel.setTypeface(null, Typeface.BOLD);
        timeLabel.setText(useSimulatedClock ? formatMinutes(simulatedMinutesOfDay) : "Live");
        timeLabel.setPadding(dp(density, 6), 0, dp(density, 10), 0);

        TextView collapseBtn = new TextView(activity);
        collapseBtn.setText("✕");
        collapseBtn.setTextColor(Color.parseColor("#9AA59E"));
        collapseBtn.setTextSize(13f);
        collapseBtn.setPadding(dp(density, 6), dp(density, 2), dp(density, 2), dp(density, 2));
        collapseBtn.setOnClickListener(v -> {
            expanded = false;
            attach(activity, onClockChanged);
        });

        topRow.addView(modeSwitch);
        topRow.addView(timeLabel);
        topRow.addView(collapseBtn);
        container.addView(topRow);

        LinearLayout dayRow = new LinearLayout(activity);
        dayRow.setOrientation(LinearLayout.HORIZONTAL);
        dayRow.setPadding(0, dp(density, 4), 0, dp(density, 4));
        String[] shortDays = {"Sun", "Mon", "Tue", "Wed", "Thu"};
        TextView[] dayButtons = new TextView[5];

        for (int i = 0; i < 5; i++) {
            final int dIdx = i;
            TextView btn = new TextView(activity);
            btn.setText(shortDays[i]);
            btn.setTextSize(11f);
            btn.setPadding(dp(density, 7), dp(density, 3), dp(density, 7), dp(density, 3));
            dayButtons[i] = btn;
            btn.setOnClickListener(v -> {
                simulatedDayIndex = dIdx;
                if (!useSimulatedClock) {
                    useSimulatedClock = true;
                    modeSwitch.setChecked(true);
                }
                refreshDayButtons(dayButtons, density);
                timeLabel.setText(formatMinutes(simulatedMinutesOfDay));
                onClockChanged.run();
            });
            dayRow.addView(btn);
        }
        refreshDayButtons(dayButtons, density);
        container.addView(dayRow);

        SeekBar slider = new SeekBar(activity);
        slider.setMax(40);
        int initialProgress = Math.max(0, Math.min(40, (simulatedMinutesOfDay - 480) / 15));
        slider.setProgress(initialProgress);
        slider.setLayoutParams(new LinearLayout.LayoutParams(dp(density, 210), ViewGroup.LayoutParams.WRAP_CONTENT));

        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                simulatedMinutesOfDay = 480 + progress * 15;
                if (!useSimulatedClock) {
                    useSimulatedClock = true;
                    modeSwitch.setChecked(true);
                }
                timeLabel.setText(formatMinutes(simulatedMinutesOfDay));
                onClockChanged.run();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        modeSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            useSimulatedClock = isChecked;
            timeLabel.setText(useSimulatedClock ? formatMinutes(simulatedMinutesOfDay) : "Live");
            onClockChanged.run();
        });

        container.addView(slider);
        content.addView(container, wrapperParams);
    }

    private void refreshDayButtons(TextView[] buttons, float density) {
        for (int i = 0; i < buttons.length; i++) {
            boolean selected = (i == simulatedDayIndex);
            buttons[i].setTextColor(selected ? Color.parseColor("#111613") : Color.parseColor("#C7D0CA"));
            buttons[i].setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(density, 6));
            bg.setColor(selected ? Color.parseColor("#B8F87B") : Color.TRANSPARENT);
            buttons[i].setBackground(bg);
        }
    }

    private String formatMinutes(int totalMinutes) {
        int hour24 = (totalMinutes / 60) % 24;
        int min = totalMinutes % 60;
        String amPm = (hour24 >= 12) ? "PM" : "AM";
        int hour12 = hour24 % 12;
        if (hour12 == 0) hour12 = 12;
        return String.format(Locale.US, "%d:%02d %s", hour12, min, amPm);
    }

    private int dp(float density, int value) {
        return Math.round(value * density);
    }
}
