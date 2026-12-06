package org.lisbook.mobile;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import org.json.JSONObject;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;

public final class DownloadsActivity extends Activity {
    private MobileUi ui;
    private EditorialUi editorial;
    private MobileUi.AuxiliaryAudio auxiliaryAudio;
    private LinearLayout content;
    private DownloadStore audio;
    private DocumentStore documents;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private String signature="";
    private final Runnable refresh=new Runnable(){
        public void run(){
            render();
            handler.postDelayed(this,2500);
        }
    };

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ui=new MobileUi(this);
        editorial=new EditorialUi(this,ui);
        audio=new DownloadStore(this);
        documents=new DocumentStore(this);
        LinearLayout root=ui.column();
        root.setBackgroundColor(MobileUi.BG);
        ui.mountShell(this,root);
        ui.systemInsets(root);

        ScrollView scroll=new ScrollView(this);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        auxiliaryAudio=ui.new AuxiliaryAudio(root);
        ui.auxiliaryNav(this,root,"Library");
        LinearLayout body=ui.column();
        ui.pad(body,16,14,16,24);
        ui.content(scroll,body);

        LinearLayout header=ui.screenHeader("Téléchargements");
        LinearLayout.LayoutParams back=new LinearLayout.LayoutParams(-2,-2);
        back.setMarginEnd(ui.dp(8));
        header.addView(ui.backAction("Retour à l’écran précédent",this::finish),0,back);
        ui.pinHeader(scroll,header);

        content=ui.column();
        ui.add(body,content,0);
        ui.add(body,ui.button("Gérer dans la bibliothèque",false,()->
            startActivity(new Intent(this,LibraryActivity.class).putExtra("offline",true))),16);
    }

    private void render(){
        List<JSONObject> chapters=audio.list();
        List<JSONObject> books=documents.list();
        String next=chapters.toString()+books.toString();
        if(next.equals(signature))return;
        signature=next;
        content.removeAllViews();
        Map<String,List<JSONObject>> groups=new LinkedHashMap<>();
        for(JSONObject chapter:chapters){
            groups.computeIfAbsent(chapter.optString("book"),id->new ArrayList<>()).add(chapter);
        }

        if(groups.isEmpty()&&books.isEmpty()){
            ui.add(content,ui.heading("Aucun téléchargement",19),8);
            ui.add(content,ui.text("Les chapitres et documents téléchargés apparaissent ici.",14,MobileUi.MUTED,false),8);
        }else{
            LinearLayout summary=ui.column();
            summary.setBackground(editorial.gradient());
            ui.pad(summary,16,16,16,16);
            int count=groups.size()+books.size();
            ui.add(summary,ui.heading(count+(count==1?" livre hors ligne":" livres hors ligne"),24),0);
            ui.add(content,summary,0);
        }

        for(Map.Entry<String,List<JSONObject>> group:groups.entrySet()){
            List<JSONObject> entries=group.getValue();
            JSONObject first=entries.get(0);
            String book=group.getKey();
            String title=first.optString("bookTitle","Livre audio");
            String count=entries.size()+(entries.size()==1?" chapitre":" chapitres");
            View cover=editorial.cover(title,"audio",book,first.optString("cover"),false);
            entry(cover,title,count+" · Audio","Chapitres hors ligne : "+title,()->LibraryActivity.openOfflineBook(this,book));
        }
        for(JSONObject document:books){
            String title=document.optString("title");
            String kind=document.optString("kind");
            String key=document.optString("key");
            View cover=editorial.documentCover(title,kind,document.optString("item"),key,false);
            entry(cover,title,kind.toUpperCase(Locale.ROOT),"Ouvrir hors ligne : "+title,()->EbookActivity.open(this,key));
        }
        ui.add(content,ui.text("Suivez ou annulez les transferts en cours dans leur catalogue.",12,MobileUi.MUTED,false),16);
    }

    private void entry(View cover,String title,String detail,String label,Runnable open){
        LinearLayout row=ui.row();
        row.setBackground(ui.ripple(MobileUi.SURFACE,14,MobileUi.LINE));
        ui.pad(row,10,10,12,10);
        row.addView(cover,new LinearLayout.LayoutParams(ui.dp(56),ui.dp(72)));
        LinearLayout labels=ui.column();
        ui.pad(labels,12,0,8,0);
        labels.addView(editorial.label(title,15));
        ui.add(labels,ui.text(detail,12,MobileUi.MUTED,false),6);
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(ui.icon("chevron",MobileUi.MUTED,20));
        row.setContentDescription(label);
        row.setFocusable(true);
        row.setOnClickListener(view->open.run());
        ui.add(content,row,8);
    }

    @Override protected void onStart(){
        super.onStart();
        auxiliaryAudio.start();
        refresh.run();
    }
    @Override protected void onStop(){
        handler.removeCallbacks(refresh);
        auxiliaryAudio.stop();
        super.onStop();
    }
}
