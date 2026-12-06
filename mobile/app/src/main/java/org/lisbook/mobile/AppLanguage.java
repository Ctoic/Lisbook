package org.lisbook.mobile;

import android.content.Context;
import android.content.res.Configuration;
import android.os.LocaleList;
import java.util.Locale;

/** Local native translation lookup; no global locale or user content mutation. */
final class AppLanguage {
    private static final String FILE="lisbook-language", KEY="locale";
    private AppLanguage(){}
    static String normalize(String value){return "en".equals(value)||"fr".equals(value)?value:"system";}
    static String mode(Context context){
        return normalize(context.getSharedPreferences(FILE,Context.MODE_PRIVATE).getString(KEY,"system"));
    }
    static String resolve(String mode,Locale system){
        String choice=normalize(mode);
        if(!"system".equals(choice))return choice;
        return "fr".equals(system.getLanguage())?"fr":"en";
    }
    static String locale(Context context){
        LocaleList locales=context.getResources().getConfiguration().getLocales();
        return resolve(mode(context),locales.isEmpty()?Locale.ENGLISH:locales.get(0));
    }
    static String label(Context context,String value){
        return text(context,"fr".equals(value)?R.string.l10n_settings_language_fr:"en".equals(value)?R.string.l10n_settings_language_en:R.string.l10n_settings_language_system);
    }
    static void set(Context context,String value){
        context.getSharedPreferences(FILE,Context.MODE_PRIVATE).edit().putString(KEY,normalize(value)).apply();
    }
    static String text(Context context,int id,Object... args){
        Configuration config=new Configuration(context.getResources().getConfiguration());
        config.setLocales(new LocaleList(Locale.forLanguageTag(locale(context))));
        return format(context.createConfigurationContext(config).getString(id),args);
    }
    static String format(String template,Object... args){
        java.util.Map<String,String> values=new java.util.HashMap<>();
        for(int i=0;i+1<args.length;i+=2)values.put(String.valueOf(args[i]),String.valueOf(args[i+1]));
        java.util.regex.Matcher matcher=java.util.regex.Pattern.compile("\\{([a-z][a-z0-9_]*)\\}").matcher(template);
        StringBuffer out=new StringBuffer();
        while(matcher.find())matcher.appendReplacement(out,java.util.regex.Matcher.quoteReplacement(values.getOrDefault(matcher.group(1),matcher.group())));
        matcher.appendTail(out);
        return out.toString();
    }
}
