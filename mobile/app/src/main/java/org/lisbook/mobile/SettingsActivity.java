package org.lisbook.mobile;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;

public final class SettingsActivity extends Activity {
    private MobileUi ui;
    @Override public void onCreate(Bundle b){super.onCreate(b);ui=new MobileUi(this);LinearLayout root=ui.column();root.setBackgroundColor(MobileUi.BG);setContentView(root);ui.systemInsets(root);ScrollView scroll=new ScrollView(this);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));LinearLayout body=ui.column();ui.pad(body,16,14,16,24);scroll.addView(body);EditorialUi e=new EditorialUi(this,ui);LinearLayout bar=e.brand();bar.addView(ui.iconAction("down","Fermer",false,this::finish));body.addView(bar);ui.add(body,ui.heading("Paramètres",28),20);ui.add(body,ui.text("Votre espace, vos préférences.",13,MobileUi.MUTED,false),8);
        ui.add(body,ui.heading("Bibliothèque et stockage",19),22);row(body,"folder","Dossiers de la bibliothèque","Gérer les emplacements autorisés",()->startActivity(new Intent(this,LibraryActivity.class).putExtra("storage",true)));row(body,"download","Téléchargements","Contenus enregistrés sur cet appareil",()->startActivity(new Intent(this,DownloadsActivity.class)));row(body,"book","Lecteur numérique","Ouvrir un PDF ou EPUB",()->startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("tab","Read")));
        ui.add(body,ui.heading("Confidentialité",19),22);row(body,"library","Historique local","Effacer les activités récentes sans supprimer les livres",()->new LisbookDialog.Builder(this).setTitle("Effacer l’historique récent ?").setMessage("Vos livres, favoris et positions de lecture restent conservés.").setNegativeButton("Annuler",null).setPositiveButton("Effacer",(d,w)->{getSharedPreferences("reading-state",MODE_PRIVATE).edit().remove("recent").remove("documents").apply();Toast.makeText(this,"Historique effacé",Toast.LENGTH_SHORT).show();}).show());
        ui.add(body,ui.heading("À propos",19),22);ui.add(body,ui.text("Lisbook · "+BuildConfig.VERSION_NAME+"\n"+BuildConfig.REVISION+" · "+BuildConfig.BUILT_AT,12,MobileUi.MUTED,false),10);ui.add(body,ui.text("Application locale. Les droits des œuvres dépendent de leur source et du pays d’utilisation.",12,MobileUi.MUTED,false),12);
    }
    private void row(LinearLayout parent,String icon,String title,String detail,Runnable action){LinearLayout row=ui.row();ui.pad(row,12,12,12,12);row.setBackground(ui.ripple(MobileUi.SURFACE,14,MobileUi.LINE));row.addView(ui.tileIcon(icon,MobileUi.ACCENT,40));LinearLayout labels=ui.column();ui.pad(labels,12,0,8,0);labels.addView(ui.heading(title,15));ui.add(labels,ui.text(detail,12,MobileUi.MUTED,false),5);row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));row.addView(ui.icon("chevron",MobileUi.MUTED,20));row.setFocusable(true);row.setOnClickListener(v->action.run());ui.add(parent,row,8);}
}
