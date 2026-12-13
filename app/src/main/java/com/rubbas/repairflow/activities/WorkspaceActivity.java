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
    public static void open(android.app.Activity a) {
        Intent i=new Intent(a,WorkspaceActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK); a.startActivity(i);
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); safeContent(R.layout.activity_rf_workspace);
        nav=findViewById(R.id.flow_nav);content=findViewById(R.id.flow_content);
        heading=findViewById(R.id.flow_heading);subtitle=findViewById(R.id.flow_subtitle);
        if(state!=null) section=state.getString("section","home");
        findViewById(R.id.flow_theme).setOnClickListener(v->toggleTheme());
        findViewById(R.id.flow_logout).setOnClickListener(v->signOut());
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){public void handleOnBackPressed(){if(role!=null&&!section.equals("home"))show("home");else finish();}});
        FirebaseUser u=FirebaseAuth.getInstance().getCurrentUser();
        if(u==null){signOut();return;} uid=u.getUid();loadProfile();
    }
    @Override protected void onSaveInstanceState(Bundle b){b.putString("section",section);super.onSaveInstanceState(b);}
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
        else {card(nav,"Track my repairs","Status, estimate and approval","MY REPAIRS",()->show("repairs"));card(nav,"My devices","View devices linked to your account","DEVICES",()->show("devices"));}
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
        Query q=staff()?db.collection("devices"):db.collection("devices").whereEqualTo("customerUid",uid);
        listen(q,docs->{for(DocumentSnapshot d:docs)card(content,str(d,"brand")+" "+str(d,"model"),str(d,"category")+" • "+str(d,"serialReference"),Boolean.FALSE.equals(d.getBoolean("active"))?"ARCHIVED":"ACTIVE",staff()?()->options("Device",new String[]{"Edit device","Archive / restore"},i->{if(i==0)deviceForm(d,null);else confirm("Change device availability",()->save(d.getReference().update("active",Boolean.FALSE.equals(d.getBoolean("active"))),null));}):null);});
    }
    private void deviceForm(DocumentSnapshot d,DocumentSnapshot c){String[] defaults=d==null?new String[]{"","","",""}:new String[]{str(d,"category"),str(d,"brand"),str(d,"model"),str(d,"serialReference")};
        form("Device details",new String[]{"Category (e.g. phone)","Brand","Model","Serial reference (optional)"},defaults,v->{if(!required(v[0],v[1],v[2]))return false;Map<String,Object> m=map("category",v[0],"brand",v[1],"model",v[2],"serialReference",v[3]);if(d==null){m.putAll(map("customerUid",str(c,"customerUid"),"customerId",c.getId(),"active",true,"createdAt",FieldValue.serverTimestamp()));save(db.collection("devices").document().set(m),null);}else save(d.getReference().update(m),null);return true;});}
    private void repairs(){
        if(staff())button(nav,"+ New repair ticket",()->pick("Select device",db.collection("devices"),"model",this::newTicket));
        listen(ticketQuery(),docs->{for(DocumentSnapshot d:docs)card(content,str(d,"deviceLabel"),str(d,"reportedIssue")+"\nTicket: "+d.getId()+"\nEstimate: "+money(num(d,"estimatePaisa")),pretty(str(d,"status")),()->ticketActions(d));});
    }
    private void newTicket(DocumentSnapshot device){form("New repair ticket",new String[]{"Reported issue","Physical condition","Expected completion (optional)"},new String[]{"","",""},v->{if(!required(v[0]))return false;DocumentReference ref=db.collection("repairTickets").document();save(ref.set(map("ticketId",ref.getId(),"customerUid",str(device,"customerUid"),"customerId",str(device,"customerId"),"deviceId",device.getId(),"deviceLabel",str(device,"brand")+" "+str(device,"model"),"reportedIssue",v[0],"physicalCondition",v[1],"eta",v[2],"status","received","assignedTechnicianId","","createdBy",uid,"diagnosis","","estimatePaisa",0L,"approvalStatus","draft","createdAt",FieldValue.serverTimestamp(),"updatedAt",FieldValue.serverTimestamp())),null);return true;});}
    private void ticketActions(DocumentSnapshot d){
        List<String> labels=new ArrayList<>();List<Runnable> actions=new ArrayList<>();
        labels.add("View complete details");actions.add(()->new AlertDialog.Builder(this).setTitle(str(d,"deviceLabel")).setMessage("Ticket: "+d.getId()+"\nStatus: "+pretty(str(d,"status"))+"\nIssue: "+str(d,"reportedIssue")+"\nCondition: "+str(d,"physicalCondition")+"\nDiagnosis (customer-visible): "+str(d,"diagnosis")+"\nExpected completion: "+str(d,"eta")+"\nEstimate: "+money(num(d,"estimatePaisa"))+"\nApproval: "+pretty(str(d,"approvalStatus"))).setPositiveButton("Close",null).show());
        boolean closed=Arrays.asList("delivered","cancelled","unrepairable").contains(str(d,"status"));
        if(staff()&&!closed){labels.add("Edit issue / condition / ETA");actions.add(()->form("Repair details",new String[]{"Issue","Condition","Expected completion"},new String[]{str(d,"reportedIssue"),str(d,"physicalCondition"),str(d,"eta")},v->{if(!required(v[0]))return false;updateTicket(d,map("reportedIssue",v[0],"physicalCondition",v[1],"eta",v[2]));return true;}));labels.add("Assign technician");actions.add(()->pick("Select technician",db.collection("users").whereEqualTo("role","technician"),"name",u->updateTicket(d,map("assignedTechnicianId",u.getId()))));}
        if((staff()||tech())&&!closed){labels.add("Record diagnosis");actions.add(()->form("Customer-visible diagnosis",new String[]{"Diagnosis"},new String[]{str(d,"diagnosis")},v->{if(!required(v[0]))return false;updateTicket(d,map("diagnosis",v[0]));return true;}));labels.add("Update repair status");actions.add(()->status(d));}
        if(staff()&&!closed&&Arrays.asList("received","under_inspection","awaiting_approval").contains(str(d,"status"))){labels.add("Send estimate for approval");actions.add(()->form("Estimate",new String[]{"Total amount in PKR"},new String[]{""},v->{try{long p=new java.math.BigDecimal(v[0]).movePointRight(2).longValueExact();if(p<0||p>1000000000L)throw new ArithmeticException();updateTicket(d,map("estimatePaisa",p,"approvalStatus","sent","status","awaiting_approval"));return true;}catch(Exception e){message("Enter a valid non-negative amount (up to two decimal places).");return false;}}));}
        if(role.equals("customer")&&str(d,"status").equals("awaiting_approval")&&str(d,"approvalStatus").equals("sent")){labels.add("Approve estimate");actions.add(()->confirm("Approve "+money(num(d,"estimatePaisa")),()->updateTicket(d,map("approvalStatus","approved","status","approved"))));labels.add("Decline estimate");actions.add(()->confirm("Decline estimate",()->updateTicket(d,map("approvalStatus","declined","status","under_inspection"))));}
        if(owner()&&str(d,"status").equals("cancelled")){labels.add("Delete cancelled ticket");actions.add(()->confirm("Permanently delete cancelled ticket",()->save(d.getReference().delete(),null)));}
        options("Repair ticket",labels.toArray(new String[0]),i->actions.get(i).run());
    }
    private void status(DocumentSnapshot d){String old=str(d,"status");List<String> next=new ArrayList<>();switch(old){case "received":next.add("under_inspection");break;case "under_inspection":next.add("unrepairable");break;case "approved":next.add("in_repair");break;case "in_repair":next.add("awaiting_parts");next.add("quality_testing");break;case "awaiting_parts":next.add("in_repair");break;case "quality_testing":next.add("in_repair");next.add("ready_for_pickup");break;case "ready_for_pickup":if(staff())next.add("delivered");break;}if(staff())next.add("cancelled");if(next.isEmpty()){message("No status changes are available.");return;}String[] display=new String[next.size()];for(int i=0;i<display.length;i++)display[i]=pretty(next.get(i));options("Change status",display,i->updateTicket(d,map("status",next.get(i))));}
    private void updateTicket(DocumentSnapshot d,Map<String,Object> m){
        if(busy)return;
        m.put("updatedAt",FieldValue.serverTimestamp());
        save(db.runTransaction(tx->{DocumentSnapshot current=tx.get(d.getReference());
            if(!current.exists() || !Objects.equals(current.get("updatedAt"),d.get("updatedAt"))) throw new FirebaseFirestoreException("Ticket has changed. Reopen the latest record.", FirebaseFirestoreException.Code.ABORTED);
            tx.update(d.getReference(),m);return null;
        }),null);
    }
    private void inventory(){if(owner())button(nav,"+ Add part",()->partForm(null));listen(db.collection("inventoryParts"),docs->{for(DocumentSnapshot d:docs)card(content,str(d,"name"),"SKU: "+str(d,"sku")+" • Stock: "+num(d,"onHandQuantity")+"\nPrice: "+money(num(d,"sellingPriceInPaisa")),num(d,"onHandQuantity")<=num(d,"reorderThreshold")?"LOW STOCK":"IN STOCK",owner()?()->options(str(d,"name"),new String[]{"Edit part","Delete part"},i->{if(i==0)partForm(d);else confirm("Delete inventory part",()->save(d.getReference().delete(),null));}):null);});}
    private void partForm(DocumentSnapshot d){form("Inventory part",new String[]{"Name","SKU","Quantity","Low-stock threshold","Selling price (PKR)"},d==null?new String[]{"","","0","2","0"}:new String[]{str(d,"name"),str(d,"sku"),""+num(d,"onHandQuantity"),""+num(d,"reorderThreshold"),java.math.BigDecimal.valueOf(num(d,"sellingPriceInPaisa"),2).toPlainString()},v->{if(!required(v[0],v[1]))return false;try{long q=Long.parseLong(v[2]),min=Long.parseLong(v[3]),price=new java.math.BigDecimal(v[4]).movePointRight(2).longValueExact();if(q<0||min<0||price<0||q>1000000||min>1000000||price>1000000000L)throw new ArithmeticException();Map<String,Object> data=map("name",v[0],"sku",v[1],"onHandQuantity",q,"reorderThreshold",min,"sellingPriceInPaisa",price);save(d==null?db.collection("inventoryParts").document().set(data):d.getReference().update(data),null);return true;}catch(Exception e){message("Enter valid non-negative stock and price values.");return false;}});}
    private void staffPage(){listen(db.collection("users"),docs->{for(DocumentSnapshot d:docs){if(str(d,"role").equals("customer"))continue;card(content,str(d,"name"),str(d,"email"),pretty(str(d,"role")),null);}});}
}
