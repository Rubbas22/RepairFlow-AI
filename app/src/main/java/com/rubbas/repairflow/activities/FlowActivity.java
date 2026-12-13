package com.rubbas.repairflow.activities;
import android.os.Bundle;
import android.content.res.Configuration;
import android.view.View;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

public abstract class FlowActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle state) {
        getDelegate().setLocalNightMode(getSharedPreferences("repairflow_welcome", MODE_PRIVATE)
                .getInt("theme_mode", AppCompatDelegate.MODE_NIGHT_YES));
        super.onCreate(state);
        EdgeToEdge.enable(this);
    }
    protected void safeContent(int layout) {
        setContentView(layout);
        View root = findViewById(com.rubbas.repairflow.R.id.flow_root);
        android.widget.ScrollView authScroll = root.findViewById(com.rubbas.repairflow.R.id.auth_scroll);
        View hero = root.findViewById(com.rubbas.repairflow.R.id.auth_hero);
        if (authScroll != null && hero != null) {
            AuthKeyboard.attach(root, authScroll, hero);
        } else {
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets i = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
        }
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat c = new WindowInsetsControllerCompat(getWindow(),root);
        c.setAppearanceLightStatusBars(!dark); c.setAppearanceLightNavigationBars(!dark);
    }
    protected void message(String s) { Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }
    protected void toggleTheme() {
        int mode = getDelegate().getLocalNightMode() == AppCompatDelegate.MODE_NIGHT_YES ? AppCompatDelegate.MODE_NIGHT_NO : AppCompatDelegate.MODE_NIGHT_YES;
        getSharedPreferences("repairflow_welcome",MODE_PRIVATE).edit().putInt("theme_mode",mode).apply();
        getDelegate().setLocalNightMode(mode);
    }
}
