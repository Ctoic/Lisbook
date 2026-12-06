package org.lisbook.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

/** Local application appearance, independent from document reading preferences. */
final class AppAppearance {
    static final String SYSTEM="system", LIGHT="light", DARK="dark";
    private static final String FILE="lisbook-appearance", KEY="mode";
    private AppAppearance(){}
    static String normalize(String value){
        return LIGHT.equals(value)||DARK.equals(value)?value:SYSTEM;
    }
    static String mode(Context context){
        return normalize(context.getSharedPreferences(FILE,Context.MODE_PRIVATE).getString(KEY,SYSTEM));
    }
    static void set(Context context,String value){
        context.getSharedPreferences(FILE,Context.MODE_PRIVATE).edit().putString(KEY,normalize(value)).apply();
    }
    static boolean resolve(String mode,int uiMode){
        return LIGHT.equals(mode)||(SYSTEM.equals(normalize(mode))&&(uiMode&Configuration.UI_MODE_NIGHT_MASK)!=Configuration.UI_MODE_NIGHT_YES);
    }
    static boolean isLight(Context context){
        return resolve(mode(context),context.getResources().getConfiguration().uiMode);
    }
    static String label(String mode){
        return LIGHT.equals(mode)?"Clair":DARK.equals(mode)?"Sombre":"Système";
    }
}
