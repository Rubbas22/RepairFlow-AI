package com.rubbas.repairflow.activities;

import android.content.Context;
import android.content.SharedPreferences;

/** Local diagnostic for manual APK testing. No exception messages or account data. */
final class SwitchReport {
    private static boolean installed;
    private static volatile String step="Login";
    private static SharedPreferences prefs;
    static synchronized void install(Context context) {
        if(installed)return;
        prefs=context.getApplicationContext().getSharedPreferences("rf_switch_diag",Context.MODE_PRIVATE);
        Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();
        if(previous==null)return;
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
            try { prefs.edit().putString("report",describe(error)).commit(); }
            catch(Throwable ignored) {}
            finally { previous.uncaughtException(thread,error); }
        });
        installed=true;
    }
    static void stage(String value){step=value;}
    static String take(){
        String s=prefs.getString("report",null);
        if(s!=null)prefs.edit().remove("report").apply();
        return s;
    }
    static String describe(Throwable e){
        StringBuilder b=new StringBuilder(step);
        for(int n=0;e!=null&&n<4;n++,e=e.getCause()){
            b.append("\n").append(e.getClass().getSimpleName());
            int i=0;
            for(StackTraceElement f:e.getStackTrace()){
                String c=f.getClassName();
                if(i++<2||c.startsWith("com.rubbas.repairflow.")){
                    b.append("\n").append(c.substring(c.lastIndexOf('.')+1)).append(".").append(f.getMethodName()).append(" L").append(f.getLineNumber());
                    if(i>2)break;
                }
            }
        }
        return b.toString();
    }
}
