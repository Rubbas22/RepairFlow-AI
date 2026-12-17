package com.rubbas.repairflow.activities;
import android.os.Bundle;
import android.util.Patterns;
import android.widget.EditText;
import android.widget.Button;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FieldValue;
import com.rubbas.repairflow.R;
import java.util.HashMap;
import java.util.Map;

public class SignupActivity extends FlowActivity {
    private EditText name,email,phone,password,confirm;
    private Button submit;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); safeContent(R.layout.activity_rf_signup);
        name=findViewById(R.id.flow_name); email=findViewById(R.id.flow_email); phone=findViewById(R.id.flow_phone);
        password=findViewById(R.id.flow_password); confirm=findViewById(R.id.flow_confirm); submit=findViewById(R.id.flow_submit);
        findViewById(R.id.flow_back).setOnClickListener(v->finish());
        submit.setOnClickListener(v->register());
        confirm.setOnEditorActionListener((v, action, event) -> {
            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) { register(); return true; }
            return false;
        });
    }
    static Map<String,Object> profile(FirebaseUser u,String name,String phone) {
        Map<String,Object> m=new HashMap<>(); m.put("uid",u.getUid()); m.put("name",name); m.put("email",u.getEmail());
        m.put("phone",phone); m.put("role","customer"); m.put("createdAt",FieldValue.serverTimestamp()); return m;
    }
    private void register() {
        if (!submit.isEnabled()) return;
        String n=name.getText().toString().trim(), e=email.getText().toString().trim(), ph=phone.getText().toString().trim(), pw=password.getText().toString();
        if(n.length()<2 || n.length()>100){name.setError("Enter 2–100 characters");return;}
        if(!Patterns.EMAIL_ADDRESS.matcher(e).matches()){email.setError("Enter a valid email");return;}
        if(!ph.isEmpty() && !ph.matches("[+0-9 ()-]{7,25}")){phone.setError("Enter a valid phone number");return;}
        if(pw.length()<8){password.setError("Use at least 8 characters");return;}
        if(!pw.equals(confirm.getText().toString())){confirm.setError("Passwords do not match");return;}
        submit.setEnabled(false);
        final String key=AccountSessions.key(e);
        final com.google.firebase.FirebaseApp app=AccountSessions.app(this,key);
        final FirebaseAuth auth=FirebaseAuth.getInstance(app);
        auth.createUserWithEmailAndPassword(e,pw).addOnCompleteListener(this,t->{
            if(!t.isSuccessful()){submit.setEnabled(true);message("Could not create account. Check your connection or try signing in if already registered.");return;}
            FirebaseUser u=auth.getCurrentUser();
            if(u==null){submit.setEnabled(true);return;}
            FirebaseFirestore.getInstance(app).collection("users").document(u.getUid()).set(profile(u,n,ph)).addOnCompleteListener(this,w->{
                submit.setEnabled(true);
                if(!w.isSuccessful()) message("Account created, but profile setup needs retry. Sign in to finish setup.");
                AccountSessions.activate(this,key);
                password.setText("");confirm.setText("");
                WorkspaceActivity.open(this);
            });
        });
    }
}
