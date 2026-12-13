package com.rubbas.repairflow.activities;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.rubbas.repairflow.R;

public class SplashActivity extends AppCompatActivity {

    private static final long SPLASH_DURATION = 2500L;

    private final Handler handler =
            new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_splash);

        ImageView logo = findViewById(R.id.splashLogo);
        TextView title = findViewById(R.id.splashTitle);
        TextView tagline = findViewById(R.id.splashTagline);

        // Initial animation state
        logo.setAlpha(0.65f);
        logo.setScaleX(0.85f);
        logo.setScaleY(0.85f);

        title.setAlpha(0f);
        title.setTranslationY(25f);

        tagline.setAlpha(0f);
        tagline.setTranslationY(15f);

        // Logo animation
        logo.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(800)
                .setInterpolator(new DecelerateInterpolator())
                .start();

        // Application title animation
        title.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(200)
                .setDuration(650)
                .start();

        // Tagline animation
        tagline.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(400)
                .setDuration(650)
                .start();

        // Navigate to welcome screen
        handler.postDelayed(() -> {

            Intent intent = new Intent(
                    SplashActivity.this,
                    com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() == null
                            ? WelcomeActivity.class : WorkspaceActivity.class
            );

            startActivity(intent);
            finish();

        }, SPLASH_DURATION);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}