package com.rubbas.repairflow.activities;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.graphics.drawable.GradientDrawable;
import androidx.core.content.ContextCompat;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;
import com.rubbas.repairflow.R;
import com.rubbas.repairflow.ai.RepairIntentModel;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Offline intent inference; live record answers are read-only and authorized by Firestore. */
public final class RepairAssistantActivity extends FlowActivity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private FirebaseAuth auth;
    private FirebaseFirestore db;
    private RepairIntentModel model; // only accessed on worker
    private String uid;
    private boolean ready=false,busy=false,closed=false;
    private EditText input;
    private TextView state;
    private ScrollView scroll;
    private LinearLayout messages;
    private View send;
    private final FirebaseAuth.AuthStateListener accountListener=a->{if(!sameUser())finish();};
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        com.google.firebase.FirebaseApp app=AccountSessions.current(this);if(app==null){finish();return;}
        auth=FirebaseAuth.getInstance(app);db=FirebaseFirestore.getInstance(app);
        FirebaseUser u=auth.getCurrentUser();if(u==null){finish();return;}uid=u.getUid();
        safeContent(R.layout.activity_rf_ai_chat);
        input=findViewById(R.id.ai_input);state=findViewById(R.id.ai_state);scroll=findViewById(R.id.ai_scroll);messages=findViewById(R.id.ai_messages);send=findViewById(R.id.ai_send);
        findViewById(R.id.ai_back).setOnClickListener(v->finish());
        send.setOnClickListener(v->submit(input.getText().toString()));
        input.setOnEditorActionListener((v,action,event)->{if(action==EditorInfo.IME_ACTION_SEND){submit(input.getText().toString());return true;}return false;});
        findViewById(R.id.ai_prompt_status).setOnClickListener(v->submit("What is my repair status?"));
        findViewById(R.id.ai_prompt_cost).setOnClickListener(v->submit("Show me the proposed cost"));
        findViewById(R.id.ai_prompt_pickup).setOnClickListener(v->submit("Tell me if my device is ready to collect"));
        setControls();bubble("RepairFlow Assistant","Hello! Ask me about repair status, estimates, collection or common device problems. My small trained model understands English and some Roman Urdu. Live repair information requires internet access.",false);
        worker.execute(()->{try{model=new RepairIntentModel(getApplicationContext());runOnUiThread(()->{if(!alive())return;ready=true;state.setText("On-device AI • Live records when online");setControls();});}catch(Exception|LinkageError e){runOnUiThread(()->{if(!alive())return;state.setText("Model unavailable");bubble("Assistant","The local model could not load. Return to the dashboard and reopen the assistant after checking the installation.",false);});}});
    }
    @Override protected void onStart(){super.onStart();if(auth!=null)auth.addAuthStateListener(accountListener);}
    @Override protected void onStop(){if(auth!=null)auth.removeAuthStateListener(accountListener);super.onStop();}
    @Override protected void onDestroy(){closed=true;worker.execute(()->{if(model!=null){model.close();model=null;}});worker.shutdown();super.onDestroy();}
    private boolean sameUser(){FirebaseUser u=auth.getCurrentUser();return u!=null&&Objects.equals(uid,u.getUid());}
    private boolean alive(){return !closed&&!isFinishing()&&!isDestroyed()&&sameUser();}
    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private void setControls(){boolean enable=ready&&!busy;send.setEnabled(enable);findViewById(R.id.ai_prompt_status).setEnabled(enable);findViewById(R.id.ai_prompt_cost).setEnabled(enable);findViewById(R.id.ai_prompt_pickup).setEnabled(enable);}
    private void bubble(String label,String text,boolean mine){
        TextView t=new TextView(this);t.setText(label+"\n"+text);t.setTextSize(15);t.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(this,R.font.jakarta_family));t.setTextColor(ContextCompat.getColor(this,mine?R.color.rf_welcome_on_primary:R.color.rf_welcome_text));t.setPadding(dp(14),dp(12),dp(14),dp(12));
        GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(dp(16));bg.setColor(ContextCompat.getColor(this,mine?R.color.rf_welcome_primary:R.color.rf_welcome_bg));if(!mine)bg.setStroke(dp(1),ContextCompat.getColor(this,R.color.rf_welcome_outline));t.setBackground(bg);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.gravity=mine?Gravity.END:Gravity.START;p.setMargins(mine?dp(36):0,0,mine?0:dp(24),dp(12));messages.addView(t,p);
        while(messages.getChildCount()>60)messages.removeViewAt(0);scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
    }
    private void submit(String raw){
        String question=raw.trim();if(!alive()||!ready||busy)return;if(question.isEmpty()){input.setError("Enter a question");return;}
        if(question.length()>500){input.setError("Maximum 500 characters");return;}
        busy=true;setControls();input.setText("");bubble("You",question,true);state.setText("Classifying locally…");
        String fixedReply = ConversationReplies.forMessage(question);
        if (fixedReply != null) {
            reply(fixedReply);
            return;
        }
        worker.execute(()->{try{RepairIntentModel.Prediction p=model.predict(question);runOnUiThread(()->{if(alive())handle(p);});}catch(Exception|LinkageError e){runOnUiThread(()->{if(alive())reply("Model inference failed. Please reopen the assistant.");});}});
    }
    private void reply(String text){if(!alive())return;bubble("RepairFlow Assistant",text,false);busy=false;state.setText("On-device AI • Live records when online");setControls();}
    private void handle(RepairIntentModel.Prediction p){
        bubble("Model result",p.intent.replace('_',' ')+" • "+Math.round(p.confidence*100)+"% confidence"+(p.accepted?"":" • not accepted"),false);
        if(!p.accepted){reply("I am not confident about that question. Try asking about repair status, the quoted cost or pickup. You can also use the dashboard for exact records.");return;}
        switch(p.intent){
            case "greeting":reply("Hello! How can I help with your repairs today?");break;
            case "goodbye":reply("Goodbye! You can return whenever you need repair information.");break;
            case "thank_you":reply("You're welcome! Happy to help.");break;
            case "screen_problem":reply("A damaged display needs inspection. Back up your data if possible, avoid pressing broken glass and contact the repair desk for an assessment.");break;
            case "battery_problem":reply("A battery issue needs diagnosis. If the battery is swollen, leaking or unusually hot, stop using and charging the device and seek professional service.");break;
            case "charging_problem":reply("Check a known-good compatible charger and cable if the device is undamaged. Do not insert metal objects into the charging port. Contact the repair desk if the problem continues.");break;
            case "overheating_problem":reply("Stop heavy use, disconnect charging if safe and let the device cool naturally. Do not use a damaged or swollen battery. Arrange professional inspection.");break;
            case "software_problem":reply("Back up important data, restart the device if safe and note the exact error. A technician can assess software faults before any reset or reinstall.");break;
            case "repair_request":reply("On the customer dashboard, open Devices and choose Register my device. Then open Repairs, select Request a repair and describe the problem. Reception can also register a ticket.");break;
            case "service_information":reply("RepairFlow manages device inspection, diagnosis, estimates and repair tracking. Contact the shop to confirm whether a particular device or service is supported.");break;
            case "business_hours":reply("Shop opening hours are not configured in this release. Please confirm collection hours with reception.");break;
            case "required_information":reply("Provide your device brand, model, reported problem and relevant history. Never send your account password or device PIN in this chat.");break;
            case "warranty_inquiry":reply("Open a delivered ticket and select Warranty details to see the end date. The app allows a customer to file a Warranty claim within 30 days of delivery. Reception can confirm coverage.");break;
            case "estimate_approval_help":case "repair_status":case "repair_estimate":case "repair_duration":case "pickup_status":case "repair_history":loadRecords(p.intent);break;
            default:reply("I can only assist with the repair topics supported by my model.");
        }
    }
    private static String str(DocumentSnapshot d,String k){String x=d.getString(k);return x==null?"":x;}
    private static String pretty(String s){return s.isEmpty()?"Not recorded":s.replace('_',' ');}
    private static String money(DocumentSnapshot d){Long p=d.getLong("estimatePaisa");return p==null?"Not recorded":String.format(Locale.US,"PKR %,.2f",p/100.0);}
    private void loadRecords(String intent){
        state.setText("Checking authorized live records…");
        db.collection("users").document(uid).get(Source.SERVER).addOnCompleteListener(t->{
            if(!alive())return;if(!t.isSuccessful()||t.getResult()==null||!t.getResult().exists()){reply("I cannot verify your account online right now. No private repair information was retrieved.");return;}
            DocumentSnapshot profile=t.getResult();String role=str(profile,"role");String name=str(profile,"name");
            if(Boolean.FALSE.equals(profile.getBoolean("active"))){reply("This account is disabled. Contact the owner.");return;}
            CollectionReference tickets=db.collection("repairTickets");Query query;
            switch(role){case "owner":case "reception":query=tickets;break;case "technician":query=tickets.whereEqualTo("assignedTechnicianId",uid);break;case "customer":query=tickets.whereEqualTo("customerUid",uid);break;default:reply("Your account role could not be verified.");return;}
            query.get(Source.SERVER).addOnCompleteListener(q->{
                if(!alive())return;if(!q.isSuccessful()||q.getResult()==null){reply("Live repair records are unavailable. Check internet access and account permissions. I will not guess your repair information.");return;}
                List<DocumentSnapshot> records=new ArrayList<>(q.getResult().getDocuments());
                records.sort((a,b)->{Date x=a.getDate("updatedAt"),y=b.getDate("updatedAt");return Long.compare(y==null?0:y.getTime(),x==null?0:x.getTime());});
                if(intent.equals("repair_history"))records.removeIf(d->!Arrays.asList("delivered","cancelled","unrepairable").contains(str(d,"status")));
                else records.removeIf(d->Arrays.asList("delivered","cancelled","unrepairable").contains(str(d,"status")));
                String who=name.isEmpty()?"Your":name+", your";String scope=role.equals("customer")?"own repairs":role.equals("technician")?"assigned repairs":"shop repairs";
                if(records.isEmpty()){reply(who+" "+scope+" have no matching records. Check the dashboard for the complete history.");return;}
                StringBuilder out=new StringBuilder(who+" "+scope+" (server-confirmed):\n");int count=Math.min(5,records.size());
                for(int i=0;i<count;i++){
                    DocumentSnapshot d=records.get(i);String status=str(d,"status");String approval=str(d,"approvalStatus");out.append("\n• ").append(str(d,"deviceLabel")).append(" — ").append(pretty(status));
                    switch(intent){
                        case "repair_estimate":out.append("\n  Estimate: ").append(approval.equals("draft")||approval.isEmpty()?"Not sent yet":money(d)).append("; approval: ").append(pretty(approval));break;
                        case "repair_duration":out.append("\n  Expected completion: ").append(str(d,"eta").isEmpty()?"Not recorded":str(d,"eta"));break;
                        case "pickup_status":out.append(status.equals("ready_for_pickup")?"\n  Ready for collection. Confirm with reception.":"\n  Not marked ready for collection.");break;
                        case "estimate_approval_help":out.append("\n  Approval: ").append(pretty(approval)).append(approval.equals("sent")?"; quoted "+money(d):"");break;
                        case "repair_history":out.append("\n  Issue: ").append(str(d,"reportedIssue"));break;
                        default:out.append("\n  Issue: ").append(str(d,"reportedIssue"));
                    }
                }
                if(records.size()>count)out.append("\n\nShowing ").append(count).append(" of ").append(records.size()).append(" matching records. Open the dashboard for all records.");
                if(intent.equals("estimate_approval_help"))out.append("\n\nFor a pending quote, open the ticket and select Approve estimate or Decline estimate. If you already declined, ask reception for a revised quote. I cannot change a ticket.");
                reply(out.toString());
            });
        });
    }
}
