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
    private boolean accountBusy;
    private String pendingKey;
    private final androidx.activity.result.ActivityResultLauncher<Intent> deviceCheck = registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
        String key=pendingKey; pendingKey=null;
        if(result.getResultCode()==RESULT_OK && key!=null) resumeAccount(key);
    });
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
        binding.loginSaved.setOnClickListener(v -> chooseAccount());
        binding.loginSaved.setVisibility(AccountSessions.saved(this).isEmpty()?android.view.View.GONE:android.view.View.VISIBLE);
        if(savedInstanceState!=null)pendingKey=savedInstanceState.getString("pendingKey");
        if(savedInstanceState==null&&getIntent().getBooleanExtra("chooseAccount",false))binding.getRoot().post(this::chooseAccount);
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
        if (accountBusy || pendingKey!=null || !binding.loginSubmit.isEnabled()) return;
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
        final String key=AccountSessions.key(email);
        accountBusy=true;
        FirebaseAuth.getInstance(AccountSessions.app(this,key)).signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {
                    accountBusy=false;
                    binding.loginSubmit.setEnabled(true);
                    binding.loginSubmit.setText(R.string.rf_login_signin);
                    if (task.isSuccessful()) {
                        AccountSessions.activate(this,key);
                        binding.loginPassword.setText("");
                        WorkspaceActivity.open(this);
                    } else {
                        Toast.makeText(this, "Sign-in failed. Check your email, password and connection.", Toast.LENGTH_LONG).show();
                    }
                });
    }
    @Override protected void onSaveInstanceState(Bundle state){state.putString("pendingKey",pendingKey);super.onSaveInstanceState(state);}
    private void chooseAccount(){
        if(accountBusy||pendingKey!=null)return;
        java.util.Map<String,String> saved=AccountSessions.saved(this);
        if(saved.isEmpty()){Toast.makeText(this,"Sign in once to add an account.",Toast.LENGTH_SHORT).show();return;}
        String[] keys=saved.keySet().toArray(new String[0]);String[] labels=saved.values().toArray(new String[0]);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Switch account").setItems(labels,(d,i)->unlockAccount(keys[i])).setNegativeButton("Add another / cancel",null).show();
    }
    private void unlockAccount(String key){
        android.app.KeyguardManager km=(android.app.KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        if(km!=null&&km.isDeviceSecure()){
            Intent intent=km.createConfirmDeviceCredentialIntent("Unlock saved account","Confirm your device screen lock to switch accounts.");
            if(intent!=null){pendingKey=key;deviceCheck.launch(intent);return;}
        }
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Screen lock required").setMessage("Set a PIN, pattern or password in Android settings to use saved-account switching securely. You can still sign in normally.").setPositiveButton("OK",null).show();
    }
    private void resumeAccount(String key){
        if(accountBusy)return;
        FirebaseAuth a=FirebaseAuth.getInstance(AccountSessions.app(this,key));
        if(a.getCurrentUser()==null){Toast.makeText(this,"Session expired. Sign in again.",Toast.LENGTH_LONG).show();return;}
        accountBusy=true;binding.loginSubmit.setEnabled(false);binding.loginSaved.setEnabled(false);
        a.getCurrentUser().getIdToken(true).addOnCompleteListener(this,t->{
            accountBusy=false;binding.loginSubmit.setEnabled(true);binding.loginSaved.setEnabled(true);
            if(t.isSuccessful()&&a.getCurrentUser()!=null){AccountSessions.activate(this,key);WorkspaceActivity.open(this);}
            else Toast.makeText(this,"Could not restore account. Check internet or sign in again.",Toast.LENGTH_LONG).show();
        });
    }
}
