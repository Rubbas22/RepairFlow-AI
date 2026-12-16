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
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private String uid, role, name, section="home";
    private LinearLayout nav, content;
    private TextView heading, subtitle;
    private ListenerRegistration subscription, profileSubscription;
    private boolean busy;
    private String pickupTicketId;
    private final androidx.activity.result.ActivityResultLauncher<com.journeyapps.barcodescanner.ScanOptions> pickupScanner =
        registerForActivityResult(new com.journeyapps.barcodescanner.ScanContract(), result -> {
            String id=pickupTicketId; pickupTicketId=null;
            if(result.getContents()==null || id==null)return;
            String[] parts=result.getContents().split(":",-1);
            if(parts.length!=3 || !"RF1".equals(parts[0]) || !id.equals(parts[1])){message("This QR does not belong to the selected repair.");return;}
            verifyPickup(id,parts[2]);
        });
    private static final int EXPORT_INVOICE = 912;
    private String[] invoiceLines;
    public static void open(android.app.Activity a) {
        Intent i=new Intent(a,WorkspaceActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK); a.startActivity(i);
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); safeContent(R.layout.activity_rf_workspace);
        nav=findViewById(R.id.flow_nav);content=findViewById(R.id.flow_content);
        heading=findViewById(R.id.flow_heading);subtitle=findViewById(R.id.flow_subtitle);
        if(state!=null) { section=state.getString("section","home"); invoiceLines=state.getStringArray("invoiceLines"); pickupTicketId=state.getString("pickupTicketId"); }
        findViewById(R.id.flow_theme).setOnClickListener(v->toggleTheme());
        findViewById(R.id.flow_logout).setOnClickListener(v->signOut());
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){public void handleOnBackPressed(){if(role!=null&&!section.equals("home"))show("home");else finish();}});
        FirebaseUser u=FirebaseAuth.getInstance().getCurrentUser();
        if(u==null){signOut();return;} uid=u.getUid();loadProfile();
    }
    @Override protected void onSaveInstanceState(Bundle b){b.putString("section",section);b.putStringArray("invoiceLines",invoiceLines);b.putString("pickupTicketId",pickupTicketId);super.onSaveInstanceState(b);}
    private void signOut(){stopList();if(profileSubscription!=null){profileSubscription.remove();profileSubscription=null;}FirebaseAuth.getInstance().signOut();Intent i=new Intent(this,WelcomeActivity.class);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);startActivity(i);}
    private void stopList(){if(subscription!=null){subscription.remove();subscription=null;}}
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
        stopList(); nav.removeAllViews();content.removeAllViews();role=null;
        subtitle.setText("Checking your account and permissions…");
        db.collection("users").document(uid).get(Source.SERVER).addOnCompleteListener(this,t->{
            if(!t.isSuccessful()){subtitle.setText("Could not verify account. Internet access is required.");button(content,"Retry",this::loadProfile);return;}
            DocumentSnapshot d=t.getResult();
            if(!d.exists()){
                subtitle.setText("Finish your customer profile.");
                button(content,"Complete profile",()->form("Complete profile",new String[]{"Full name","Phone (optional)"},new String[]{"",""},v->{
                    if(v[0].length()<2||v[0].length()>100||v[1].length()>25){message("Enter your full name");return false;}
                    FirebaseUser u=FirebaseAuth.getInstance().getCurrentUser();if(u==null){signOut();return false;}
                    save(db.collection("users").document(uid).set(SignupActivity.profile(u,v[0],v[1])),this::loadProfile);return true;
                }));return;
            }
            role=str(d,"role");name=str(d,"name");
            if(!Arrays.asList("owner","reception","technician","customer").contains(role)){role=null;subtitle.setText("Your account has no valid assigned role. Contact the owner.");return;}
            if(Boolean.FALSE.equals(d.getBoolean("active"))){role=null;subtitle.setText("Account disabled. Contact the owner.");return;}
            String initialRole=role;
            profileSubscription=db.collection("users").document(uid).addSnapshotListener((snap,e)->{
                if(isFinishing()||isDestroyed())return;
                if(snap!=null && snap.getMetadata().isFromCache())return;
                if(e!=null || snap==null || !snap.exists() || !initialRole.equals(str(snap,"role")) || Boolean.FALSE.equals(snap.getBoolean("active"))){signOut();}
            });
            show(section);
        });
    }
    private void button(LinearLayout parent,String label,Runnable action){Button b=(Button)getLayoutInflater().inflate(R.layout.rf_workspace_button,parent,false);b.setText(label);b.setOnClickListener(v->action.run());parent.addView(b);}
    private void card(LinearLayout parent,String title,String detail,String tag,Runnable action){View v=getLayoutInflater().inflate(R.layout.rf_workspace_card,parent,false);((TextView)v.findViewById(R.id.flow_card_title)).setText(title);((TextView)v.findViewById(R.id.flow_card_detail)).setText(detail);((TextView)v.findViewById(R.id.flow_card_tag)).setText(tag);v.setClickable(action!=null);v.setFocusable(action!=null);if(action!=null)v.setOnClickListener(x->action.run());parent.addView(v);}
    private void show(String page){
        if(role==null)return;stopList();section=page;nav.removeAllViews();content.removeAllViews();
        heading.setText(page.equals("home")?pretty(role.equals("reception")?"receptionist":role)+" workspace":pretty(page));
        subtitle.setText("Hello, "+name+" • "+pretty(role));
        if(!page.equals("home"))button(nav,"Back to dashboard",()->show("home"));
        switch(page){
            case "customers": if(staff())customers();else show("home");break;
            case "devices": if(staff()||role.equals("customer"))devices();else show("home");break;
            case "repairs":repairs();break;
            case "inventory":if(staff())inventory();else show("home");break;
            case "staff":if(owner())staffPage();else show("home");break;
            default:section="home";home();break;
        }
    }
    private void home(){
        if(staff()){
            card(nav,"Customer records","Register and update repair clients","CUSTOMERS",()->show("customers"));
            card(nav,"Device intake","Manage linked devices","DEVICES",()->show("devices"));
            card(nav,"Repair tickets","Create, assign and track jobs","REPAIRS",()->show("repairs"));
            card(nav,"Parts inventory","Stock quantities and prices","INVENTORY",()->show("inventory"));
            if(owner())card(nav,"Staff directory","View staff accounts and assigned roles","TEAM",()->show("staff"));
        }else if(tech())card(nav,"Assigned repairs","Diagnose and update your assigned jobs","MY JOBS",()->show("repairs"));
        else {card(nav,"Track my repairs","Status, estimate and approval","MY REPAIRS",()->show("repairs"));card(nav,"My devices","Register and view your devices","DEVICES",()->show("devices"));}
        card(nav,"RepairFlow AI Assistant","Ask about repairs, estimates and pickup","LOCAL AI",()->startActivity(new Intent(this,RepairAssistantActivity.class)));
        card(nav,"My profile","Update your name and phone","ACCOUNT",this::editProfile);
        listen(ticketQuery(),docs->{long active=0,ready=0,closed=0;for(DocumentSnapshot d:docs){String s=str(d,"status");if(s.equals("ready_for_pickup"))ready++;if(Arrays.asList("delivered","cancelled","unrepairable").contains(s))closed++;else active++;}card(content,"Live repair overview",active+" active • "+ready+" ready for pickup\n"+closed+" closed","TOTAL "+docs.size(),()->show("repairs"));});
    }
    private Query ticketQuery(){CollectionReference c=db.collection("repairTickets");return staff()?c: c.whereEqualTo(tech()?"assignedTechnicianId":"customerUid",uid);}
    interface Docs {void accept(List<DocumentSnapshot> docs);}
    private void listen(Query q,Docs action){
        card(content,"Loading records…","Connecting to Firestore","",null);
        subscription=q.addSnapshotListener(MetadataChanges.INCLUDE,(s,e)->{if(isFinishing()||isDestroyed())return;content.removeAllViews();if(e!=null){card(content,"Could not load records",e.getMessage(),"RETRY",()->show(section));return;}
            if(s==null)return;if(s.getMetadata().isFromCache() || s.getMetadata().hasPendingWrites()){card(content,"Connecting or syncing","Waiting for server-confirmed records.","SYNC",null);return;}
            if(s.isEmpty())card(content,"No records yet","New records will appear here.","",null);
            List<DocumentSnapshot> list=new ArrayList<>(s.getDocuments());Collections.reverse(list);action.accept(list);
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
            FirebaseUser current=FirebaseAuth.getInstance().getCurrentUser();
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
        if(staff())button(nav,"+ New repair ticket",()->pick("Select device",db.collection("devices"),"model",this::newTicket));
        if("customer".equals(role))button(nav,"+ Request a repair",()->pick("Choose your registered device",db.collection("devices").whereEqualTo("customerUid",uid),"model",this::requestOwnRepair));
        listen(ticketQuery(),docs->{for(DocumentSnapshot d:docs)card(content,str(d,"deviceLabel"),str(d,"reportedIssue")+"\nTicket: "+d.getId()+"\nEstimate: "+money(num(d,"estimatePaisa")),pretty(str(d,"status")),()->ticketActions(d));});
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
        if((staff()||tech())&&!closed){labels.add("Record diagnosis");actions.add(()->form("Customer-visible diagnosis",new String[]{"Diagnosis"},new String[]{str(d,"diagnosis")},v->{if(!required(v[0]))return false;updateTicket(d,map("diagnosis",v[0]));return true;}));labels.add("Update repair status");actions.add(()->status(d));}
        if(staff()&&!closed&&Arrays.asList("received","under_inspection","awaiting_approval").contains(str(d,"status"))){labels.add("Send estimate for approval");actions.add(()->form("Estimate",new String[]{"Total amount in PKR"},new String[]{""},v->{try{long p=new java.math.BigDecimal(v[0]).movePointRight(2).longValueExact();if(p<0||p>1000000000L)throw new ArithmeticException();updateTicket(d,map("estimatePaisa",p,"approvalStatus","sent","status","awaiting_approval"));return true;}catch(Exception e){message("Enter a valid non-negative amount (up to two decimal places).");return false;}}));}
        if(role.equals("customer")&&str(d,"status").equals("awaiting_approval")&&str(d,"approvalStatus").equals("sent")){labels.add("Approve estimate");actions.add(()->confirm("Approve "+money(num(d,"estimatePaisa")),()->updateTicket(d,map("approvalStatus","approved","status","approved"))));labels.add("Decline estimate");actions.add(()->confirm("Decline estimate",()->updateTicket(d,map("approvalStatus","declined","status","under_inspection"))));}
        if(owner()&&str(d,"status").equals("cancelled")){labels.add("Delete cancelled ticket");actions.add(()->confirm("Permanently delete cancelled ticket",()->save(d.getReference().delete(),null)));}
        if("ready_for_pickup".equals(str(d,"status"))){
            if("customer".equals(role)){labels.add("Show private pickup pass");actions.add(()->showPickupPass(d));}
            if(staff()){labels.add("Scan pickup QR");actions.add(()->scanPickup(d));labels.add("Enter pickup code");actions.add(()->form("Verify pickup",new String[]{"16-character code from customer"},new String[]{""},v->{String code=v[0].replace("-","").replace(" ","").toUpperCase(Locale.ROOT);if(!code.matches("[0-9A-F]{16}")){message("Enter the complete pickup code.");return false;}verifyPickup(d.getId(),code);return true;}));}
        }
        if("delivered".equals(str(d,"status"))&&(staff()||"customer".equals(role))){
            labels.add("Warranty details");actions.add(()->showWarranty(d));
            labels.add("Payment / PDF receipt");actions.add(()->paymentDetails(d));
        }
        options("Repair ticket",labels.toArray(new String[0]),i->actions.get(i).run());
    }
    private void status(DocumentSnapshot d){String old=str(d,"status");List<String> next=new ArrayList<>();switch(old){case "requested":if(staff())next.add("received");break;case "received":next.add("under_inspection");break;case "under_inspection":next.add("unrepairable");break;case "approved":next.add("in_repair");break;case "in_repair":next.add("awaiting_parts");next.add("quality_testing");break;case "awaiting_parts":next.add("in_repair");break;case "quality_testing":next.add("in_repair");next.add("ready_for_pickup");break;case "ready_for_pickup":if(staff()){message("Use Scan pickup QR or Enter pickup code to deliver the device.");return;}break;}if(staff())next.add("cancelled");if(next.isEmpty()){message("No status changes are available.");return;}String[] display=new String[next.size()];for(int i=0;i<display.length;i++)display[i]=pretty(next.get(i));options("Change status",display,i->updateTicket(d,map("status",next.get(i))));}
    private void updateTicket(DocumentSnapshot d,Map<String,Object> m){
        if(busy)return;
        m.put("updatedAt",FieldValue.serverTimestamp());
        save(db.runTransaction(tx->{DocumentSnapshot current=tx.get(d.getReference());
            if(!current.exists() || !Objects.equals(current.get("updatedAt"),d.get("updatedAt"))) throw new FirebaseFirestoreException("Ticket has changed. Reopen the latest record.", FirebaseFirestoreException.Code.ABORTED);
            tx.update(d.getReference(),m);return null;
        }),null);
    }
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
    private void scanPickup(DocumentSnapshot ticket){
        if(!staff())return;pickupTicketId=ticket.getId();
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
        FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();if(user==null||!uid.equals(user.getUid())){message("Sign in again to export.");return;}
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
    private void inventory(){if(owner())button(nav,"+ Add part",()->partForm(null));listen(db.collection("inventoryParts"),docs->{for(DocumentSnapshot d:docs)card(content,str(d,"name"),"SKU: "+str(d,"sku")+" • Stock: "+num(d,"onHandQuantity")+"\nPrice: "+money(num(d,"sellingPriceInPaisa")),num(d,"onHandQuantity")<=num(d,"reorderThreshold")?"LOW STOCK":"IN STOCK",owner()?()->options(str(d,"name"),new String[]{"Edit part","Delete part"},i->{if(i==0)partForm(d);else confirm("Delete inventory part",()->save(d.getReference().delete(),null));}):null);});}
    private void partForm(DocumentSnapshot d){form("Inventory part",new String[]{"Name","SKU","Quantity","Low-stock threshold","Selling price (PKR)"},d==null?new String[]{"","","0","2","0"}:new String[]{str(d,"name"),str(d,"sku"),""+num(d,"onHandQuantity"),""+num(d,"reorderThreshold"),java.math.BigDecimal.valueOf(num(d,"sellingPriceInPaisa"),2).toPlainString()},v->{if(!required(v[0],v[1]))return false;try{long q=Long.parseLong(v[2]),min=Long.parseLong(v[3]),price=new java.math.BigDecimal(v[4]).movePointRight(2).longValueExact();if(q<0||min<0||price<0||q>1000000||min>1000000||price>1000000000L)throw new ArithmeticException();Map<String,Object> data=map("name",v[0],"sku",v[1],"onHandQuantity",q,"reorderThreshold",min,"sellingPriceInPaisa",price);save(d==null?db.collection("inventoryParts").document().set(data):d.getReference().update(data),null);return true;}catch(Exception e){message("Enter valid non-negative stock and price values.");return false;}});}
    private void staffPage(){listen(db.collection("users"),docs->{for(DocumentSnapshot d:docs){if(str(d,"role").equals("customer"))continue;card(content,str(d,"name"),str(d,"email"),pretty(str(d,"role")),null);}});}
}
