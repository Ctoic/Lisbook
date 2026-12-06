package org.lisbook.mobile;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import org.json.JSONObject;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;

public final class DownloadsActivity extends AppearanceActivity {
    private String tr(int id,Object... args){return AppLanguage.text(this,id,args);}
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
        LinearLayout root=ui.mountPage(this);

        ScrollView scroll=new ScrollView(this);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        auxiliaryAudio=ui.new AuxiliaryAudio(root);
        ui.auxiliaryNav(this,root,"Library");
        LinearLayout body=ui.column();
        ui.contentInsets(body,MobileUi.SPACE_3,MobileUi.SPACE_5);
        ui.content(scroll,body);

        LinearLayout header=ui.screenHeader(tr(R.string.l10n_android_settings_downloads));
        LinearLayout.LayoutParams back=new LinearLayout.LayoutParams(-2,-2);
        back.setMarginEnd(ui.dp(MobileUi.SPACE_2));
        header.addView(ui.plainBackAction(tr(R.string.l10n_web_reader_back_previous),this::finish),0,back);
        ui.pinHeader(scroll,header);

        ui.add(body,ui.actionRow("library",tr(R.string.l10n_android_downloads_manage),tr(R.string.l10n_android_downloads_show),()->
            startActivity(new Intent(this,LibraryActivity.class).putExtra("offline",true))),0);
        body.addView(ui.divider());
        content=ui.column();
        ui.add(body,content,MobileUi.SPACE_4);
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
            ui.add(content,ui.emptyState("download",tr(R.string.l10n_android_library_no_downloads),
                tr(R.string.l10n_android_downloads_empty_hint)),0);
            return;
        }

        int total=groups.size()+books.size();
        ui.add(content,ui.text((total==1?tr(R.string.l10n_android_downloads_book_count_one,"count",total):tr(R.string.l10n_android_downloads_book_count_many,"count",total)),14,ui.MUTED,false),0);
        if(!groups.isEmpty())ui.add(content,ui.sectionTitle(tr(R.string.l10n_android_downloads_audiobooks)),MobileUi.SPACE_4);
        for(Map.Entry<String,List<JSONObject>> group:groups.entrySet()){
            List<JSONObject> entries=group.getValue();
            JSONObject first=entries.get(0);
            String book=group.getKey();
            String title=first.optString("bookTitle",tr(R.string.l10n_web_copy_audiobook));
            String count=(entries.size()==1?tr(R.string.l10n_android_discover_chapter_count_one,"count",entries.size()):tr(R.string.l10n_web_catalogue_chapter_count,"count",entries.size()));
            View cover=editorial.cover(title,"audio",book,first.optString("cover"),false);
            entry(cover,title,count+" · Audio",tr(R.string.l10n_android_downloads_chapter_title,"title",title),()->LibraryActivity.openOfflineBook(this,book));
        }
        if(!books.isEmpty())ui.add(content,ui.sectionTitle(tr(R.string.l10n_web_copy_documents)),MobileUi.SPACE_4);
        for(JSONObject document:books){
            String title=document.optString("title");
            String kind=document.optString("kind");
            String key=document.optString("key");
            View cover=editorial.documentCover(title,kind,document.optString("item"),key,false);
            entry(cover,title,kind.toUpperCase(Locale.ROOT),tr(R.string.l10n_android_downloads_open_title,"title",title),()->EbookActivity.open(this,key));
        }
    }

    private void entry(View cover,String title,String detail,String label,Runnable open){
        LinearLayout row=new LinearLayout(this){
            @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
        };
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(ui.ripple(Color.TRANSPARENT,MobileUi.CONTROL_RADIUS,0));
        ui.pad(row,0,MobileUi.SPACE_2,MobileUi.SPACE_1,MobileUi.SPACE_2);
        cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        row.addView(cover,new LinearLayout.LayoutParams(ui.dp(56),ui.dp(72)));
        LinearLayout labels=ui.column();
        ui.pad(labels,MobileUi.SPACE_3,0,MobileUi.SPACE_2,0);
        labels.addView(editorial.label(title,15));
        ui.add(labels,ui.text(detail,13,ui.MUTED,false),MobileUi.SPACE_1);
        if(Build.VERSION.SDK_INT>=30){
            row.setStateDescription(detail);
            labels.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(ui.icon("chevron",ui.MUTED,20));
        row.setContentDescription(label);
        row.setFocusable(true);
        row.setOnClickListener(view->open.run());
        ui.add(content,row,MobileUi.SPACE_1);
        content.addView(ui.divider());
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
