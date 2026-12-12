package com.rubbas.repairflow.activities;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.rubbas.repairflow.R;
import com.rubbas.repairflow.databinding.ActivityWelcomeBinding;

public class WelcomeActivity extends AppCompatActivity {

    private static final String PREFS = "repairflow_welcome";
    private static final String THEME_MODE = "theme_mode";
    private ActivityWelcomeBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SharedPreferences preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        getDelegate().setLocalNightMode(preferences.getInt(THEME_MODE,
                AppCompatDelegate.MODE_NIGHT_YES));
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityWelcomeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(binding.getRoot());

        boolean dark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat controller = new WindowInsetsControllerCompat(
                getWindow(), binding.getRoot());
        controller.setAppearanceLightStatusBars(!dark);
        controller.setAppearanceLightNavigationBars(!dark);

        String title = getString(R.string.rf_welcome_title);
        SpannableString styledTitle = new SpannableString(title);
        int start = title.indexOf(' ') + 1;
        if (start > 0) {
            styledTitle.setSpan(new ForegroundColorSpan(ContextCompat.getColor(this,
                    R.color.rf_welcome_highlight)), start, title.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        binding.welcomeTitle.setText(styledTitle);

        binding.themeToggle.setImageResource(dark ? R.drawable.rf_welcome_ic_sun
                : R.drawable.rf_welcome_ic_moon);
        binding.themeToggle.setContentDescription(getString(dark
                ? R.string.rf_welcome_light_mode : R.string.rf_welcome_dark_mode));
        binding.themeToggle.setOnClickListener(view -> {
            int next = dark ? AppCompatDelegate.MODE_NIGHT_NO
                    : AppCompatDelegate.MODE_NIGHT_YES;
            preferences.edit().putInt(THEME_MODE, next).apply();
            getDelegate().setLocalNightMode(next);
        });

        // Temporary until the real authentication activities are created.
        binding.getStartedButton.setOnClickListener(view -> Toast.makeText(this,
                R.string.rf_welcome_signup_pending, Toast.LENGTH_SHORT).show());
        binding.signInButton.setOnClickListener(view -> {

            Intent intent = new Intent(
                    WelcomeActivity.this,
                    LoginActivity.class
            );

            startActivity(intent);
        });

        if (savedInstanceState == null) {
            binding.welcomeContent.setAlpha(0f);
            binding.welcomeContent.setTranslationY(20f * getResources().getDisplayMetrics().density);
            binding.welcomeContent.animate().alpha(1f).translationY(0f)
                    .setDuration(450).start();
        }
    }
    @Override
    protected void onResume() {
        super.onResume();

        int savedMode = getSharedPreferences(
                PREFS, MODE_PRIVATE
        ).getInt(
                THEME_MODE,
                AppCompatDelegate.MODE_NIGHT_YES
        );

        if (getDelegate().getLocalNightMode() != savedMode) {
            getDelegate().setLocalNightMode(savedMode);
        }
    }
}
