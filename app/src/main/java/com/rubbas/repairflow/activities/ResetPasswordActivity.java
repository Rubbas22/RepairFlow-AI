package com.rubbas.repairflow.activities;
import android.os.Bundle;
import android.util.Patterns;
import android.widget.EditText;
import android.widget.Button;
import com.google.firebase.auth.FirebaseAuth;
import com.rubbas.repairflow.R;
public class ResetPasswordActivity extends FlowActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);safeContent(R.layout.activity_rf_reset);
        EditText email=findViewById(R.id.flow_email); Button send=findViewById(R.id.flow_submit);
        email.setText(getIntent().getStringExtra("email")); findViewById(R.id.flow_back).setOnClickListener(v->finish());
        send.setOnClickListener(v->{String e=email.getText().toString().trim();
            if(!Patterns.EMAIL_ADDRESS.matcher(e).matches()){email.setError("Enter a valid email");return;}
            send.setEnabled(false); FirebaseAuth.getInstance().sendPasswordResetEmail(e).addOnCompleteListener(this,t->{
                send.setEnabled(true); if(t.isSuccessful()) {message("If the account exists, check your email for reset instructions.");finish();}
                else message("Could not send request. Check your connection and try again.");
            });
        });
        email.setOnEditorActionListener((v, action, event) -> {
            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) { if (send.isEnabled()) send.performClick(); return true; }
            return false;
        });
    }
}
