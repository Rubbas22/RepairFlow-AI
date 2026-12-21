package com.rubbas.repairflow.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.activity.OnBackPressedCallback;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;
import com.rubbas.repairflow.R;
import java.util.*;

/** Single-shop workspace. All authorization is enforced by firestore.rules, not the UI. */
public class WorkspaceActivity extends FlowActivity {
    private FirebaseFirestore db;
    private FirebaseAuth auth;
    private com.google.firebase.FirebaseApp sessionApp;
    private String uid, role, name, section="home";
    private LinearLayout nav, content, tabs;
    private List<DocumentSnapshot> visibleTickets = new ArrayList<>();
    private String repairFilter = "all", repairSearch = "";
    private int listVersion;
    private boolean repairListReady;
    private String photoTicketId;
    private final androidx.activity.result.ActivityResultLauncher<String> photoPicker=registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.GetContent(), uri->{String id=photoTicketId;photoTicketId=null;if(uri!=null&&id!=null)attachEvidence(id,uri);});
    private TextView heading, subtitle;
    private ListenerRegistration subscription, profileSubscription;
    private boolean busy;
    private String pickupTicketId;
    private final androidx.activity.result.ActivityResultLauncher<com.journeyapps.barcodescanner.ScanOptions> pickupScanner =
        registerForActivityResult(new com.journeyapps.barcodescanner.ScanContract(), result -> {
            String id=pickupTicketId; pickupTicketId=null;
            if(result.getContents()==null || id==null)return;
            String[] parts=result.getContents().split(":",-1);
            if(parts.length!=3 || !"RF1".equals(parts[0]) || !parts[1].matches("[A-Za-z0-9_-]{1,128}") || (!"*".equals(id)&&!id.equals(parts[1]))){message("This QR does not belong to the selected repair.");return;}
            verifyPickup(parts[1],parts[2]);
        });
    private static final int EXPORT_INVOICE = 912;
    private String[] invoiceLines;
    public static void open(android.app.Activity a) {
        Intent i=new Intent(a,WorkspaceActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK); a.startActivity(i);
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); sessionApp=AccountSessions.current(this);if(sessionApp==null){openLogin();return;}
        auth=FirebaseAuth.getInstance(sessionApp);db=FirebaseFirestore.getInstance(sessionApp);
        safeContent(R.layout.activity_rf_workspace);
        nav=findViewById(R.id.flow_nav);content=findViewById(R.id.flow_content);tabs=findViewById(R.id.flow_tabs);
        heading=findViewById(R.id.flow_heading);subtitle=findViewById(R.id.flow_subtitle);
        if(state!=null) { section=state.getString("section","home"); invoiceLines=state.getStringArray("invoiceLines"); pickupTicketId=state.getString("pickupTicketId"); photoTicketId=state.getString("photoTicketId"); repairFilter=state.getString("repairFilter","all"); repairSearch=state.getString("repairSearch",""); }
        findViewById(R.id.flow_bell).setOnClickListener(v->show("notifications"));
        findViewById(R.id.flow_profile).setOnClickListener(v->show("profile"));
        findViewById(R.id.flow_profile).setOnLongClickListener(v->{switchAccount();return true;});
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){public void handleOnBackPressed(){if(role!=null&&!section.equals("home"))show("home");else finish();}});
        FirebaseUser u=auth.getCurrentUser();
        if(u==null){signOut();return;} uid=u.getUid();loadProfile();
    }
    @Override protected void onSaveInstanceState(Bundle b){b.putString("section",section);b.putStringArray("invoiceLines",invoiceLines);b.putString("pickupTicketId",pickupTicketId);b.putString("photoTicketId",photoTicketId);b.putString("repairFilter",repairFilter);b.putString("repairSearch",repairSearch);super.onSaveInstanceState(b);}
    private void openLogin(){openLogin(false);}
    private void openLogin(boolean chooser){Intent i=new Intent(this,LoginActivity.class);i.putExtra("chooseAccount",chooser);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);startActivity(i);finish();}
    private void signOut(){stopList();if(profileSubscription!=null){profileSubscription.remove();profileSubscription=null;}if(sessionApp!=null)AccountSessions.forget(this,sessionApp);openLogin();}
    private boolean switching;
    private void switchAccount(){if(switching||isFinishing())return;if(busy){message("Finish the current save before switching accounts.");return;}switching=true;stopList();if(profileSubscription!=null){profileSubscription.remove();profileSubscription=null;}AccountSessions.clearActive();openLogin(true);}
    private void stopList(){listVersion++;if(subscription!=null){subscription.remove();subscription=null;}}
    @Override protected void onDestroy(){stopList();if(profileSubscription!=null)profileSubscription.remove();super.onDestroy();}
    private boolean staff(){return "owner".equals(role)||"reception".equals(role);}
    private boolean owner(){return "owner".equals(role);}
    private boolean tech(){return "technician".equals(role);}
    private String pretty(String s){if(s==null||s.isEmpty())return "Not set";s=s.replace('_',' ');return s.substring(0,1).toUpperCase(Locale.ROOT)+s.substring(1);}
    private String str(DocumentSnapshot d,String k){String v=d.getString(k);return v==null?"":v;}
    private long num(DocumentSnapshot d,String k){Long v=d.getLong(k);return v==null?0:v;}
    private String money(long v){return String.format(Locale.US,"PKR %.2f",v/100.0);}
    private Map<String,Object> map(Object... pairs){Map<String,Object> m=new HashMap<>();for(int i=0;i<pairs.length;i+=2)m.put((String)pairs[i],pairs[i+1]);return m;}
    private void loadProfile(){
        stopList(); nav.removeAllViews();content.removeAllViews();tabs.removeAllViews();role=null;
        subtitle.setText("Checking your account and permissions…");
        db.collection("users").document(uid).get(Source.SERVER).addOnCompleteListener(this,t->{
            if(switching||isFinishing()||isDestroyed())return;
            if(!t.isSuccessful()){subtitle.setText("Could not verify account. Internet access is required.");button(content,"Retry",this::loadProfile);return;}
            DocumentSnapshot d=t.getResult();
            if(!d.exists()){
                subtitle.setText("Finish your customer profile.");
                button(content,"Complete profile",()->form("Complete profile",new String[]{"Full name","Phone (optional)"},new String[]{"",""},v->{
                    if(v[0].length()<2||v[0].length()>100||v[1].length()>25){message("Enter your full name");return false;}
                    FirebaseUser u=auth.getCurrentUser();if(u==null){signOut();return false;}
                    save(db.collection("users").document(uid).set(SignupActivity.profile(u,v[0],v[1])),this::loadProfile);return true;
                }));return;
            }
            role=str(d,"role");name=str(d,"name");
            if(!Arrays.asList("owner","reception","technician","customer").contains(role)){role=null;subtitle.setText("Your account has no valid assigned role. Contact the owner.");return;}
            if(Boolean.FALSE.equals(d.getBoolean("active"))){role=null;subtitle.setText("Account disabled. Contact the owner.");return;}
            String initialRole=role;
            profileSubscription=db.collection("users").document(uid).addSnapshotListener((snap,e)->{
                if(switching||isFinishing()||isDestroyed())return;
                if(snap!=null && snap.getMetadata().isFromCache())return;
                if(e!=null || snap==null || !snap.exists() || !initialRole.equals(str(snap,"role")) || Boolean.FALSE.equals(snap.getBoolean("active"))){signOut();}
            });
            show(section);
        });
    }
    private void button(LinearLayout parent,String label,Runnable action){Button b=(Button)getLayoutInflater().inflate(R.layout.rf_workspace_button,parent,false);b.setText(label);b.setOnClickListener(v->action.run());parent.addView(b);}
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private int color(int resource){return androidx.core.content.ContextCompat.getColor(this,resource);}
    private TextView text(String value,int size,int tint,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color(tint));t.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(this,bold?R.font.jakarta_bold:R.font.jakarta_regular));return t;}
    private void label(LinearLayout parent,String value){TextView t=text(value,16,R.color.rf_v3_ink,true);t.setPadding(0,dp(18),0,dp(7));parent.addView(t);}
    private void card(LinearLayout parent,String title,String detail,String tag,Runnable action){
        View v=getLayoutInflater().inflate(R.layout.rf_workspace_card,parent,false);
        ((TextView)v.findViewById(R.id.flow_card_title)).setText(title);
        ((TextView)v.findViewById(R.id.flow_card_detail)).setText(detail);
        TextView badge=v.findViewById(R.id.flow_card_tag);badge.setText(tag);badge.setVisibility(tag.isEmpty()?View.GONE:View.VISIBLE);
        String key=tag.toLowerCase(Locale.ROOT).replace(' ','_');int ink=R.color.rf_v3_accent,bg=R.color.rf_v3_pale;
        if(key.contains("await")||key.contains("low_stock")||key.equals("requested")){ink=R.color.rf_v3_gold;bg=R.color.rf_v3_goldbg;}
        else if(key.contains("inspection")||key.equals("received")){ink=R.color.rf_v3_blue;bg=R.color.rf_v3_bluebg;}
        else if(key.contains("repair")||key.contains("testing")){ink=R.color.rf_v3_violet;bg=R.color.rf_v3_violetbg;}
        else if(key.contains("cancel")||key.contains("unrepairable")){ink=R.color.rf_v3_red;bg=R.color.rf_v3_redbg;}
        android.graphics.drawable.GradientDrawable pill=new android.graphics.drawable.GradientDrawable();pill.setColor(color(bg));pill.setCornerRadius(dp(12));badge.setBackground(pill);badge.setTextColor(color(ink));
        android.widget.ImageView icon=v.findViewById(R.id.flow_card_icon);icon.setImageResource(section.equals("inventory")?R.drawable.rf_v3_ic_box:section.equals("customers")||section.equals("staff")||section.equals("profile")?R.drawable.rf_v3_ic_user:section.equals("notifications")?R.drawable.rf_v3_ic_bell:section.equals("devices")||section.equals("repairs")||section.equals("home")?R.drawable.rf_v3_ic_phone:R.drawable.rf_v3_ic_clipboard);
        v.findViewById(R.id.flow_card_arrow).setVisibility(action==null?View.GONE:View.VISIBLE);v.setClickable(action!=null);v.setFocusable(action!=null);if(action!=null)v.setOnClickListener(x->action.run());parent.addView(v);
    }
    private void tab(String page,String title,int icon,Runnable action){View v=getLayoutInflater().inflate(R.layout.rf_v3_nav_item,tabs,false);TextView t=v.findViewById(R.id.v3_nav_label);android.widget.ImageView i=v.findViewById(R.id.v3_nav_icon);boolean active=section.equals(page);t.setText(title);int c=color(active?R.color.rf_v3_accent:R.color.rf_v3_muted);t.setTextColor(c);i.setImageResource(icon);i.setColorFilter(c);if(active)i.setBackgroundResource(R.drawable.rf_v3_pill);v.setContentDescription(title+(active?", selected":""));v.setOnClickListener(x->action.run());tabs.addView(v);}
    private void assistant(){startActivity(new Intent(this,RepairAssistantActivity.class));}
    private void buildTabs(){tabs.removeAllViews();tab("home","Home",R.drawable.rf_v3_ic_home,()->show("home"));tab("repairs","Repairs",R.drawable.rf_v3_ic_clipboard,()->show("repairs"));
        if(staff())tab("devices","Intake",R.drawable.rf_v3_ic_plus,()->show("devices"));else if(tech())tab("inventory","Parts",R.drawable.rf_v3_ic_box,()->show("inventory"));else tab("devices","Devices",R.drawable.rf_v3_ic_phone,()->show("devices"));
        if(owner())tab("analytics","Insights",R.drawable.rf_v3_ic_chart,()->show("analytics"));else if(staff())tab("inventory","Stock",R.drawable.rf_v3_ic_box,()->show("inventory"));else tab("assistant","Assistant",R.drawable.rf_v3_ic_sparkle,this::assistant);
        tab("profile","Profile",R.drawable.rf_v3_ic_user,()->show("profile"));}
    private void show(String page){
        if(role==null)return;
        if((page.equals("customers")&&!staff())||(page.equals("devices")&&tech())||(page.equals("inventory")&&!staff()&&!tech())||(page.equals("staff")&&!owner())||(page.equals("analytics")&&!owner()))page="home";
        stopList();section=page;nav.removeAllViews();content.removeAllViews();visibleTickets.clear();repairListReady=false;
        ((TextView)findViewById(R.id.flow_role)).setText(pretty("reception".equals(role)?"receptionist":role)+" workspace");
        String title=pretty(page), sub="Live workshop records";
        switch(page){
            case "home":title=owner()?"Your workshop, under control.":tech()?"Ready for the bench?":"Hi, "+(name.isEmpty()?"there":name)+"!";sub=owner()?"Track repairs, technicians and parts in one place.":tech()?"Your assigned jobs and progress, in one place.":staff()?"Make every check-in and handover effortless.":"Follow your device’s progress anytime.";break;
            case "repairs":title=tech()?"Assigned repairs":staff()?"Repair board":"My repairs";sub="Find, filter and manage repair progress.";break;
            case "devices":title=staff()?"Device intake":"My devices";sub="Register devices and manage linked records.";break;
            case "inventory":title="Inventory";sub="Track parts, availability and reorder thresholds.";break;
            case "analytics":title="Workshop insights";sub="Live figures from authorized repair records.";break;
            case "notifications":title="Activity & alerts";sub="Current repair updates and actions that need attention.";break;
            case "profile":title="My profile";sub="Account, appearance and preferences.";break;
            case "staff":title="Staff directory";sub="Registered workshop team.";break;
            case "customers":title="Customers";sub="Customer records and contact details.";break;
        }
        heading.setText(title);subtitle.setText(sub);buildTabs();((android.widget.ScrollView)findViewById(R.id.flow_scroll)).scrollTo(0,0);
        switch(page){case "customers":customers();break;case "devices":devices();break;case "repairs":repairs();break;case "inventory":inventory();break;case "staff":staffPage();break;case "analytics":analytics();break;case "notifications":notifications();break;case "profile":profile();break;default:section="home";home();break;}
    }
    private void hero(String kicker,String title,String detail,String cta,Runnable action){View v=getLayoutInflater().inflate(R.layout.rf_v3_hero_card,nav,false);((TextView)v.findViewById(R.id.v3_hero_kicker)).setText(kicker);((TextView)v.findViewById(R.id.v3_hero_title)).setText(title);((TextView)v.findViewById(R.id.v3_hero_body)).setText(detail);Button b=v.findViewById(R.id.v3_hero_action);b.setText(cta);b.setOnClickListener(x->action.run());nav.addView(v);}
    private void shortcuts(LinearLayout parent,String[] names,int[] icons,Runnable[] actions){LinearLayout row=new LinearLayout(this);row.setGravity(android.view.Gravity.TOP);for(int n=0;n<names.length;n++){LinearLayout tile=new LinearLayout(this);tile.setOrientation(LinearLayout.VERTICAL);tile.setGravity(android.view.Gravity.CENTER);tile.setPadding(dp(3),dp(9),dp(3),dp(9));android.widget.ImageView i=new android.widget.ImageView(this);i.setImageResource(icons[n]);i.setColorFilter(color(R.color.rf_v3_accent));i.setBackgroundResource(R.drawable.rf_v3_card);i.setPadding(dp(13),dp(13),dp(13),dp(13));tile.addView(i,new LinearLayout.LayoutParams(dp(50),dp(50)));TextView t=text(names[n],11,R.color.rf_v3_ink,true);t.setGravity(android.view.Gravity.CENTER);t.setPadding(0,dp(7),0,0);tile.addView(t,new LinearLayout.LayoutParams(-1,-2));final Runnable a=actions[n];tile.setOnClickListener(v->a.run());tile.setFocusable(true);row.addView(tile,new LinearLayout.LayoutParams(0,-2,1));}parent.addView(row);}
    private void metrics(LinearLayout parent,String[] names,long[] values){LinearLayout row=new LinearLayout(this);for(int n=0;n<names.length;n++){LinearLayout cell=new LinearLayout(this);cell.setOrientation(LinearLayout.VERTICAL);cell.setPadding(dp(11),dp(12),dp(9),dp(12));cell.setBackgroundResource(R.drawable.rf_v3_card);TextView tag=text(names[n],11,R.color.rf_v3_muted,true);cell.addView(tag);TextView value=text(Long.toString(values[n]),24,R.color.rf_v3_ink,true);value.setPadding(0,dp(7),0,0);cell.addView(value);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(n>0)lp.leftMargin=dp(8);row.addView(cell,lp);}LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);parent.addView(row,lp);}
    private boolean closed(DocumentSnapshot d){return Arrays.asList("delivered","cancelled","unrepairable").contains(str(d,"status"));}
    private void home(){
        if(owner())hero("REPAIRFLOW · LIVE OPERATIONS","Repairs in motion.","A connected workbench for smarter service delivery.","New repair ticket",()->show("repairs"));
        else if(staff())hero("RECEPTION WORKSPACE","Every handoff, handled.","Create job cards, track approvals and prepare pickup.","Register new device",()->show("devices"));
        else if(tech())hero("TECHNICIAN WORKSPACE","Fix with confidence.","Inspections, parts and progress, organized in one place.","See assigned repairs",()->show("repairs"));
        else hero("YOUR DEVICE · IN GOOD HANDS","We’ve got this.","Follow each step, review estimates and plan your pickup.","Track my repair",()->show("repairs"));
        listen(ticketQuery(),docs->{long active=0,ready=0,approval=0;for(DocumentSnapshot d:docs){String st=str(d,"status");if(st.equals("ready_for_pickup"))ready++;else if(!closed(d))active++;if(st.equals("awaiting_approval"))approval++;}metrics(content,new String[]{"Active jobs","Approvals","Pickup ready"},new long[]{active,approval,ready});label(content,"Quick actions");
            if(staff())shortcuts(content,new String[]{"New intake","Customers","Inventory","Assistant"},new int[]{R.drawable.rf_v3_ic_plus,R.drawable.rf_v3_ic_users,R.drawable.rf_v3_ic_box,R.drawable.rf_v3_ic_sparkle},new Runnable[]{()->show("devices"),()->show("customers"),()->show("inventory"),this::assistant});
            else if(tech())shortcuts(content,new String[]{"My jobs","Parts stock","Activity","Assistant"},new int[]{R.drawable.rf_v3_ic_clipboard,R.drawable.rf_v3_ic_box,R.drawable.rf_v3_ic_bell,R.drawable.rf_v3_ic_sparkle},new Runnable[]{()->show("repairs"),()->show("inventory"),()->show("notifications"),this::assistant});
            else shortcuts(content,new String[]{"Repair status","Estimates","Pickup pass","Assistant"},new int[]{R.drawable.rf_v3_ic_clipboard,R.drawable.rf_v3_ic_wallet,R.drawable.rf_v3_ic_scan,R.drawable.rf_v3_ic_sparkle},new Runnable[]{()->openFiltered("all"),()->openFiltered("awaiting_approval"),()->openFiltered("ready_for_pickup"),this::assistant});
            if(owner())button(content,"Staff directory",()->show("staff"));label(content,staff()?"Recent repairs":tech()?"Your assigned repairs":"Your repair activity");int count=0;for(DocumentSnapshot d:docs){if(count++>=5)break;repairCard(content,d);}if(docs.isEmpty())card(content,"No repairs yet","New repair records will appear here.","",()->show("repairs"));button(content,"View all repairs",()->show("repairs"));});
    }
    private void openFiltered(String value){repairFilter=value;repairSearch="";show("repairs");}
    private void repairCard(LinearLayout parent,DocumentSnapshot d){card(parent,str(d,"deviceLabel"),str(d,"reportedIssue")+"\nTicket: "+d.getId()+"\nEstimate: "+money(num(d,"estimatePaisa")),pretty(str(d,"status")),()->repairDetails(d));}
    private void profile(){FirebaseUser account=auth.getCurrentUser();if(account==null){signOut();return;}card(content,name,pretty(role)+" · "+account.getEmail(),"SIGNED IN",this::editProfile);label(content,"Preferences");card(content,"Appearance","Switch light / dark theme","THEME",this::toggleTheme);card(content,"Activity & alerts","View repair updates and reminders","ACTIVITY",()->show("notifications"));card(content,"RepairFlow AI Assistant","Existing local model; no cloud AI API","AI",this::assistant);if(owner())card(content,"Staff directory","View registered team members","TEAM",()->show("staff"));button(content,"Edit my profile",this::editProfile);button(content,"Switch account / add account",this::switchAccount);button(content,"Sign out (forget this account)",this::signOut);}
    private void notifications(){listen(ticketQuery(),docs->{int shown=0;for(DocumentSnapshot d:docs){String st=str(d,"status");if(closed(d))continue;String title=st.equals("ready_for_pickup")?"Ready for pickup":st.equals("awaiting_approval")?"Estimate needs approval":pretty(st);Date date=d.getDate("updatedAt");card(content,title,str(d,"deviceLabel")+" · "+(date==null?"Time unavailable":java.text.DateFormat.getDateTimeInstance().format(date)),"CURRENT STATUS",()->repairDetails(d));shown++;}if(shown==0)card(content,"You're all caught up","No open repair updates.","",null);});}
    private void analytics(){listen(ticketQuery(),docs->{long active=0,ready=0,completed=0,approved=0;Map<String,Integer> counts=new LinkedHashMap<>();for(String st:new String[]{"requested","received","under_inspection","awaiting_approval","approved","in_repair","awaiting_parts","quality_testing","ready_for_pickup","delivered","cancelled","unrepairable"})counts.put(st,0);for(DocumentSnapshot d:docs){String st=str(d,"status");counts.put(st,counts.getOrDefault(st,0)+1);if(st.equals("ready_for_pickup"))ready++;else if(st.equals("delivered"))completed++;else if(!closed(d))active++;if(str(d,"approvalStatus").equals("approved"))approved+=num(d,"estimatePaisa");}card(content,"Approved estimate value",money(approved)+"\nNot actual received revenue.","LIVE ESTIMATES",null);metrics(content,new String[]{"Total jobs","In progress","Ready"},new long[]{docs.size(),active,ready});label(content,"Current job distribution");int max=Math.max(1,Collections.max(counts.values()));for(Map.Entry<String,Integer> e:counts.entrySet()){TextView t=text(pretty(e.getKey())+"  ·  "+e.getValue(),12,R.color.rf_v3_ink,true);t.setPadding(0,dp(9),0,dp(4));content.addView(t);android.widget.ProgressBar bar=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(max);bar.setProgress(e.getValue());bar.setProgressTintList(android.content.res.ColorStateList.valueOf(color(R.color.rf_v3_accent)));content.addView(bar,new LinearLayout.LayoutParams(-1,dp(10)));}card(content,"Completed repairs",Long.toString(completed),"DELIVERED",null);button(content,"View team",()->show("staff"));});}
    private Query ticketQuery(){CollectionReference c=db.collection("repairTickets");return staff()?c: c.whereEqualTo(tech()?"assignedTechnicianId":"customerUid",uid);}
    interface Docs {void accept(List<DocumentSnapshot> docs);}
    private void listen(Query q,Docs action){
        card(content,"Loading records…","Connecting to Firestore","",null);
        final int version=listVersion;
        subscription=q.addSnapshotListener(MetadataChanges.INCLUDE,(s,e)->{if(isFinishing()||isDestroyed()||version!=listVersion)return;content.removeAllViews();if(e!=null){repairListReady=false;visibleTickets.clear();card(content,"Could not load records",e.getMessage(),"RETRY",()->show(section));return;}
            if(s==null)return;if(s.getMetadata().isFromCache() || s.getMetadata().hasPendingWrites()){repairListReady=false;visibleTickets.clear();card(content,"Connecting or syncing","Waiting for server-confirmed records.","SYNC",null);return;}
            if(s.isEmpty()&&!Arrays.asList("home","repairs","notifications","analytics","inventory").contains(section))card(content,"No records yet","New records will appear here.","",null);
            List<DocumentSnapshot> list=new ArrayList<>(s.getDocuments());list.sort((a,b)->{Date x=a.getDate("updatedAt"),y=b.getDate("updatedAt");if(x==null)x=a.getDate("createdAt");if(y==null)y=b.getDate("createdAt");return Long.compare(y==null?0:y.getTime(),x==null?0:x.getTime());});action.accept(list);
        });
    }
    private void save(com.google.android.gms.tasks.Task<Void> task,Runnable after){
        if(busy){message("A change is already being saved.");return;}busy=true;
        task.addOnCompleteListener(this,t->{busy=false;if(t.isSuccessful()){message("Saved successfully");if(after!=null)after.run();}else message("Save failed: "+(t.getException()==null?"Check connection":t.getException().getMessage()));});
    }
    interface Submit {boolean submit(String[] values);}
    private void form(String title,String[] labels,String[] defaults,Submit submit){
        if(busy){message("Please finish the current save first.");return;}
        View root=getLayoutInflater().inflate(R.layout.rf_workspace_form,null);LinearLayout fields=root.findViewById(R.id.flow_fields);
        EditText[] edits=new EditText[labels.length];
        for(int i=0;i<labels.length;i++){TextInputLayout f=(TextInputLayout)getLayoutInflater().inflate(R.layout.rf_workspace_field,fields,false);f.setHint(labels[i]);edits[i]=f.getEditText();edits[i].setText(defaults[i]);fields.addView(f);}
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(root).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
        dialog.setOnShowListener(x->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String[] data=new String[edits.length];for(int i=0;i<data.length;i++)data[i]=edits[i].getText().toString().trim();if(submit.submit(data))dialog.dismiss();}));dialog.show();
    }
    interface Pick {void select(DocumentSnapshot d);}
    private void pick(String title,Query q,String label,Pick selected){
        if(busy)return;q.get(Source.SERVER).addOnCompleteListener(this,t->{if(!t.isSuccessful()){message("Could not load choices. Check permissions and connection.");return;}
            List<DocumentSnapshot> docs=new ArrayList<>();for(DocumentSnapshot d:t.getResult().getDocuments())if(!Boolean.FALSE.equals(d.getBoolean("active")))docs.add(d);
            if(docs.isEmpty()){message("No eligible records. Create the required record first.");return;}
            String[] labels=new String[docs.size()];for(int i=0;i<labels.length;i++){DocumentSnapshot d=docs.get(i);labels[i]=str(d,label)+" • "+(str(d,"email").isEmpty()?d.getId():str(d,"email"));}
            new AlertDialog.Builder(this).setTitle(title).setItems(labels,(a,b)->selected.select(docs.get(b))).setNegativeButton("Cancel",null).show();
        });
    }
    private void options(String title,String[] labels,java.util.function.IntConsumer action){new AlertDialog.Builder(this).setTitle(title).setItems(labels,(d,i)->action.accept(i)).setNegativeButton("Close",null).show();}
    private void confirm(String title,Runnable action){new AlertDialog.Builder(this).setTitle(title).setMessage("Confirm this change?").setNegativeButton("Cancel",null).setPositiveButton("Confirm",(d,w)->{if(!busy)action.run();}).show();}
    private boolean required(String... v){for(String s:v)if(s.isEmpty()||s.length()>500){message("Complete the required fields (maximum 500 characters).");return false;}return true;}
    private void editProfile(){db.collection("users").document(uid).get(Source.SERVER).addOnSuccessListener(this,d->form("My profile",new String[]{"Full name","Phone"},new String[]{str(d,"name"),str(d,"phone")},v->{if(!required(v[0])||v[0].length()>100||v[1].length()>25){message("Check name and phone length.");return false;}save(d.getReference().update(map("name",v[0],"phone",v[1])),()->{name=v[0];show("home");});return true;})).addOnFailureListener(this,e->message("Could not load profile"));}
    private void customers(){
        button(nav,"+ Add customer",()->pick("Select registered customer",db.collection("users").whereEqualTo("role","customer"),"name",u->customerForm(null,u)));
        listen(db.collection("customers"),docs->{for(DocumentSnapshot d:docs)card(content,str(d,"name"),str(d,"phone")+"\n"+str(d,"email"),Boolean.FALSE.equals(d.getBoolean("active"))?"ARCHIVED":"ACTIVE",()->options(str(d,"name"),new String[]{"Edit details","Archive / restore"},i->{if(i==0)customerForm(d,null);else confirm("Change customer availability",()->save(d.getReference().update("active",Boolean.FALSE.equals(d.getBoolean("active"))),null));}));});
    }
    private void customerForm(DocumentSnapshot d,DocumentSnapshot u){
        DocumentSnapshot src=d==null?u:d;
        form(d==null?"Register customer":"Edit customer",new String[]{"Name","Phone","Address"},new String[]{str(src,"name"),str(src,"phone"),str(src,"address")},v->{if(!required(v[0])||v[0].length()>100||v[1].length()>25||v[2].length()>500){message("Check name, phone and address length.");return false;}
            Map<String,Object> data=map("name",v[0],"phone",v[1],"address",v[2]);
            if(d==null){data.putAll(map("customerUid",u.getId(),"email",str(u,"email"),"active",true,"createdAt",FieldValue.serverTimestamp()));save(db.runTransaction(tx->{DocumentReference ref=db.collection("customers").document(u.getId());if(tx.get(ref).exists())throw new FirebaseFirestoreException("Customer already registered. Open existing record.", FirebaseFirestoreException.Code.ALREADY_EXISTS);tx.set(ref,data);return null;}),null);}else save(d.getReference().update(data),null);return true;
        });
    }
    private void devices(){
        if(staff())button(nav,"+ Add device",()->pick("Choose customer",db.collection("customers"),"name",c->deviceForm(null,c)));
        if("customer".equals(role))button(nav,"+ Register my device",this::registerOwnDevice);
        Query q=staff()?db.collection("devices"):db.collection("devices").whereEqualTo("customerUid",uid);
        listen(q,docs->{for(DocumentSnapshot d:docs)card(content,str(d,"brand")+" "+str(d,"model"),str(d,"category")+" • "+str(d,"serialReference"),Boolean.FALSE.equals(d.getBoolean("active"))?"ARCHIVED":"ACTIVE",staff()?()->options("Device",new String[]{"Edit device","Archive / restore"},i->{if(i==0)deviceForm(d,null);else confirm("Change device availability",()->save(d.getReference().update("active",Boolean.FALSE.equals(d.getBoolean("active"))),null));}):null);});
    }
    private void deviceForm(DocumentSnapshot d,DocumentSnapshot c){String[] defaults=d==null?new String[]{"","","",""}:new String[]{str(d,"category"),str(d,"brand"),str(d,"model"),str(d,"serialReference")};
        form("Device details",new String[]{"Category (e.g. phone)","Brand","Model","Serial reference (optional)"},defaults,v->{if(!required(v[0],v[1],v[2]))return false;Map<String,Object> m=map("category",v[0],"brand",v[1],"model",v[2],"serialReference",v[3]);if(d==null){m.putAll(map("customerUid",str(c,"customerUid"),"customerId",c.getId(),"active",true,"createdAt",FieldValue.serverTimestamp()));save(db.collection("devices").document().set(m),null);}else save(d.getReference().update(m),null);return true;});}
    private void registerOwnDevice(){
        form("Register my device",new String[]{"Category (e.g. phone)","Brand","Model","Serial reference (optional)"},new String[]{"Phone","","",""},v->{
            if(!required(v[0],v[1],v[2])||v[3].length()>500)return false;
            FirebaseUser current=auth.getCurrentUser();
            if(current==null||!uid.equals(current.getUid())||busy)return false;
            DocumentReference customer=db.collection("customers").document(uid);
            DocumentReference device=db.collection("devices").document();
            DocumentReference profile=db.collection("users").document(uid);
            save(db.runTransaction(tx->{
                DocumentSnapshot p=tx.get(profile),c=tx.get(customer);
                if(!p.exists()||!"customer".equals(str(p,"role"))||Boolean.FALSE.equals(p.getBoolean("active")))throw new FirebaseFirestoreException("Customer account unavailable.",FirebaseFirestoreException.Code.PERMISSION_DENIED);
                if(!c.exists())tx.set(customer,map("customerUid",uid,"name",str(p,"name"),"phone",str(p,"phone"),"address","","email",str(p,"email"),"active",true,"createdAt",FieldValue.serverTimestamp()));
                else if(!Boolean.TRUE.equals(c.getBoolean("active")))throw new FirebaseFirestoreException("Customer record archived. Contact reception.",FirebaseFirestoreException.Code.PERMISSION_DENIED);
                tx.set(device,map("category",v[0],"brand",v[1],"model",v[2],"serialReference",v[3],"customerUid",uid,"customerId",uid,"active",true,"createdAt",FieldValue.serverTimestamp()));
                return null;
            }),null);return true;
        });
    }
    private void repairs(){
        if(staff())button(nav,"Scan customer pickup QR",()->scanPickup(null));
        if("customer".equals(role))button(nav,"Find my pickup QR",()->openFiltered("ready_for_pickup"));
        if(staff())button(nav,"+ New repair ticket",()->pick("Select device",db.collection("devices"),"model",this::newTicket));
        if("customer".equals(role))button(nav,"+ Request a repair",()->pick("Choose your registered device",db.collection("devices").whereEqualTo("customerUid",uid),"model",this::requestOwnRepair));
        EditText search=new EditText(this);search.setSingleLine();search.setTextSize(14);search.setHint("Search device, issue or ticket");search.setTextColor(color(R.color.rf_v3_ink));search.setHintTextColor(color(R.color.rf_v3_muted));search.setPadding(dp(13),dp(10),dp(13),dp(10));search.setBackgroundResource(R.drawable.rf_v3_card);search.setText(repairSearch);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,dp(48));sp.topMargin=dp(10);nav.addView(search,sp);
        String[] filters={"all","requested","received","under_inspection","awaiting_approval","approved","in_repair","awaiting_parts","quality_testing","ready_for_pickup","delivered","cancelled","unrepairable"};
        android.widget.HorizontalScrollView scroll=new android.widget.HorizontalScrollView(this);scroll.setHorizontalScrollBarEnabled(false);LinearLayout chips=new LinearLayout(this);scroll.addView(chips);nav.addView(scroll);List<TextView> choices=new ArrayList<>();
        for(String f:filters){TextView t=text(pretty(f),12,R.color.rf_v3_muted,true);t.setGravity(android.view.Gravity.CENTER);t.setPadding(dp(13),dp(10),dp(13),dp(10));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.topMargin=dp(9);lp.bottomMargin=dp(6);lp.rightMargin=dp(6);chips.addView(t,lp);choices.add(t);styleChip(t,f.equals(repairFilter));t.setOnClickListener(v->{repairFilter=f;for(int n=0;n<filters.length;n++)styleChip(choices.get(n),filters[n].equals(f));renderRepairList();});}
        search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence x,int st,int c,int a){}public void onTextChanged(CharSequence x,int st,int before,int c){repairSearch=x.toString();renderRepairList();}public void afterTextChanged(android.text.Editable e){}});
        listen(ticketQuery(),docs->{visibleTickets=new ArrayList<>(docs);repairListReady=true;renderRepairList();});
    }
    private void styleChip(TextView t,boolean active){t.setBackgroundResource(active?R.drawable.rf_v3_pill:R.drawable.rf_v3_card);t.setTextColor(color(active?R.color.rf_v3_accent:R.color.rf_v3_muted));}
    private void renderRepairList(){if(!section.equals("repairs")||!repairListReady)return;content.removeAllViews();String term=repairSearch.toLowerCase(Locale.ROOT).trim();int count=0;for(DocumentSnapshot d:visibleTickets){if(!repairFilter.equals("all")&&!str(d,"status").equals(repairFilter))continue;if(!(str(d,"deviceLabel")+" "+str(d,"reportedIssue")+" "+d.getId()).toLowerCase(Locale.ROOT).contains(term))continue;repairCard(content,d);if("ready_for_pickup".equals(str(d,"status"))){if("customer".equals(role))button(content,"Show pickup QR · "+str(d,"deviceLabel"),()->showPickupPass(d));else if(staff())button(content,"Scan pickup QR · "+str(d,"deviceLabel"),()->scanPickup(d));}count++;}if(count==0)card(content,"No matching repairs","Try another status or search term.","",null);}
    private void repairDetails(DocumentSnapshot d){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(4),dp(18),dp(20));
        card(panel,str(d,"deviceLabel"),str(d,"reportedIssue")+"\nTicket: "+d.getId(),pretty(str(d,"status")),null);
        final AlertDialog[] detailDialog=new AlertDialog[1];
        label(panel,"Next action");
        card(panel,"What happens next?",workflowHint(d),"WORKFLOW",null);
        addWorkflowButtons(panel,d,()->{if(detailDialog[0]!=null)detailDialog[0].dismiss();});
        label(panel,"Repair progress");String current=str(d,"status");String[] steps={"requested","received","under_inspection","awaiting_approval","approved","in_repair","quality_testing","ready_for_pickup","delivered"};int position=Arrays.asList(steps).indexOf(current);if(current.equals("awaiting_parts"))position=5;
        for(int i=0;i<steps.length;i++){String mark=i==position?"●  ":"○  ";TextView line=text(mark+pretty(steps[i])+(i==position?"  ·  Current":""),13,i==position?R.color.rf_v3_accent:R.color.rf_v3_muted,i==position);line.setPadding(dp(9),dp(7),0,dp(7));panel.addView(line);}if(current.equals("awaiting_parts")||position<0)panel.addView(text("Actual status: "+pretty(current),13,R.color.rf_v3_accent,true));panel.addView(text("Workflow guide; actual recorded changes appear below.",11,R.color.rf_v3_muted,false));
        label(panel,"Recorded status changes");LinearLayout history=new LinearLayout(this);history.setOrientation(LinearLayout.VERTICAL);panel.addView(history);history.addView(text("Loading verified history…",12,R.color.rf_v3_muted,false));d.getReference().collection("statusEvents").orderBy("at",Query.Direction.DESCENDING).limit(30).get(Source.SERVER).addOnSuccessListener(this,result->{history.removeAllViews();if(result.isEmpty())history.addView(text("No recorded transition history yet. Older tickets were not backfilled.",12,R.color.rf_v3_muted,false));for(DocumentSnapshot event:result.getDocuments()){Date at=event.getDate("at");TextView item=text(pretty(str(event,"from"))+" → "+pretty(str(event,"to"))+"\n"+(at==null?"Time unavailable":java.text.DateFormat.getDateTimeInstance().format(at)),12,R.color.rf_v3_ink,false);item.setPadding(0,dp(6),0,dp(6));history.addView(item);}}).addOnFailureListener(this,e->{history.removeAllViews();history.addView(text("Could not load history.",12,R.color.rf_v3_muted,false));});
        if(owner())button(panel,"Parts cost & gross profit",()->jobCosts(d));
        label(panel,"Repair estimate");card(panel,money(num(d,"estimatePaisa")),"Approval: "+pretty(str(d,"approvalStatus"))+"\nExpected completion: "+pretty(str(d,"eta")),"ESTIMATE",null);
        label(panel,"Inspection notes");card(panel,"Inspection checklist",Long.bitCount(num(d,"inspectionChecks"))+" of 4 checks recorded","CHECKLIST",null);card(panel,"Reported condition",str(d,"physicalCondition").isEmpty()?"Not recorded":str(d,"physicalCondition"),"",null);card(panel,"Diagnosis",str(d,"diagnosis").isEmpty()?"Not recorded":str(d,"diagnosis"),"",null);
        button(panel,"View photo evidence",()->viewEvidence(d));
        if(current.equals("ready_for_pickup")||current.equals("delivered")){label(panel,"Collection & warranty");card(panel,current.equals("delivered")?"Device delivered":"Secure pickup","30-day repair service policy. Pickup verification is required before handover.",pretty(current),null);
            if(current.equals("ready_for_pickup")){if("customer".equals(role))button(panel,"Generate / show pickup QR",()->showPickupPass(d));if(staff()){button(panel,"Scan pickup QR",()->scanPickup(d));button(panel,"Enter pickup code",()->manualPickup(d));}}
        }
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);scroll.addView(panel);AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Repair details").setView(scroll).setNegativeButton("Close",null).setPositiveButton("Actions",(a,b)->ticketActions(d)).create();detailDialog[0]=dialog;dialog.show();
    }
    private void newTicket(DocumentSnapshot device){form("New repair ticket",new String[]{"Reported issue","Physical condition","Expected completion (optional)"},new String[]{"","",""},v->{if(!required(v[0]))return false;DocumentReference ref=db.collection("repairTickets").document();save(ref.set(map("ticketId",ref.getId(),"customerUid",str(device,"customerUid"),"customerId",str(device,"customerId"),"deviceId",device.getId(),"deviceLabel",str(device,"brand")+" "+str(device,"model"),"reportedIssue",v[0],"physicalCondition",v[1],"eta",v[2],"status","received","assignedTechnicianId","","createdBy",uid,"diagnosis","","estimatePaisa",0L,"approvalStatus","draft","createdAt",FieldValue.serverTimestamp(),"updatedAt",FieldValue.serverTimestamp())),null);return true;});}
    private void requestOwnRepair(DocumentSnapshot device){
        form("Request a repair",new String[]{"Describe the problem"},new String[]{""},v->{
            if(!required(v[0])||busy)return false;
            DocumentReference ref=db.collection("repairTickets").document();
            save(ref.set(map("ticketId",ref.getId(),"customerUid",uid,"customerId",str(device,"customerId"),"deviceId",device.getId(),"deviceLabel",str(device,"brand")+" "+str(device,"model"),"reportedIssue",v[0],"physicalCondition","","eta","","status","requested","assignedTechnicianId","","createdBy",uid,"diagnosis","","estimatePaisa",0L,"approvalStatus","draft","createdAt",FieldValue.serverTimestamp(),"updatedAt",FieldValue.serverTimestamp())),null);
            return true;
        });
    }
    private void ticketActions(DocumentSnapshot d){
        List<String> labels=new ArrayList<>();List<Runnable> actions=new ArrayList<>();
        labels.add("View complete details");actions.add(()->new AlertDialog.Builder(this).setTitle(str(d,"deviceLabel")).setMessage("Ticket: "+d.getId()+"\nStatus: "+pretty(str(d,"status"))+"\nIssue: "+str(d,"reportedIssue")+"\nCondition: "+str(d,"physicalCondition")+"\nDiagnosis (customer-visible): "+str(d,"diagnosis")+"\nExpected completion: "+str(d,"eta")+"\nEstimate: "+money(num(d,"estimatePaisa"))+"\nApproval: "+pretty(str(d,"approvalStatus"))).setPositiveButton("Close",null).show());
        boolean closed=Arrays.asList("delivered","cancelled","unrepairable").contains(str(d,"status"));
        if(staff()&&!closed){labels.add("Edit issue / condition / ETA");actions.add(()->form("Repair details",new String[]{"Issue","Condition","Expected completion"},new String[]{str(d,"reportedIssue"),str(d,"physicalCondition"),str(d,"eta")},v->{if(!required(v[0]))return false;updateTicket(d,map("reportedIssue",v[0],"physicalCondition",v[1],"eta",v[2]));return true;}));labels.add("Assign technician");actions.add(()->pick("Select technician",db.collection("users").whereEqualTo("role","technician"),"name",u->updateTicket(d,map("assignedTechnicianId",u.getId()))));}
        if((staff()||tech())&&!closed){labels.add("Inspection checklist");actions.add(()->inspection(d));labels.add("Attach / replace photo evidence");actions.add(()->{photoTicketId=d.getId();photoPicker.launch("image/*");});labels.add("Record diagnosis");actions.add(()->form("Customer-visible diagnosis",new String[]{"Diagnosis"},new String[]{str(d,"diagnosis")},v->{if(!required(v[0]))return false;updateTicket(d,map("diagnosis",v[0]));return true;}));labels.add("Next repair step");actions.add(()->status(d));}
        if(staff()&&!closed&&Arrays.asList("received","under_inspection","awaiting_approval").contains(str(d,"status"))){labels.add("Send / revise estimate for approval");actions.add(()->sendEstimate(d));}
        if(customerCanDecide(d)){labels.add("Approve estimate");actions.add(()->decideEstimate(d,true));labels.add("Decline estimate");actions.add(()->decideEstimate(d,false));}
        if(!closed&&(staff()||(tech()&&"under_inspection".equals(str(d,"status"))))){labels.add("Cancellation / unrepairable");actions.add(()->exceptionActions(d));}
        if(owner()&&str(d,"status").equals("cancelled")){labels.add("Delete cancelled ticket");actions.add(()->confirm("Permanently delete cancelled ticket",()->save(d.getReference().delete(),null)));}
        if("ready_for_pickup".equals(str(d,"status"))){
            if("customer".equals(role)){labels.add("Show private pickup pass");actions.add(()->showPickupPass(d));}
            if(staff()){labels.add("Scan pickup QR");actions.add(()->scanPickup(d));labels.add("Enter pickup code");actions.add(()->manualPickup(d));}
        }
        if("delivered".equals(str(d,"status"))&&(staff()||"customer".equals(role))){
            labels.add("Warranty details");actions.add(()->showWarranty(d));labels.add("Warranty claim");actions.add(()->warrantyClaim(d));
            labels.add("Payment / PDF receipt");actions.add(()->paymentDetails(d));
        }
        options("Repair ticket",labels.toArray(new String[0]),i->actions.get(i).run());
    }
    private void inspection(DocumentSnapshot d){
        String[] checks={"Physical condition recorded","Customer-reported issue confirmed","Component diagnosis completed","Final safety and functionality checks"};boolean[] selected=new boolean[4];long mask=num(d,"inspectionChecks");for(int n=0;n<4;n++)selected[n]=(mask&(1L<<n))!=0;
        new AlertDialog.Builder(this).setTitle("Device inspection").setMultiChoiceItems(checks,selected,(dialog,which,checked)->selected[which]=checked).setNegativeButton("Cancel",null).setPositiveButton("Save",(dialog,which)->{long value=0;for(int n=0;n<4;n++)if(selected[n])value|=1L<<n;updateTicket(d,map("inspectionChecks",value));}).show();
    }
    private boolean customerCanDecide(DocumentSnapshot d){return "customer".equals(role)&&uid.equals(str(d,"customerUid"))&&"awaiting_approval".equals(str(d,"status"))&&"sent".equals(str(d,"approvalStatus"));}
    private boolean canWork(DocumentSnapshot d){return staff()||(tech()&&uid.equals(str(d,"assignedTechnicianId")));}
    private String workflowHint(DocumentSnapshot d){
        String state=str(d,"status");boolean work=canWork(d);
        switch(state){
            case "requested":return staff()?"Confirm physical receipt of the device.":"Wait for reception to receive your device.";
            case "received":return work?"Start inspection and record the diagnosis.":"Your device has been received. Inspection comes next.";
            case "under_inspection":return staff()?(str(d,"diagnosis").isEmpty()?"Record the diagnosis, then send the repair estimate for customer approval.":"Diagnosis is recorded. Send an estimate to request customer approval."):work?"Complete inspection by recording the diagnosis and checklist. Reception or owner will send the estimate.":"The technician is inspecting your device. Wait for the estimate.";
            case "awaiting_approval":return customerCanDecide(d)?"Review the repair cost and approve or decline it.":staff()?"Waiting for customer approval. You may revise the estimate if necessary.":"Waiting for customer approval. Repair cannot begin yet.";
            case "approved":return work?"Estimate approved. Start the repair.":"Your estimate is approved. The technician can now start repairing.";
            case "in_repair":return work?"Repair the device, then start quality testing. If parts are missing, mark Awaiting parts.":"Your device is being repaired.";
            case "awaiting_parts":return work?"Resume repair when the required parts are available.":"Repair is waiting for spare parts.";
            case "quality_testing":return work?"Check safety and functionality before marking the device ready for pickup.":"Your device is undergoing quality testing.";
            case "ready_for_pickup":return staff()?"Verify the customer's QR or pickup code before delivery.":"customer".equals(role)?"Show your private pickup pass at reception.":"Reception will verify the pickup pass and deliver the device.";
            case "delivered":return "Device delivered. Payment receipt and warranty details are available to authorized users.";
            case "cancelled":case "unrepairable":return "This ticket is closed. No further repair status changes are available.";
            default:return "No guided action is available for this status.";
        }
    }
    private void guideButton(LinearLayout panel,String title,Runnable close,Runnable action){button(panel,title,()->{if(busy){message("Please finish the current save first.");return;}close.run();action.run();});}
    private void addWorkflowButtons(LinearLayout panel,DocumentSnapshot d,Runnable close){
        String state=str(d,"status");boolean work=canWork(d);
        switch(state){
            case "requested":if(staff())guideButton(panel,"Confirm device received",close,()->advance(d,"received"));break;
            case "received":if(work)guideButton(panel,"Start inspection",close,()->advance(d,"under_inspection"));break;
            case "under_inspection":
                if(work){guideButton(panel,"Complete inspection / record diagnosis",close,()->completeInspection(d));guideButton(panel,"Inspection checklist",close,()->inspection(d));}
                if(staff())guideButton(panel,"Send estimate for approval",close,()->sendEstimate(d));break;
            case "awaiting_approval":
                if(customerCanDecide(d)){guideButton(panel,"Approve "+money(num(d,"estimatePaisa")),close,()->decideEstimate(d,true));guideButton(panel,"Decline estimate",close,()->decideEstimate(d,false));}
                else if(staff())guideButton(panel,"Revise estimate",close,()->sendEstimate(d));break;
            case "approved":if(work)guideButton(panel,"Start repair",close,()->advance(d,"in_repair"));break;
            case "in_repair":if(work){guideButton(panel,"Use spare part",close,()->choosePart(d));guideButton(panel,"Start quality testing",close,()->advance(d,"quality_testing"));guideButton(panel,"Waiting for parts",close,()->advance(d,"awaiting_parts"));}break;
            case "awaiting_parts":if(work)guideButton(panel,"Resume repair",close,()->advance(d,"in_repair"));break;
            case "quality_testing":if(work){guideButton(panel,"Quality passed · ready for pickup",close,()->advance(d,"ready_for_pickup"));guideButton(panel,"Return to repair",close,()->advance(d,"in_repair"));}break;
            case "ready_for_pickup":if(staff())guideButton(panel,"Scan customer pickup QR",close,()->scanPickup(d));else if("customer".equals(role))guideButton(panel,"Show private pickup QR",close,()->showPickupPass(d));break;
        }
    }
    private void advance(DocumentSnapshot d,String target){confirm("Mark as "+pretty(target),()->updateTicket(d,map("status",target)));}
    private void completeInspection(DocumentSnapshot d){
        if(!canWork(d)||!"under_inspection".equals(str(d,"status")))return;
        form("Complete inspection — record diagnosis",new String[]{"Customer-visible diagnosis"},new String[]{str(d,"diagnosis")},v->{if(!required(v[0])||v[0].length()>500){message("Enter a diagnosis of up to 500 characters.");return false;}updateTicket(d,map("diagnosis",v[0]),()->message(staff()?"Diagnosis saved. Reopen the ticket and send the estimate.":"Diagnosis saved. Reception or owner can now send the estimate."));return true;});
    }
    private void sendEstimate(DocumentSnapshot d){
        if(!staff()||!Arrays.asList("received","under_inspection","awaiting_approval").contains(str(d,"status")))return;
        if(str(d,"diagnosis").trim().isEmpty()){message("Record the diagnosis before sending the estimate.");return;}
        form("Send estimate for customer approval",new String[]{"Total amount in PKR"},new String[]{"draft".equals(str(d,"approvalStatus"))?"":java.math.BigDecimal.valueOf(num(d,"estimatePaisa"),2).toPlainString()},v->{try{long p=new java.math.BigDecimal(v[0]).movePointRight(2).longValueExact();if(p<0||p>1000000000L)throw new ArithmeticException();updateTicket(d,map("estimatePaisa",p,"approvalStatus","sent","status","awaiting_approval"));return true;}catch(Exception e){message("Enter a valid non-negative amount (up to two decimal places).");return false;}});
    }
    private void decideEstimate(DocumentSnapshot d,boolean approve){if(!customerCanDecide(d))return;confirm(approve?"Approve "+money(num(d,"estimatePaisa")):"Decline estimate",()->updateTicket(d,map("approvalStatus",approve?"approved":"declined","status",approve?"approved":"under_inspection")));}
    private void exceptionActions(DocumentSnapshot d){
        if(closed(d)||!canWork(d))return;List<String> labels=new ArrayList<>();List<String> targets=new ArrayList<>();
        if(staff()){labels.add("Cancel repair");targets.add("cancelled");}
        if("under_inspection".equals(str(d,"status"))){labels.add("Mark unrepairable");targets.add("unrepairable");}
        if(labels.isEmpty()){message("No exception actions are available.");return;}
        options("Close repair without completion",labels.toArray(new String[0]),i->advance(d,targets.get(i)));
    }
    private void status(DocumentSnapshot d){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(8),dp(18),dp(16));
        card(panel,pretty(str(d,"status")),workflowHint(d),"NEXT STEP",null);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Next repair step").setView(panel).setNegativeButton("Close",null).create();
        addWorkflowButtons(panel,d,dialog::dismiss);dialog.show();
    }
    private void updateTicket(DocumentSnapshot d,Map<String,Object> m){updateTicket(d,m,null);}
    private void updateTicket(DocumentSnapshot d,Map<String,Object> m,Runnable after){
        if(busy)return;
        m.put("updatedAt",FieldValue.serverTimestamp());
        DocumentReference event=d.getReference().collection("statusEvents").document();
        save(db.runTransaction(tx->{DocumentSnapshot current=tx.get(d.getReference());
            if(!current.exists() || !Objects.equals(current.get("updatedAt"),d.get("updatedAt"))) throw new FirebaseFirestoreException("Ticket has changed. Reopen the latest record.", FirebaseFirestoreException.Code.ABORTED);
            tx.update(d.getReference(),m);if(m.containsKey("status")&&!Objects.equals(m.get("status"),str(current,"status")))tx.set(event,map("from",str(current,"status"),"to",m.get("status"),"at",FieldValue.serverTimestamp(),"actor",uid));return null;
        }),after);
    }
    private void attachEvidence(String id,android.net.Uri uri){
        if(busy||role==null||(!staff()&&!tech())){message("Sign in as authorized staff before attaching evidence.");return;}busy=true;String actor=uid;
        new Thread(()->{try{
            android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();bounds.inJustDecodeBounds=true;
            try(java.io.InputStream stream=getContentResolver().openInputStream(uri)){android.graphics.BitmapFactory.decodeStream(stream,null,bounds);}
            if(bounds.outWidth<1||bounds.outHeight<1)throw new java.io.IOException("Invalid image");
            int sample=1;while(Math.max(bounds.outWidth,bounds.outHeight)/sample>1000)sample*=2;
            android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();opts.inSampleSize=sample;
            android.graphics.Bitmap bitmap;try(java.io.InputStream stream=getContentResolver().openInputStream(uri)){bitmap=android.graphics.BitmapFactory.decodeStream(stream,null,opts);}if(bitmap==null)throw new java.io.IOException("Image cannot be opened");
            int max=Math.max(bitmap.getWidth(),bitmap.getHeight());if(max>640){android.graphics.Bitmap smaller=android.graphics.Bitmap.createScaledBitmap(bitmap,Math.max(1,bitmap.getWidth()*640/max),Math.max(1,bitmap.getHeight()*640/max),true);if(smaller!=bitmap)bitmap.recycle();bitmap=smaller;}
            java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,75,bytes);if(bytes.size()>150000){bytes.reset();bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,45,bytes);}bitmap.recycle();if(bytes.size()>150000)throw new java.io.IOException("Image too large after compression");byte[] data=bytes.toByteArray();
            runOnUiThread(()->{busy=false;FirebaseUser u=auth.getCurrentUser();if(isDestroyed()||u==null||!actor.equals(u.getUid()))return;save(db.collection("inspectionEvidence").document(id).set(map("ticketId",id,"image",Blob.fromBytes(data),"updatedBy",actor,"updatedAt",FieldValue.serverTimestamp())),null);});
        }catch(Exception error){runOnUiThread(()->{busy=false;if(!isDestroyed())message("Photo attachment failed: "+error.getMessage());});}}).start();
    }
    private void viewEvidence(DocumentSnapshot d){db.collection("inspectionEvidence").document(d.getId()).get(Source.SERVER).addOnSuccessListener(this,record->{if(!record.exists()){message("No photo evidence attached yet.");return;}Blob blob=record.getBlob("image");if(blob==null){message("Photo unavailable.");return;}byte[] bytes=blob.toBytes();android.graphics.Bitmap bitmap=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length);if(bitmap==null){message("Photo cannot be displayed.");return;}android.widget.ImageView image=new android.widget.ImageView(this);image.setAdjustViewBounds(true);image.setImageBitmap(bitmap);new AlertDialog.Builder(this).setTitle("Inspection evidence").setView(image).setPositiveButton("Close",null).show();}).addOnFailureListener(this,e->message("Unable to load evidence: "+e.getMessage()));}
    private void warrantyClaim(DocumentSnapshot ticket){DocumentReference ref=db.collection("warrantyClaims").document(ticket.getId());ref.get(Source.SERVER).addOnSuccessListener(this,claim->{if(!claim.exists()){
        if(!"customer".equals(role)){message("No warranty claim filed for this ticket.");return;}Date delivered=ticket.getDate("deliveredAt");if(delivered==null||System.currentTimeMillis()>=delivered.getTime()+30L*86400000){message("This ticket is outside the recorded warranty period.");return;}
        form("Submit warranty claim",new String[]{"Describe the recurring issue"},new String[]{""},v->{if(!required(v[0]))return false;save(ref.set(map("ticketId",ticket.getId(),"customerUid",uid,"issue",v[0],"status","submitted","createdAt",FieldValue.serverTimestamp(),"updatedAt",FieldValue.serverTimestamp())),null);return true;});return;}
        if(staff()&&"submitted".equals(str(claim,"status"))){options("Warranty claim: "+str(claim,"issue"),new String[]{"Mark under review","Decline claim"},i->confirm("Update claim",()->save(ref.update(map("status",i==0?"under_review":"declined","updatedAt",FieldValue.serverTimestamp())),null)));}
        else if(staff()&&"under_review".equals(str(claim,"status"))){options("Warranty claim: "+str(claim,"issue"),new String[]{"Resolve claim","Decline claim"},i->confirm("Update claim",()->save(ref.update(map("status",i==0?"resolved":"declined","updatedAt",FieldValue.serverTimestamp())),null)));}
        else new AlertDialog.Builder(this).setTitle("Warranty claim").setMessage(str(claim,"issue")+"\nStatus: "+pretty(str(claim,"status"))).setPositiveButton("Close",null).show();
    }).addOnFailureListener(this,e->message("Unable to load warranty claim: "+e.getMessage()));}
    private String newPickupCode(){
        byte[] bytes=new byte[8];new java.security.SecureRandom().nextBytes(bytes);
        StringBuilder code=new StringBuilder();for(byte b:bytes)code.append(String.format(Locale.ROOT,"%02X",b&255));return code.toString();
    }
    private void showPickupPass(DocumentSnapshot ticket){
        if(!"customer".equals(role)||busy)return;
        DocumentReference ref=db.collection("pickupPasses").document(ticket.getId());
        final String candidate=newPickupCode();busy=true;
        db.runTransaction(tx->{DocumentSnapshot current=tx.get(ticket.getReference());
            if(!current.exists()||!uid.equals(str(current,"customerUid"))||!"ready_for_pickup".equals(str(current,"status")))throw new FirebaseFirestoreException("Pickup is not available.",FirebaseFirestoreException.Code.FAILED_PRECONDITION);
            DocumentSnapshot p=tx.get(ref);if(p.exists())return str(p,"code");
            tx.set(ref,map("ticketId",ticket.getId(),"customerUid",uid,"code",candidate,"createdAt",FieldValue.serverTimestamp()));return candidate;
        }).addOnCompleteListener(this,t->{busy=false;if(t.isSuccessful())renderPickup(ticket,t.getResult());else message("Could not load pickup pass. Check internet and rules.");});
    }
    private void renderPickup(DocumentSnapshot ticket,String code){
        if(code==null||!code.matches("[0-9A-F]{16}")){message("Invalid pickup pass.");return;}
        try{
            com.google.zxing.common.BitMatrix matrix=new com.google.zxing.qrcode.QRCodeWriter().encode("RF1:"+ticket.getId()+":"+code,com.google.zxing.BarcodeFormat.QR_CODE,512,512);
            int[] pixels=new int[512*512];for(int y=0;y<512;y++)for(int x=0;x<512;x++)pixels[y*512+x]=matrix.get(x,y)?android.graphics.Color.BLACK:android.graphics.Color.WHITE;
            android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(pixels,512,512,android.graphics.Bitmap.Config.ARGB_8888);
            LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);int pad=(int)(20*getResources().getDisplayMetrics().density);panel.setPadding(pad,pad,pad,pad);
            TextView details=new TextView(this);details.setText(str(ticket,"deviceLabel")+"\nOne-time code: "+code+"\nShow only to reception when collecting your device.");details.setTextIsSelectable(true);panel.addView(details);
            android.widget.ImageView qr=new android.widget.ImageView(this);qr.setImageBitmap(bitmap);qr.setAdjustViewBounds(true);int size=(int)(240*getResources().getDisplayMetrics().density);LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(size,size);params.gravity=android.view.Gravity.CENTER_HORIZONTAL;panel.addView(qr,params);
            android.widget.ScrollView scroll=new android.widget.ScrollView(this);scroll.addView(panel);
            AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Secure pickup pass").setView(scroll).setPositiveButton("Close",null).create();dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        }catch(Exception e){message("QR unavailable. Use pickup code: "+code);}
    }
    private void manualPickup(DocumentSnapshot d){
        if(!staff()||busy)return;
        form("Verify pickup",new String[]{"16-character code from customer"},new String[]{""},v->{String code=v[0].replace("-","").replace(" ","").toUpperCase(Locale.ROOT);if(!code.matches("[0-9A-F]{16}")){message("Enter the complete pickup code.");return false;}verifyPickup(d.getId(),code);return true;});
    }
    private void scanPickup(DocumentSnapshot ticket){
        if(!staff()||busy)return;pickupTicketId=ticket==null?"*":ticket.getId();
        com.journeyapps.barcodescanner.ScanOptions options=new com.journeyapps.barcodescanner.ScanOptions();options.setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.QR_CODE);options.setPrompt("Scan customer's RepairFlow pickup QR");options.setBeepEnabled(false);
        try{pickupScanner.launch(options);}catch(Exception e){pickupTicketId=null;message("Camera unavailable. Use Enter pickup code instead.");}
    }
    private void verifyPickup(String id,String code){
        if(!staff()||busy||!code.matches("[0-9A-F]{16}")){message("Invalid pickup code or account.");return;}
        db.collection("repairTickets").document(id).get(Source.SERVER).addOnSuccessListener(this,ticket->{
            if(!ticket.exists()||!"ready_for_pickup".equals(str(ticket,"status"))){message("This repair is not ready for pickup.");return;}
            confirm("Confirm physical handover of "+str(ticket,"deviceLabel"),()->updateTicket(ticket,map("status","delivered","pickupProof",code,"deliveredAt",FieldValue.serverTimestamp(),"deliveredBy",uid)));
        }).addOnFailureListener(this,e->message("Unable to verify pickup. Check your connection."));
    }
    private void showWarranty(DocumentSnapshot ticket){
        com.google.firebase.Timestamp delivered=ticket.getTimestamp("deliveredAt");
        if(delivered==null){message("No verified delivery date is available for this older repair.");return;}
        long until=delivered.toDate().getTime()+30L*24*60*60*1000;
        java.text.DateFormat format=java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM);
        new AlertDialog.Builder(this).setTitle("Repair warranty").setMessage("Device: "+str(ticket,"deviceLabel")+"\nDelivered: "+format.format(delivered.toDate())+"\nWarranty ends: "+format.format(new Date(until))+"\n"+(System.currentTimeMillis()<until?"Within warranty period":"Warranty period ended")+"\n30-day repair service policy. Contact reception for coverage and claims.").setPositiveButton("Close",null).show();
    }
    private void paymentDetails(DocumentSnapshot ticket){
        if(busy)return;
        DocumentReference ref=db.collection("repairPayments").document(ticket.getId());
        ref.get(Source.SERVER).addOnSuccessListener(this,p->{
            if(!p.exists()){
                if(!staff()){message("No payment recorded yet. Contact reception.");return;}
                if(!"approved".equals(str(ticket,"approvalStatus"))){message("No approved estimate. Contact owner.");return;}
                String[] methods={"cash","bank_transfer","other"};
                options("Record actual payment: "+money(num(ticket,"estimatePaisa")),new String[]{"Cash received","Bank transfer received","Other payment received"},i->confirm("Confirm full payment already received",()->{
                    if(busy)return;
                    save(db.runTransaction(tx->{
                        DocumentSnapshot current=tx.get(ticket.getReference()),existing=tx.get(ref);
                        if(existing.exists()||!current.exists()||!"delivered".equals(str(current,"status"))||!"approved".equals(str(current,"approvalStatus"))||num(current,"estimatePaisa")!=num(ticket,"estimatePaisa"))throw new FirebaseFirestoreException("Payment already recorded or ticket changed.",FirebaseFirestoreException.Code.ABORTED);
                        tx.set(ref,map("ticketId",ticket.getId(),"customerUid",str(current,"customerUid"),"amountPaisa",num(current,"estimatePaisa"),"method",methods[i],"recordedBy",uid,"paidAt",FieldValue.serverTimestamp()));return null;
                    }),()->paymentDetails(ticket));
                }));
                return;
            }
            new AlertDialog.Builder(this).setTitle("Payment recorded").setMessage(money(num(p,"amountPaisa"))+"\nMethod: "+pretty(str(p,"method"))+"\nTicket: "+ticket.getId()).setNegativeButton("Close",null).setPositiveButton("Save PDF receipt",(a,b)->exportReceipt(ticket,p)).show();
        }).addOnFailureListener(this,e->message("Could not load payment: "+e.getMessage()));
    }
    private void exportReceipt(DocumentSnapshot ticket,DocumentSnapshot payment){
        Date date=payment.getDate("paidAt");
        invoiceLines=new String[]{"RepairFlow AI", "Repair payment receipt", "Ticket: "+ticket.getId(),"Device: "+str(ticket,"deviceLabel"),"Amount paid: "+money(num(payment,"amountPaisa")),"Method: "+pretty(str(payment,"method")),"Recorded: "+(date==null?"Not available":new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm z",Locale.US).format(date)),"Status: Delivered", "Payment recorded by shop staff; not a bank receipt."};
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/pdf");intent.putExtra(Intent.EXTRA_TITLE,"RepairFlow-Receipt-"+ticket.getId()+".pdf");
        try{startActivityForResult(intent,EXPORT_INVOICE);}catch(android.content.ActivityNotFoundException e){invoiceLines=null;message("No document picker available.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=EXPORT_INVOICE)return;
        String[] lines=invoiceLines;invoiceLines=null;
        if(result!=RESULT_OK||data==null||data.getData()==null||lines==null)return;
        FirebaseUser user=auth.getCurrentUser();if(user==null||!uid.equals(user.getUid())){message("Sign in again to export.");return;}
        android.graphics.pdf.PdfDocument pdf=new android.graphics.pdf.PdfDocument();
        try(java.io.OutputStream output=getContentResolver().openOutputStream(data.getData())){
            if(output==null)throw new java.io.IOException("Could not open file");
            android.graphics.pdf.PdfDocument.Page page=pdf.startPage(new android.graphics.pdf.PdfDocument.PageInfo.Builder(595,842,1).create());
            android.graphics.Canvas canvas=page.getCanvas();android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            paint.setColor(android.graphics.Color.rgb(21,156,136));canvas.drawRect(0,0,595,12,paint);int y=64;
            for(int i=0;i<lines.length;i++){
                paint.setColor(i==0?android.graphics.Color.rgb(21,156,136):android.graphics.Color.rgb(11,20,30));paint.setTextSize(i==0?26:i==1?19:12);
                String line=lines[i];if(line.length()>250)line=line.substring(0,247)+"...";while(!line.isEmpty()){int count=paint.breakText(line,true,495,null);if(count<=0)break;canvas.drawText(line.substring(0,count),50,y,paint);line=line.substring(count);y+=22;}y+=12;
            }
            pdf.finishPage(page);pdf.writeTo(output);message("PDF receipt saved.");
        }catch(Exception e){message("PDF export failed: "+e.getMessage());}finally{try{pdf.close();}catch(Exception ignored){}}
    }
    private void inventory(){
        if(owner())button(nav,"+ Add part",()->partForm(null));
        if(staff())button(nav,"Movement history",()->movementHistory(null));
        label(nav,owner()?"Manage catalog and stock":staff()?"Stock in / stock out":"View available spare parts");
        listen(db.collection("inventoryParts"),docs->{long total=0,low=0;for(DocumentSnapshot d:docs){total+=num(d,"onHandQuantity");if(num(d,"onHandQuantity")<=num(d,"reorderThreshold"))low++;}metrics(content,new String[]{"SKUs","In stock","Low stock"},new long[]{docs.size(),total,low});if(low>0){
                StringBuilder summary=new StringBuilder();
                for(DocumentSnapshot p:docs)if(num(p,"onHandQuantity")<=num(p,"reorderThreshold"))
                    summary.append(str(p,"name")).append(" · ").append(num(p,"onHandQuantity")).append(" left\n");
                card(content,"Reorder alert",summary.toString().trim(),"LOW STOCK",null);
            }
            label(content,"Spare-parts catalog");
            if(docs.isEmpty())card(content,"No stock records",owner()?"Tap + Add part to create your first part.":"Ask the owner to add spare parts.","",null);
            for(DocumentSnapshot d:docs)card(content,str(d,"name"),"SKU: "+str(d,"sku")+" • Stock: "+num(d,"onHandQuantity")+"\nPrice: "+money(num(d,"sellingPriceInPaisa"))+(owner()?(d.getLong("costPaisa")==null?"\nSet purchase cost before repair use":"\nCost: "+money(num(d,"costPaisa"))):""),num(d,"onHandQuantity")<=num(d,"reorderThreshold")?"LOW STOCK":"IN STOCK",staff()?()->stockActions(d):null);});
    }
    private void stockActions(DocumentSnapshot part){
        String[] actions=owner()?new String[]{"Stock in","Stock out (non-repair)","Movement history","Edit part details","Delete empty part"}:
            new String[]{"Stock in","Stock out (non-repair)","Movement history"};
        options(str(part,"name"),actions,i->{
            if(i<2) changeStock(part,null,i==0);
            else if(i==2) movementHistory(part);
            else if(i==3&&owner()) partForm(part);
            else if(i==4&&owner()){
                if(num(part,"onHandQuantity")!=0){message("Only empty parts can be deleted.");return;}
                confirm("Delete empty part",()->{if(!busy)save(part.getReference().delete(),null);});
            }
        });
    }
    private void choosePart(DocumentSnapshot job){
        db.collection("inventoryParts").get(Source.SERVER).addOnSuccessListener(this,s->{
            List<DocumentSnapshot> parts=new ArrayList<>();
            List<String> labels=new ArrayList<>();
            for(DocumentSnapshot p:s.getDocuments()){
                long q=num(p,"onHandQuantity");if(q<=0)continue;
                parts.add(p);labels.add(str(p,"name")+" · "+str(p,"sku")+" · "+q+" available");
            }
            if(parts.isEmpty()){message("No stock available. Receive parts first.");return;}
            options("Use on this repair",labels.toArray(new String[0]),i->changeStock(parts.get(i),job,false));
        }).addOnFailureListener(this,e->message("Unable to load parts. Check connection and permissions."));
    }
    private Map<String,Object> movement(String partId,Map<String,Object> part,long before,long delta,String kind,String ticket){
        return map("partId",partId,"name",part.get("name"),"sku",part.get("sku"),
            "unitCost",part.getOrDefault("costPaisa",-1L),"before",before,"delta",delta,"after",before+delta,
            "kind",kind,"ticketId",ticket,"actor",uid,"createdAt",FieldValue.serverTimestamp());
    }
    private FirebaseFirestoreException stockFailure(String reason){
        return new FirebaseFirestoreException(reason,FirebaseFirestoreException.Code.FAILED_PRECONDITION);
    }
    private void changeStock(DocumentSnapshot part,DocumentSnapshot job,boolean incoming){
        if(busy||(job==null&&!staff()))return;
        String kind=job!=null?"repair":incoming?"received":"issued";
        form(pretty(kind)+" · "+str(part,"name"),new String[]{"Quantity · available "+num(part,"onHandQuantity")},new String[]{"1"},v->{
            if(busy)return false;
            final long delta;
            try{delta=StockMath.quantity(v[0],false)*(incoming?1:-1);}
            catch(Exception e){message("Enter a whole quantity from 1 to 1,000,000.");return false;}
            DocumentReference log=db.collection("stockMovements").document();
            save(db.runTransaction(tx->{
                DocumentSnapshot fresh=tx.get(part.getReference());
                if(!fresh.exists()||!str(fresh,"sku").equals(str(part,"sku")))throw stockFailure("Part changed. Select it again.");
                if(job!=null){
                    DocumentSnapshot current=tx.get(job.getReference());
                    if(!current.exists()||!canWork(current)||!StockMath.eligible(str(current,"status"),str(current,"approvalStatus")))
                        throw stockFailure("Refresh the repair. Only approved jobs in repair can use parts.");
                    if(fresh.getLong("costPaisa")==null)throw stockFailure("Ask the owner to set purchase cost in Edit part details.");
                }
                long before=num(fresh,"onHandQuantity"),after;
                try{after=StockMath.balance(before,delta);}
                catch(IllegalArgumentException e){throw stockFailure("Insufficient stock or stock limit exceeded.");}
                tx.update(fresh.getReference(),"onHandQuantity",after,"lastMove",log.getId());
                tx.set(log,movement(fresh.getId(),fresh.getData(),before,delta,kind,job==null?"":job.getId()));
                return null;
            }),null);return true;
        });
    }
    private void movementHistory(DocumentSnapshot p){
        Query q=db.collection("stockMovements");
        if(p!=null)q=q.whereEqualTo("partId",p.getId());
        else q=q.orderBy("createdAt",Query.Direction.DESCENDING).limit(100);
        q.get(Source.SERVER).addOnSuccessListener(this,s->{
            List<DocumentSnapshot> rows=new ArrayList<>(s.getDocuments());
            rows.sort((a,b)->b.getTimestamp("createdAt").compareTo(a.getTimestamp("createdAt")));
            List<String> lines=new ArrayList<>();
            for(DocumentSnapshot m:rows){
                long delta=num(m,"delta");
                lines.add(str(m,"name")+" · "+str(m,"sku")+" · "+pretty(str(m,"kind"))+" "+(delta>0?"+":"")+delta+
                    "\n"+num(m,"before")+" → "+num(m,"after")+" · "+java.text.DateFormat.getDateTimeInstance().format(m.getDate("createdAt"))+
                    (str(m,"ticketId").isEmpty()?"":"\nTicket "+str(m,"ticketId"))+"\nBy "+str(m,"actor"));
            }
            if(lines.isEmpty()){message("No movements recorded since the inventory update.");return;}
            androidx.recyclerview.widget.RecyclerView list=new androidx.recyclerview.widget.RecyclerView(this);
            list.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(this));
            list.setAdapter(new MovementAdapter(lines));
            list.addItemDecoration(new androidx.recyclerview.widget.DividerItemDecoration(this,android.widget.LinearLayout.VERTICAL));
            new AlertDialog.Builder(this).setTitle(p==null?"Latest 100 movements":"Part history").setView(list).setNegativeButton("Close",null).show();
        }).addOnFailureListener(this,e->message("Cannot load stock history. Check Firestore rules."));
    }
    private void jobCosts(DocumentSnapshot job){
        db.collection("stockMovements").whereEqualTo("ticketId",job.getId()).get(Source.SERVER).addOnSuccessListener(this,s->{
            StringBuilder lines=new StringBuilder();long total=0;
            try{
                for(DocumentSnapshot m:s.getDocuments()){
                    long delta=num(m,"delta"),unit=num(m,"unitCost");
                    total=StockMath.cost(total,delta,unit);
                    lines.append(str(m,"name")).append(" × ").append(-delta).append(" · ").append(money(-delta*unit)).append("\n");
                }
            }catch(RuntimeException ex){message("Cost unavailable. Check movement data.");return;}
            if(s.isEmpty())lines.append("No parts logged since this update.\n");
            final long cost=total;
            lines.append("\nRecorded parts cost · ").append(money(cost));
            if("approved".equals(str(job,"approvalStatus")))lines.append("\nEstimated margin · ").append(money(num(job,"estimatePaisa")-cost));
            db.collection("repairPayments").document(job.getId()).get(Source.SERVER).addOnSuccessListener(this,p->{
                if(p.exists())lines.append("\nPayment received · ").append(money(num(p,"amountPaisa"))).append("\nGross profit on recorded parts · ").append(money(num(p,"amountPaisa")-cost));
                else lines.append("\nNo payment recorded.");
                lines.append("\n\nExcludes labour, overhead and unlogged parts. The approved bill stays unchanged.");
                new AlertDialog.Builder(this).setTitle("Repair costs").setMessage(lines.toString()).setPositiveButton("Close",null).show();
            }).addOnFailureListener(this,e->message("Payment could not be verified."));
        }).addOnFailureListener(this,e->message("Could not load repair costs."));
    }
    private String decimal(long n){return java.math.BigDecimal.valueOf(n,2).toPlainString();}
    private void partForm(DocumentSnapshot p){
        boolean add=p==null;
        String[] labels=add?new String[]{"Name","SKU","Low-stock threshold","Selling price (PKR)","Purchase cost per unit (PKR)","Opening quantity"}:
            new String[]{"Name","SKU","Low-stock threshold","Selling price (PKR)","Purchase cost per unit (PKR)"};
        String[] defaults=add?new String[]{"","","2","0","","0"}:new String[]{str(p,"name"),str(p,"sku"),""+num(p,"reorderThreshold"),
            decimal(num(p,"sellingPriceInPaisa")),p.getLong("costPaisa")==null?"":decimal(num(p,"costPaisa"))};
        form("Inventory part",labels,defaults,v->{
            if(busy||!owner()||!required(v[0],v[1]))return false;
            try{
                Map<String,Object> data=map("name",v[0],"sku",v[1],"reorderThreshold",StockMath.quantity(v[2],true),
                    "sellingPriceInPaisa",StockMath.price(v[3]),"costPaisa",StockMath.price(v[4]));
                if(!add){save(p.getReference().update(data),null);return true;}
                long opening=StockMath.quantity(v[5],true);
                DocumentReference ref=db.collection("inventoryParts").document();
                DocumentReference log=db.collection("stockMovements").document();
                data.put("onHandQuantity",opening);data.put("lastMove",log.getId());
                WriteBatch batch=db.batch();
                batch.set(ref,data);batch.set(log,movement(ref.getId(),data,0,opening,"opening",""));
                save(batch.commit(),null);return true;
            }catch(IllegalArgumentException|ArithmeticException e){message("Use whole quantities and PKR amounts with up to two decimal places.");return false;}
        });
    }
    private void staffPage(){listen(db.collection("users"),docs->{for(DocumentSnapshot d:docs){if(str(d,"role").equals("customer"))continue;card(content,str(d,"name"),str(d,"email"),pretty(str(d,"role")),null);}});}
}
