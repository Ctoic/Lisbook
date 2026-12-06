package org.lisbook.mobile;

import android.content.Context;
import android.content.res.Configuration;
import android.os.LocaleList;
import java.util.Locale;

/** Local native translation lookup; no global locale or user content mutation. */
final class AppLanguage {
    private static final String FILE="lisbook-language", KEY="locale";
    private AppLanguage(){}
    static String normalize(String value){return "en".equals(value)?"en":"fr";}
    static String locale(Context context){
        return normalize(context.getSharedPreferences(FILE,Context.MODE_PRIVATE).getString(KEY,"fr"));
    }
    // Reserved for the later complete language settings flow and instrumented previews.
    static void set(Context context,String value){
        context.getSharedPreferences(FILE,Context.MODE_PRIVATE).edit().putString(KEY,normalize(value)).apply();
    }
    static String text(Context context,int id){
        Configuration config=new Configuration(context.getResources().getConfiguration());
        config.setLocales(new LocaleList(Locale.forLanguageTag(locale(context))));
        return context.createConfigurationContext(config).getString(id);
    }
}
