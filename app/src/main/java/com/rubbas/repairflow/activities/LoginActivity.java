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
    private String unlocked;
    private boolean showPicker, opening;

    private boolean ready(){
        return !isFinishing()&&!isDestroyed()&&!opening&&binding!=null
            &&getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED);
    }
    @Override protected void onPostResume(){
        super.onPostResume();
        binding.getRoot().post(()->{
            if(!ready())return;
            String report=SwitchReport.take();
            if(report!=null){showPicker=false;details(report);return;}
            if(unlocked!=null){String key=unlocked;unlocked=null;resumeAccount(key);}
            else if(showPicker){showPicker=false;chooseAccount();}
        });
    }
    private void details(String report){
        if(!ready())return;
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("RepairFlow diagnostics")
            .setMessage(report).setPositiveButton("Close",null).show();
    }
    @Override protected void onDestroy(){

        super.onDestroy();
    }
    private final androidx.activity.result.ActivityResultLauncher<Intent> deviceCheck = registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
        String key=pendingKey; pendingKey=null;
        if(result.getResultCode()==RESULT_OK && key!=null){
            unlocked=key;binding.getRoot().post(this::continueUnlock);
        }
    });
    private static final String PREFS = "repairflow_welcome";
    private static final String THEME_MODE = "theme_mode";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SwitchReport.install(this);SwitchReport.stage("Login");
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
        showPicker=savedInstanceState==null&&getIntent().getBooleanExtra("chooseAccount",false);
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
        setChecking(true);
        binding.loginSubmit.setText("Signing in…");
        final String key=AccountSessions.key(email);
        FirebaseAuth.getInstance(AccountSessions.app(this,key)).signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(task -> {
                    if(isFinishing()||isDestroyed())return;
                    setChecking(false);
                    binding.loginSubmit.setText(R.string.rf_login_signin);
                    if (task.isSuccessful() && ready()) {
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
        if(!ready()||accountBusy||pendingKey!=null)return;
        SwitchReport.stage("Choose account");
        java.util.Map<String,String> saved=AccountSessions.saved(this);
        if(saved.isEmpty()){Toast.makeText(this,"Sign in once to add an account.",Toast.LENGTH_SHORT).show();return;}
        android.widget.LinearLayout panel=binding.savedAccounts;
        if(panel.getVisibility()==android.view.View.VISIBLE){
            panel.setVisibility(android.view.View.GONE);
            binding.loginSaved.setText("Switch / use saved account");
            return;
        }
        panel.removeAllViews();
        for(java.util.Map.Entry<String,String> account:saved.entrySet()){
            String key=account.getKey();
            android.widget.Button row=(android.widget.Button)getLayoutInflater().inflate(R.layout.rf_workspace_button,panel,false);
            row.setText(account.getValue());
            row.setOnClickListener(v->unlockAccount(key));
            panel.addView(row);
        }
        panel.setVisibility(android.view.View.VISIBLE);
        binding.loginSaved.setText("Hide saved accounts");
        panel.post(()->{if(ready())binding.authScroll.smoothScrollTo(0,binding.loginSaved.getTop());});
    }
    private void continueUnlock(){
        if(ready()&&unlocked!=null){String key=unlocked;unlocked=null;resumeAccount(key);}
    }
    private void unlockAccount(String key){
        if(!ready()||accountBusy||pendingKey!=null)return;
        SwitchReport.stage("Screen lock");
        try {
        android.app.KeyguardManager km=(android.app.KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        if(km!=null&&km.isDeviceSecure()){
            Intent intent=km.createConfirmDeviceCredentialIntent("Unlock saved account","Confirm your device screen lock to switch accounts.");
            if(intent!=null){pendingKey=key;deviceCheck.launch(intent);return;}
        }
        }catch(RuntimeException ex){pendingKey=null;details(SwitchReport.describe(ex));return;}
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Screen lock required").setMessage("Set a PIN, pattern or password in Android settings to use saved-account switching securely. You can still sign in normally.").setPositiveButton("OK",null).show();
    }
    private void resumeAccount(String key){
        if(accountBusy||!ready())return;
        SwitchReport.stage("Verify session");
        try{
            FirebaseAuth a=FirebaseAuth.getInstance(AccountSessions.app(this,key));
            com.google.firebase.auth.FirebaseUser user=a.getCurrentUser();
            if(user==null){Toast.makeText(this,"Session expired. Sign in again.",Toast.LENGTH_LONG).show();return;}
            setChecking(true);
            user.getIdToken(true).addOnCompleteListener(t->{
                if(isFinishing()||isDestroyed())return;
                setChecking(false);
                com.google.firebase.auth.FirebaseUser current=a.getCurrentUser();
                if(!t.isSuccessful()||current==null||!user.getUid().equals(current.getUid())){
                    Toast.makeText(this,"Could not verify session. Sign in again.",Toast.LENGTH_LONG).show();return;
                }
                if(!ready())return;
                try{
                    SwitchReport.stage("Open dashboard");
                    AccountSessions.activate(this,key);
                    opening=true;
                    WorkspaceActivity.open(this);
                }catch(RuntimeException ex){
                    opening=false;AccountSessions.clearActive();details(SwitchReport.describe(ex));
                }
            });
        }catch(RuntimeException ex){setChecking(false);details(SwitchReport.describe(ex));}
    }
    private void setChecking(boolean busy){
        accountBusy=busy;
        binding.loginSubmit.setEnabled(!busy);binding.loginSaved.setEnabled(!busy);
        binding.loginCreate.setEnabled(!busy);binding.loginForgot.setEnabled(!busy);
        binding.loginTheme.setEnabled(!busy);
    }
}
