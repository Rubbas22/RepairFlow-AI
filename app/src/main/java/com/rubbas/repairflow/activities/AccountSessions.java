package com.rubbas.repairflow.activities;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** One Firebase SDK session per account on this trusted device. No password storage. */
final class AccountSessions {
    private static String active;
    private static final String DEFAULT = "[DEFAULT]";
    private static SharedPreferences prefs(Context c) {return c.getSharedPreferences("rf_saved_sessions_v1",Context.MODE_PRIVATE);}
    static synchronized FirebaseApp app(Context c,String key) {
        if(DEFAULT.equals(key)) return FirebaseApp.getInstance();
        try {return FirebaseApp.getInstance(key);} catch(IllegalStateException e) {
            return FirebaseApp.initializeApp(c.getApplicationContext(),FirebaseApp.getInstance().getOptions(),key);
        }
    }
    static String key(String email) {
        try {byte[] b=MessageDigest.getInstance("SHA-256").digest(email.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));StringBuilder s=new StringBuilder("rf_account_");for(byte x:b)s.append(String.format(Locale.ROOT,"%02x",x&255));return s.toString();}
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    static Set<String> keys(Context c){return new LinkedHashSet<>(prefs(c).getStringSet("accounts",Collections.emptySet()));}
    static void remember(Context c,String key){Set<String> k=keys(c);k.add(key);prefs(c).edit().putStringSet("accounts",k).apply();}
    static void activate(Context c,String key){
        // Retire a duplicate legacy default session after a verified named sign-in.
        if(!DEFAULT.equals(key)){
            FirebaseUser chosen=FirebaseAuth.getInstance(app(c,key)).getCurrentUser();
            FirebaseAuth legacy=FirebaseAuth.getInstance();FirebaseUser old=legacy.getCurrentUser();
            if(chosen!=null&&old!=null&&chosen.getUid().equals(old.getUid())){legacy.signOut();Set<String> keys=keys(c);keys.remove(DEFAULT);prefs(c).edit().putStringSet("accounts",keys).apply();}
        }
        remember(c,key);active=key;
    }
    static FirebaseApp current(Context c){return active==null?null:app(c,active);}
    static void clearActive(){active=null;}
    static Map<String,String> saved(Context c){Map<String,String> result=new LinkedHashMap<>();Set<String> k=keys(c);k.add(DEFAULT);for(String key:k){
        if(key==null||(!DEFAULT.equals(key)&&!key.matches("rf_account_[0-9a-f]{64}")))continue;
        try{FirebaseUser u=FirebaseAuth.getInstance(app(c,key)).getCurrentUser();if(u!=null&&u.getEmail()!=null)result.put(key,u.getEmail());}
        catch(IllegalStateException | IllegalArgumentException ex){android.util.Log.w("RepairFlow","Saved session unavailable");}
    }return result;}
    static void forget(Context c,FirebaseApp app){FirebaseAuth.getInstance(app).signOut();Set<String> k=keys(c);k.remove(app.getName());prefs(c).edit().putStringSet("accounts",k).apply();if(Objects.equals(active,app.getName()))active=null;}
    private AccountSessions(){}
}
