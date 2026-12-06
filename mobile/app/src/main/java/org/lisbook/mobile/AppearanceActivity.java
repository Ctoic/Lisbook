package org.lisbook.mobile;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.Window;

/** Rebind native screens when a locally saved appearance choice changes. */
abstract class AppearanceActivity extends Activity {
    private boolean appliedLight;
    private String appliedLocale;
    @Override protected void onCreate(Bundle state){
        appliedLight=AppAppearance.isLight(this);
        appliedLocale=AppLanguage.locale(this);
        setTheme(appliedLight?android.R.style.Theme_Material_Light_NoActionBar:android.R.style.Theme_Material_NoActionBar);
        super.onCreate(state);
        applyWindowAppearance();
    }
    final void applyWindowAppearance(){
        Window window=getWindow();
        int color=appliedLight?DesignTokens.LIGHT_CANVAS:DesignTokens.DARK_CANVAS;
        window.setStatusBarColor(color);window.setNavigationBarColor(color);
        View decor=window.getDecorView();
        int mask=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        int flags=decor.getSystemUiVisibility();
        decor.setSystemUiVisibility(appliedLight?flags|mask:flags&~mask);
    }
    final boolean refreshAppearance(){
        boolean light=AppAppearance.isLight(this);
        String locale=AppLanguage.locale(this);
        if(light==appliedLight&&locale.equals(appliedLocale))return false;
        appliedLocale=locale;
        appliedLight=light;
        setTheme(light?android.R.style.Theme_Material_Light_NoActionBar:android.R.style.Theme_Material_NoActionBar);
        applyWindowAppearance();
        onAppearanceChanged();
        return true;
    }
    protected void onAppearanceChanged(){recreate();}
    @Override protected void onResume(){super.onResume();refreshAppearance();}
}
