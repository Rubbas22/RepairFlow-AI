package com.rubbas.repairflow.activities;

import android.content.SharedPreferences;
import android.content.Intent;
import com.google.firebase.auth.FirebaseAuth;
import android.content.res.Configuration;
import android.os.Bundle;
import android.util.Patterns;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.WindowInsetsControllerCompat;
import com.rubbas.repairflow.R;
import com.rubbas.repairflow.databinding.ActivityLoginBinding;

public class LoginActivity extends AppCompatActivity {
    private ActivityLoginBinding binding;
    private static final String PREFS = "repairflow_welcome";
    private static final String THEME_MODE = "theme_mode";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        getDelegate().setLocalNightMode(prefs.getInt(THEME_MODE,
                AppCompatDelegate.MODE_NIGHT_YES));
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        AuthKeyboard.attach(binding.getRoot(), binding.authScroll, binding.loginHero);
        boolean dark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat controller = new WindowInsetsControllerCompat(
                getWindow(), binding.getRoot());
        controller.setAppearanceLightStatusBars(!dark);
        controller.setAppearanceLightNavigationBars(!dark);
        binding.loginBack.setOnClickListener(v -> finish());
        binding.loginTheme.setImageResource(dark ? R.drawable.rf_welcome_ic_sun
                : R.drawable.rf_welcome_ic_moon);
        binding.loginTheme.setContentDescription(getString(dark ? R.string.rf_welcome_light_mode
                : R.string.rf_welcome_dark_mode));
        binding.loginTheme.setOnClickListener(v -> {
            int next = dark ? AppCompatDelegate.MODE_NIGHT_NO : AppCompatDelegate.MODE_NIGHT_YES;
            prefs.edit().putInt(THEME_MODE, next).apply();
            getDelegate().setLocalNightMode(next);
        });
        binding.loginSubmit.setOnClickListener(v -> validate());
        binding.loginPassword.setOnEditorActionListener((v, action, event) -> {
            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                validate(); return true;
            }
            return false;
        });
        binding.loginForgot.setOnClickListener(v -> {
            Intent i = new Intent(this, ResetPasswordActivity.class);
            i.putExtra("email", binding.loginEmail.getText().toString().trim());
            startActivity(i);
        });
        binding.loginCreate.setOnClickListener(v -> startActivity(new Intent(this, SignupActivity.class)));
        if (savedInstanceState == null) {
            binding.loginHero.setAlpha(0.4f);
            binding.loginHero.setScaleX(0.94f);
            binding.loginHero.setScaleY(0.94f);
            binding.loginHero.animate().alpha(1f).scaleX(1f).scaleY(1f)
                    .setDuration(450).start();
        }
    }

    private void validate() {
        if (!binding.loginSubmit.isEnabled()) return;
        String email = binding.loginEmail.getText() == null ? "" :
                binding.loginEmail.getText().toString().trim();
        String password = binding.loginPassword.getText() == null ? "" :
                binding.loginPassword.getText().toString();
        binding.loginEmailBox.setError(null);
        binding.loginPasswordBox.setError(null);
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.loginEmailBox.setError(getString(R.string.rf_login_invalid_email));
            binding.loginEmail.requestFocus();
            return;
        }
        if (password.isEmpty()) {
            binding.loginPasswordBox.setError(getString(R.string.rf_login_invalid_password));
            binding.loginPassword.requestFocus();
            return;
        }
        binding.loginSubmit.setEnabled(false);
        binding.loginSubmit.setText("Signing in…");
        FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {
                    binding.loginSubmit.setEnabled(true);
                    binding.loginSubmit.setText(R.string.rf_login_signin);
                    if (task.isSuccessful()) {
                        WorkspaceActivity.open(this);
                    } else {
                        Toast.makeText(this, "Sign-in failed. Check your email, password and connection.", Toast.LENGTH_LONG).show();
                    }
                });
    }
}
