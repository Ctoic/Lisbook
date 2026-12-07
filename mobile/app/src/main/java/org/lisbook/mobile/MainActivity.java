package org.lisbook.mobile;

import android.app.Activity;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.webkit.*;
import android.view.View;
import android.view.Gravity;
import android.widget.*;
import java.io.*;
import java.util.*;

public final class MainActivity extends AppearanceActivity {
    private static final String HOST="appassets.androidplatform.net";
    private static final String START="https://"+HOST+"/index.html";
    private static final int PICK=41;
    private WebView web;
    private ValueCallback<Uri[]> pending;
    private boolean choosing=false;
    private MobileUi ui;
    private MobileUi.MiniPlayer mini;
    private LinearLayout shell,nav;
    private FrameLayout content;
    private View home;private ScrollView homeScroll;private LinearLayout recentPanel,shelfPanel,featuredPanel,contextPanel;private org.json.JSONObject contextBook;private final java.util.concurrent.ExecutorService catalogueWorker=java.util.concurrent.Executors.newSingleThreadExecutor();private boolean catalogueRequested=false;
    private String selected="Home";private boolean readerImmersive=false,videoImmersive=false;
    private int videoSystemFlags;
    private boolean readerOpenedFromSource;
    private android.window.OnBackInvokedCallback backCallback;
    private final BroadcastReceiver updates=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){mini.update(i);}};
    private void control(String action){try{startService(new Intent(this,AudioService.class).setAction(action));}catch(Exception ignored){}}
    private void library(String tab){startActivity(new Intent(this,LibraryActivity.class).putExtra("tab",tab));}
    private void setReaderImmersive(boolean value){readerImmersive=value;updateImmersiveChrome();}
    private void updateImmersiveChrome(){boolean hidden=readerImmersive||videoImmersive;if(nav!=null)nav.setVisibility(hidden?View.GONE:View.VISIBLE);if(mini!=null)mini.suppress(hidden);}
    @SuppressWarnings("deprecation")
    private void setVideoImmersive(boolean value){
        if(videoImmersive==value)return;
        View decor=getWindow().getDecorView();
        videoImmersive=value;
        if(value){
            videoSystemFlags=decor.getSystemUiVisibility();
            decor.setSystemUiVisibility(videoSystemFlags|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }else decor.setSystemUiVisibility(videoSystemFlags);
        updateImmersiveChrome();decor.requestApplyInsets();
    }
    private void exitVideoImmersive(){
        setVideoImmersive(false);
        if(web!=null&&localReaderPage())web.evaluateJavascript("document.getElementById('reader-video-panel')?.dispatchEvent(new Event('lisbook-exit-video-fullscreen'))",null);
    }
    private void route(String tab){
        exitVideoImmersive();setReaderImmersive(false);
        if(tab.equals("Discover")){startActivity(new Intent(this,DiscoverActivity.class));return;}
        if(tab.equals("Library")||tab.equals("Listen")){library(tab);return;}
        readerOpenedFromSource=false;
        selected=tab;if(tab.equals("Home"))renderRecent();home.setVisibility(tab.equals("Home")?View.VISIBLE:View.GONE);web.setVisibility(tab.equals("Home")?View.GONE:View.VISIBLE);
        if(tab.equals("Read"))loadLocalizedPage("https://"+HOST+"/reader.html");
        rebuildNav();
    }
    private void showWeb(String path){
        exitVideoImmersive();setReaderImmersive(false);
        readerOpenedFromSource=false;
        selected="library.html".equals(path)?"Library":"Read";
        home.setVisibility(View.GONE);
        web.setVisibility(View.VISIBLE);
        loadLocalizedPage("https://"+HOST+"/"+path);
        rebuildNav();
    }
    private void loadLocalizedPage(String url){
        WebSettings settings=web.getSettings();
        String current=settings.getUserAgentString();
        String next=current.replaceAll(" LisbookLocale/(fr|en)","")+" LisbookLocale/"+AppLanguage.locale(this);
        if(!current.equals(next))settings.setUserAgentString(next);
        web.loadUrl(url);
    }
    private void showSourceDocument(String path){
        showWeb(path);
        readerOpenedFromSource=true;
    }
    private boolean readerPage(){
        return web.getVisibility()==View.VISIBLE&&localReaderPage();
    }
    private boolean localReaderPage(){
        String url=web.getUrl();
        if(url==null)return false;
        Uri current=Uri.parse(url);
        return local(current)&&"/reader.html".equals(current.getPath());
    }
    private void returnFromSourceDocument(){
        if(readerOpenedFromSource){
            finish();
            return;
        }
        Uri current=Uri.parse(web.getUrl());
        if("home".equals(current.getQueryParameter("from"))&&ReadingState.webDocumentKey(current.getQueryParameter("saved"))){
            route("Home");
            return;
        }
        WebBackForwardList history=web.copyBackForwardList();
        WebHistoryItem item=history.getItemAtIndex(history.getCurrentIndex()-1);
        Uri previous=item==null?null:Uri.parse(item.getUrl());
        if(previous!=null&&local(previous)&&("/library.html".equals(previous.getPath())
            ||("/reader.html".equals(previous.getPath())&&previous.getQuery()==null))){
            web.goBack();
        }else route("Read");
    }
    private String tr(int id,Object... args){return AppLanguage.text(this,id,args);}
    private void rebuildNav(){LinearLayout previous=nav;nav=ui.nav(selected,this::route);ui.placeNav(shell,previous,nav);updateImmersiveChrome();}
    private View createHome(){
        ScrollView scroll=new ScrollView(this);
        homeScroll=scroll;
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout page=ui.column();
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=ui.column();
        ui.contentInsets(body,16,24);
        ui.content(scroll,body);
        pinHomeHeader(scroll);

        boolean landscape=ui.rail();
        contextPanel=null;
        featuredPanel=null;
        LinearLayout main=body;
        if(landscape&&MobileUi.contextPaneFor(ui.contentWidth())){
            LinearLayout panes=ui.row();
            panes.setGravity(Gravity.TOP);
            main=ui.column();
            panes.addView(main,new LinearLayout.LayoutParams(0,-2,1));
            contextPanel=ui.column();
            LinearLayout.LayoutParams side=new LinearLayout.LayoutParams(ui.dp(ui.contentWidth()>=900?270:220),-2);
            side.leftMargin=ui.dp(24);
            panes.addView(contextPanel,side);
            ui.add(body,panes,0);
        }

        recentPanel=ui.column();
        ui.add(main,recentPanel,0);
        if(!landscape){
            featuredPanel=ui.column();
            ui.pad(featuredPanel,16,16,16,16);
            ui.add(main,featuredPanel,24);
            addShortcuts(main,true);
        }
        ui.add(main,catalogueHeader(),24);
        shelfPanel=ui.column();
        ui.add(main,shelfPanel,8);
        if(landscape)addShortcuts(main,false);
        ui.gap(main,24);
        main.addView(ui.divider());
        ui.add(main,ui.actionRow("book",tr(R.string.l10n_android_home_explore_documents),"",()->startActivity(new Intent(this,EbookActivity.class))),8);
        ui.add(main,ui.actionRow("library",tr(R.string.l10n_android_home_web_library),"",()->showWeb("library.html")),0);
        renderRecent();
        renderShelf();
        return page;
    }
    private void pinHomeHeader(ScrollView scroll){
        LinearLayout header=ui.screenHeader(tr(R.string.l10n_navigation_home));
        if(!ui.rail()){
            View mark=ui.icon("brand",ui.ACCENT,24);
            mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams markLayout=new LinearLayout.LayoutParams(ui.dp(24),ui.dp(24));
            markLayout.setMarginEnd(ui.dp(MobileUi.SPACE_2));
            header.addView(mark,0,markLayout);
        }
        ui.action(header,ui.plainIconAction("audio",tr(R.string.l10n_android_home_open_audio),false,()->startActivity(new Intent(this,LibraryActivity.class)
            .putExtra("tab","Listen").putExtra("pick_audio",true))),8);
        ui.pinHeader(scroll,header);
    }
    private LinearLayout catalogueHeader(){
        LinearLayout header=ui.row();
        header.addView(ui.sectionTitle(tr(R.string.l10n_android_home_discover_books)),new LinearLayout.LayoutParams(0,-2,1));
        ui.action(header,ui.plainIconAction("chevron",tr(R.string.l10n_web_copy_explore_catalogue),false,()->route("Discover")),8);
        return header;
    }
    private void addShortcuts(LinearLayout parent,boolean documents){
        EditorialUi editorial=new EditorialUi(this,ui);
        LinearLayout row=ui.row();
        row.setGravity(Gravity.TOP);
        ui.weight(row,editorial.shortcut("folder",tr(R.string.l10n_android_home_folders),()->startActivity(new Intent(this,LibraryActivity.class)
            .putExtra("storage",true))),0);
        ui.weight(row,editorial.shortcut("download",tr(R.string.l10n_web_copy_offline),()->startActivity(new Intent(this,DownloadsActivity.class))),8);
        ui.weight(row,editorial.shortcut("heart",tr(R.string.l10n_navigation_favorites),()->startActivity(new Intent(this,LibraryActivity.class)
            .putExtra("favorites",true))),8);
        if(documents)ui.weight(row,editorial.shortcut("book",tr(R.string.l10n_web_copy_documents),()->route("Read")),8);
        ui.add(parent,row,16);
    }
    private void selectContext(org.json.JSONObject book){
        contextBook=book;renderContext();
    }
    private void renderContext(){
        if(contextPanel==null)return;contextPanel.removeAllViews();EditorialUi e=new EditorialUi(this,ui);
        org.json.JSONObject book=contextBook;boolean recent=false;
        if(book==null){for(org.json.JSONObject item:new ReadingState(this).recent()){if(DownloadStore.valid(item.optString("book_id"))){book=item;recent=true;break;}}}
        if(book==null){List<org.json.JSONObject> cached=new ReadingState(this).catalogue();if(!cached.isEmpty())book=cached.get(0);}
        if(book==null){
            ui.add(contextPanel,ui.emptyState("book",tr(R.string.l10n_android_home_book_details),tr(R.string.l10n_android_home_choose_book)),0);
            return;
        }
        final String id=book.optString(recent?"book_id":"id"),title=book.optString("title",tr(R.string.l10n_web_copy_audiobook)).split(" · ",2)[0],cover=book.optString("cover");
        if(!DownloadStore.valid(id))return;
        LinearLayout header=ui.row();header.setGravity(Gravity.TOP);header.addView(e.cover(title,"audio",id,cover,true),new LinearLayout.LayoutParams(ui.dp(58),ui.dp(78)));LinearLayout meta=ui.column();ui.pad(meta,8,0,0,0);TextView name=ui.heading(title,16);name.setMaxLines(3);name.setEllipsize(android.text.TextUtils.TruncateAt.END);meta.addView(name);String author=book.optString("author");if(!author.isEmpty())ui.add(meta,ui.text(author,12,ui.MUTED,false),5);ui.add(meta,ui.text(tr(R.string.l10n_web_copy_audiobook),11,ui.ACCENT,true),5);header.addView(meta,new LinearLayout.LayoutParams(0,-2,1));contextPanel.addView(header);
        ui.add(contextPanel,ui.button(tr(R.string.l10n_android_home_view_chapters),true,()->startActivity(new Intent(this,DiscoverActivity.class).putExtra("book_id",id))),12);
        ui.gap(contextPanel,16);
        contextPanel.addView(ui.divider());
        ui.add(contextPanel,ui.sectionTitle(tr(R.string.l10n_android_home_downloaded)),16);
        DownloadStore store=new DownloadStore(this);int shown=0;for(org.json.JSONObject item:store.list()){
            if(!id.equals(item.optString("book"))||!DownloadStore.valid(item.optString("number")))continue;
            String number=item.optString("number");if(!store.saved(id,number))continue;String chapter=item.optString("title");
            View chapterLink=ui.actionRow("play",number+" · "+chapter,"",()->{
                try{
                    startForegroundService(new Intent(this,AudioService.class).setAction(AudioService.OPEN)
                        .setData(store.uri(id,number)).putExtra("title",title+" · "+chapter)
                        .putExtra("book_id",id).putExtra("cover_url",cover).putExtra("offline_only",true));
                }catch(Exception ex){Toast.makeText(this,tr(R.string.l10n_web_catalogue_audio_unavailable),Toast.LENGTH_SHORT).show();}
            });
            chapterLink.setContentDescription(tr(R.string.l10n_android_home_listen_title,"title",chapter));
            ui.add(contextPanel,chapterLink,4);
            if(++shown>=5)break;
        }
        if(shown==0)ui.add(contextPanel,ui.text(tr(R.string.l10n_android_home_no_saved_chapters),12,ui.MUTED,false),8);
    }
    private void renderFeature(EditorialUi e,org.json.JSONObject featured){
        if(featuredPanel==null)return;
        featuredPanel.removeAllViews();
        featuredPanel.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x258fd14f),e.gradient(),ui.shape(android.graphics.Color.WHITE,18,0)));
        featuredPanel.setFocusable(true);
        LinearLayout feature=ui.row();
        LinearLayout copy=ui.column();
        feature.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
        if(featured==null){
            copy.addView(ui.heading(tr(R.string.l10n_web_copy_explore_catalogue),21));
            LinearLayout.LayoutParams icon=new LinearLayout.LayoutParams(ui.dp(56),ui.dp(56));
            icon.leftMargin=ui.dp(12);
            feature.addView(ui.tileIcon("discover",ui.ACCENT,56),icon);
            featuredPanel.setOnClickListener(v->route("Discover"));
        }else{
            String title=featured.optString("title");
            copy.addView(ui.text(tr(R.string.l10n_android_home_featured),12,ui.ACCENT,true));
            ui.add(copy,e.label(title,23),6);
            String author=featured.optString("author");
            if(!author.isEmpty())ui.add(copy,e.label(author,13),5);
            int size=Math.max(72,Math.min(112,ui.contentWidth()*3/10));
            FrameLayout cover=e.cover(title,"audio",featured.optString("id"),featured.optString("cover"),true);
            cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            cover.setElevation(ui.dp(4));
            LinearLayout.LayoutParams art=new LinearLayout.LayoutParams(ui.dp(size),ui.dp(size));
            art.leftMargin=ui.dp(12);
            feature.addView(cover,art);
            featuredPanel.setOnClickListener(v->startActivity(new Intent(this,DiscoverActivity.class).putExtra("book_id",featured.optString("id"))));
        }
        LinearLayout.LayoutParams indicator=new LinearLayout.LayoutParams(ui.dp(19),ui.dp(19));
        indicator.leftMargin=ui.dp(10);
        feature.addView(ui.icon("chevron",ui.ACCENT,19),indicator);
        featuredPanel.addView(feature);
    }
    private void renderShelf(){
        if(shelfPanel==null)return;
        EditorialUi e=new EditorialUi(this,ui);
        List<org.json.JSONObject> entries=new ReadingState(this).catalogue();
        shelfPanel.removeAllViews();
        renderFeature(e,entries.isEmpty()?null:entries.get(0));
        renderContext();
        if(entries.isEmpty()){
            ui.add(shelfPanel,ui.text(tr(R.string.l10n_android_home_catalogue_empty),13,ui.MUTED,false),6);
            return;
        }
        HorizontalScrollView carousel=new HorizontalScrollView(this);
        carousel.setHorizontalScrollBarEnabled(false);
        LinearLayout strip=ui.row();
        strip.setGravity(Gravity.TOP);
        carousel.addView(strip);
        int size=ui.dp(Math.max(112,Math.min(156,(ui.contentWidth()-32)*2/5)));
        for(org.json.JSONObject entry:entries){
            String id=entry.optString("id"),title=entry.optString("title"),author=entry.optString("author");
            LinearLayout tile=ui.column();
            tile.setBackground(ui.ripple(Color.TRANSPARENT,12,0));
            FrameLayout art=e.cover(title,"audio",id,entry.optString("cover"),true);
            art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            tile.addView(art,new LinearLayout.LayoutParams(-1,size));
            LinearLayout info=ui.column();
            ui.pad(info,2,8,2,8);
            info.addView(e.label(title,14));
            if(!author.isEmpty()){
                TextView subtitle=ui.text(author,12,ui.MUTED,false);
                subtitle.setMaxLines(1);
                subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
                ui.add(info,subtitle,4);
            }
            tile.addView(info);
            tile.setOnClickListener(v->{
                if(contextPanel!=null)selectContext(entry);
                else startActivity(new Intent(this,DiscoverActivity.class).putExtra("book_id",id));
            });
            tile.setFocusable(true);
            tile.setContentDescription(author.isEmpty()?title:title+", "+author);
            LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(size,-2);
            layout.rightMargin=ui.dp(12);
            strip.addView(tile,layout);
        }
        ui.add(shelfPanel,carousel,4);
    }
    private void loadShelf(){if(catalogueWorker.isShutdown()||catalogueRequested||getIntent().getBooleanExtra("ui_test_no_network",false)||!new ReadingState(this).catalogue().isEmpty())return;catalogueRequested=true;catalogueWorker.execute(()->{try{List<LibriVox.Book> books=LibriVox.available(LibriVox.catalogue("title","",0,null));new ReadingState(this).catalogue(books);runOnUiThread(()->{if(!isDestroyed())renderShelf();});}catch(Exception ignored){}});}
    private LinearLayout resumePanel(String title){
        LinearLayout panel=ui.column();
        panel.addView(ui.sectionTitle(title));
        return panel;
    }
    private void addResumeItem(LinearLayout panel,EditorialUi e,FrameLayout cover,String title,String detail,int progress,
                               String icon,Runnable resume){
        LinearLayout line=ui.row();
        cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        line.addView(cover,new LinearLayout.LayoutParams(ui.dp(56),ui.dp(56)));
        LinearLayout info=ui.column();
        ui.pad(info,12,0,8,0);
        info.addView(e.label(title,15));
        ui.add(info,ui.text(detail,12,ui.MUTED,false),5);
        e.progress(info,progress);
        line.addView(info,new LinearLayout.LayoutParams(0,-2,1));
        line.addView(ui.plainIconAction(icon,tr(R.string.l10n_android_home_resume_title,"title",title),true,resume));
        ui.add(panel,line,12);
    }
    private void renderRecent(){
        if(recentPanel==null)return;
        recentPanel.removeAllViews();
        EditorialUi e=new EditorialUi(this,ui);
        ReadingState history=new ReadingState(this);
        DownloadStore downloads=new DownloadStore(this);
        DocumentStore docs=new DocumentStore(this);
        LinearLayout listening=resumePanel(tr(R.string.l10n_home_continue_listening));
        boolean hasAudio=false;
        for(org.json.JSONObject item:history.recent()){
            Uri uri=Uri.parse(item.optString("uri"));
            String id=item.optString("book_id"),cover=item.optString("cover");
            if(DownloadStore.AUTHORITY.equals(uri.getAuthority())){
                List<String> path=uri.getPathSegments();
                if(path.size()!=2||!DownloadStore.valid(path.get(0))||!DownloadStore.valid(path.get(1))
                    ||!downloads.saved(path.get(0),path.get(1)))continue;
                id=path.get(0);
            }
            if(!"content".equals(uri.getScheme())&&!"https".equals(uri.getScheme()))continue;
            String title=item.optString("title",tr(R.string.l10n_web_copy_audiobook)),bookId=id;
            int pos=getSharedPreferences("audio-progress",MODE_PRIVATE).getInt(uri.toString(),0);
            String detail=pos>0?tr(R.string.l10n_web_copy_resume_at,"position",MobileUi.clock(pos)):tr(R.string.l10n_audio_play);
            addResumeItem(listening,e,e.cover(title,"audio",id,cover,false),title,detail,e.percent(uri.toString()),"play",()->{
                try{
                    startForegroundService(new Intent(this,AudioService.class).setAction(AudioService.OPEN).setData(uri)
                        .putExtra("title",title).putExtra("book_id",bookId).putExtra("chapter_number",item.optString("chapter_number"))
                        .putExtra("cover_url",cover));
                    startActivity(new Intent(this,PlayerActivity.class));
                }catch(Exception ex){Toast.makeText(this,tr(R.string.l10n_web_catalogue_audio_unavailable),Toast.LENGTH_SHORT).show();}
            });
            hasAudio=true;
            break;
        }
        LinearLayout reading=resumePanel(tr(R.string.l10n_home_continue_reading));
        boolean hasDoc=false;
        org.json.JSONObject webDocument=history.webDocument();
        if(webDocument!=null){
            String key=webDocument.optString("key"),title=webDocument.optString("name");
            String kind=title.toLowerCase(Locale.ROOT).endsWith(".pdf")?"pdf":"epub";
            FrameLayout cover=e.cover(title,kind,"","",false);
            addResumeItem(reading,e,cover,title,kind.toUpperCase(Locale.ROOT)+" · Hors ligne",-1,
                "book",()->showWeb("reader.html?saved="+Uri.encode(key)+"&from=home"));
            hasDoc=true;
        }
        for(String key:history.documents()){
            if(hasDoc)break;
            org.json.JSONObject item=docs.get(key);
            if(item==null){
                LibraryStore.Item linked=LinkedDocuments.find(this,key);
                if(linked==null)continue;
                String title=LinkedDocuments.title(linked.name);
                FrameLayout cover=e.cover(title,linked.kind,"","",false);
                LinkedDocuments.cover(this,cover,linked.uri,linked.kind);
                addResumeItem(reading,e,cover,title,linked.kind.toUpperCase(Locale.ROOT)+" · Fichier lié",-1,
                    "book",()->openLinked(this,linked));
            }else{
                String title=item.optString("title"),kind=item.optString("kind");
                FrameLayout cover=e.documentCover(title,kind,item.optString("item"),key,false);
                addResumeItem(reading,e,cover,title,kind.toUpperCase(Locale.ROOT)+" · Hors ligne",-1,
                    "book",()->EbookActivity.open(this,key));
            }
            hasDoc=true;
            break;
        }
        if(!hasDoc){
            View open=ui.actionRow("folder",tr(R.string.l10n_web_copy_open_file),"",()->route("Read"));
            if(hasAudio)ui.add(reading,open,8);
            else {ui.add(recentPanel,open,0);return;}
        }
        if(hasAudio&&ui.contentWidth()-(contextPanel==null?0:ui.contentWidth()>=900?282:232)>=700){
            LinearLayout row=ui.row();
            row.setGravity(Gravity.TOP);
            ui.weight(row,listening,0);
            ui.weight(row,reading,24);
            recentPanel.addView(row);
        }else{
            if(hasAudio){
                recentPanel.addView(listening);
                ui.gap(recentPanel,16);
                recentPanel.addView(ui.divider());
            }
            ui.add(recentPanel,reading,hasAudio?16:0);
        }
    }
    static void openLinked(Context c,LibraryStore.Item item){c.startActivity(new Intent(c,MainActivity.class).putExtra("linked_key",LinkedDocuments.key(item.uri)));}
    private static boolean local(Uri u){
        return "https".equals(u.getScheme())&&HOST.equals(u.getHost())&&u.getPort()==-1&&u.getUserInfo()==null;
    }
    private static String mime(String p){
        if(p.endsWith(".html"))return "text/html";
        if(p.endsWith(".js")||p.endsWith(".mjs"))return "application/javascript";
        if(p.endsWith(".css"))return "text/css";
        if(p.endsWith(".json"))return "application/json";
        if(p.endsWith(".webmanifest"))return "application/manifest+json";
        if(p.endsWith(".png"))return "image/png";
        return "text/plain";
    }
    private WebResourceResponse blocked(int code){
        return new WebResourceResponse("text/plain","UTF-8",code,code==404?"Not Found":"Forbidden",Collections.singletonMap("Cache-Control","no-store"),new ByteArrayInputStream(new byte[0]));
    }
    /** Never let a revoked SAF grant or a provider failure escape the local URL handler. */
    private WebResourceResponse localDocumentResponse(String path){
        String[] parts=path.split("/");
        boolean linked="linked-ebook".equals(parts[1]),metadata="metadata".equals(parts[3]);
        String key=parts[2];
        try{
            Map<String,String> headers=new HashMap<>();
            headers.put("Cache-Control","no-store");headers.put("X-Content-Type-Options","nosniff");
            headers.put("Referrer-Policy","no-referrer");
            if(linked){
                LibraryStore.Item item=LinkedDocuments.find(this,key);
                if(item==null)return blocked(404);
                if(metadata){
                    byte[] json=new org.json.JSONObject().put("title",LinkedDocuments.title(item.name)).put("fileName",item.name).put("kind",item.kind).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    headers.put("Content-Length",Integer.toString(json.length));
                    return new WebResourceResponse("application/json","UTF-8",200,"OK",headers,new ByteArrayInputStream(json));
                }
                return new WebResourceResponse(item.kind.equals("pdf")?"application/pdf":"application/epub+zip",null,200,"OK",headers,LinkedDocuments.open(this,item));
            }
            DocumentStore docs=new DocumentStore(this);org.json.JSONObject meta=docs.get(key);
            if(meta==null)return blocked(404);
            if(metadata){
                byte[] json=meta.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);headers.put("Content-Length",Integer.toString(json.length));
                return new WebResourceResponse("application/json","UTF-8",200,"OK",headers,new ByteArrayInputStream(json));
            }
            String kind=meta.optString("kind");File file=docs.file(key,kind);
            headers.put("Content-Length",Long.toString(file.length()));
            return new WebResourceResponse(kind.equals("pdf")?"application/pdf":"application/epub+zip",null,200,"OK",headers,new FileInputStream(file));
        }catch(SecurityException denied){return blocked(403);}
        catch(Exception unavailable){return blocked(404);}
    }
    @Override public void onCreate(Bundle state){
        // The manifest launch theme is only for Android's starting window.
        // Use the normal activity theme for the actual reader and release the
        // system splash as soon as Android reports that content is ready.
        super.onCreate(state);
        if(Build.VERSION.SDK_INT>=31)getSplashScreen().setOnExitAnimationListener(splash->splash.remove());
        ui=new MobileUi(this);
        web=new WebView(this);web.setBackgroundColor(ui.BG);
        shell=ui.mountPage(this);
        content=new FrameLayout(this);shell.addView(content,new LinearLayout.LayoutParams(-1,0,1));content.addView(web,new FrameLayout.LayoutParams(-1,-1));
        home=createHome();content.addView(home,new FrameLayout.LayoutParams(-1,-1));web.setVisibility(View.GONE);
        mini=ui.new MiniPlayer(this::control);shell.addView(mini);rebuildNav();
        WebView.setWebContentsDebuggingEnabled((getApplicationInfo().flags&ApplicationInfo.FLAG_DEBUGGABLE)!=0);
        WebSettings s=web.getSettings();
        s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setSupportMultipleWindows(false);s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setUserAgentString(s.getUserAgentString()+" LisbookAndroid/1.0 LisbookLocale/"+AppLanguage.locale(this));
        CookieManager.getInstance().setAcceptCookie(false);
        web.setWebViewClient(new WebViewClient(){
            @Override public void onPageFinished(WebView v,String url){if(url==null||!"/reader.html".equals(Uri.parse(url).getPath())){setVideoImmersive(false);setReaderImmersive(false);}if(url!=null&&local(Uri.parse(url)))syncReaderAppearance();}
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){
                if(!local(req.getUrl()))return true;
                String path=req.getUrl().getPath();
                if(path!=null&&path.startsWith("/reader-shell/")){
                    if(req.isForMainFrame()&&localReaderPage()
                        &&("/reader-shell/recent".equals(path)||"/reader-shell/forget".equals(path))){
                        ReadingState history=new ReadingState(MainActivity.this);
                        String key=req.getUrl().getQueryParameter("key");
                        if("/reader-shell/recent".equals(path))history.openedWebDocument(key,req.getUrl().getQueryParameter("name"));
                        else history.forgetWebDocument(key);
                        if("Home".equals(selected))renderRecent();
                    }else if(req.isForMainFrame()&&readerPage()){
                        if("/reader-shell/video-fullscreen/on".equals(path))setVideoImmersive(true);
                        else if("/reader-shell/video-fullscreen/off".equals(path))setVideoImmersive(false);
                        else if("/reader-shell/focus/on".equals(path))setReaderImmersive(true);
                        else if("/reader-shell/focus/off".equals(path))setReaderImmersive(false);
                        else if("/reader-shell/back".equals(path))returnFromSourceDocument();
                    }
                    return true;
                }
                if(req.isForMainFrame()&&("/online.html".equals(path)||"/explore.html".equals(path))){
                    route("Discover");
                    return true;
                }
                return false;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
                Uri uri=req.getUrl();
                if(!local(uri)||!"GET".equals(req.getMethod()))return blocked(403);
                String path=uri.getPath();
                if(path!=null&&path.matches("/(linked|saved)-ebook/[a-f0-9]{32}/(metadata|book)"))return localDocumentResponse(path);
                if(path==null||!path.startsWith("/"))return blocked(404);
                path=path.substring(1);if(path.isEmpty())path="index.html";
                if(!path.matches("[A-Za-z0-9_./-]+")||Arrays.stream(path.split("/",-1)).anyMatch(x->x.isEmpty()||x.equals(".")||x.equals("..")))return blocked(403);
                try{
                    InputStream content=getAssets().open("web/"+path);
                    Map<String,String> headers=new HashMap<>();headers.put("X-Content-Type-Options","nosniff");headers.put("Referrer-Policy","no-referrer");headers.put("Cache-Control","no-store");
                    return new WebResourceResponse(mime(path),path.endsWith(".png")?null:"UTF-8",200,"OK",headers,content);
                }catch(IOException e){return blocked(404);}
            }
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onPermissionRequest(PermissionRequest request){request.deny();}
            @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> callback,FileChooserParams params){
                if(pending!=null)pending.onReceiveValue(null);
                pending=callback;choosing=true;
                Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("*/*");
                intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","video/*","application/pdf","application/epub+zip","text/vtt","application/octet-stream"});
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,params.getMode()==FileChooserParams.MODE_OPEN_MULTIPLE);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try{startActivityForResult(intent,PICK);}catch(Exception e){pending=null;choosing=false;callback.onReceiveValue(null);}
                return true;
            }
        });
        if(state==null||web.restoreState(state)==null)loadLocalizedPage(START);
        String restoredTab=state==null?null:state.getString("tab");
        if("Read".equals(restoredTab)||"Library".equals(restoredTab)){selected=restoredTab;home.setVisibility(View.GONE);web.setVisibility(View.VISIBLE);rebuildNav();}
        handleIntent(getIntent());
        // Android 13+ dispatches predictive Back through this callback rather than relying on the legacy override.
        if(Build.VERSION.SDK_INT>=33){
            backCallback=this::handleBack;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,backCallback);
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=PICK)return;choosing=false;
        ValueCallback<Uri[]> callback=pending;pending=null;if(callback==null)return;
        List<Uri> uris=new ArrayList<>();
        if(result==RESULT_OK&&data!=null){
            if(data.getClipData()!=null){for(int i=0;i<data.getClipData().getItemCount();i++){Uri u=data.getClipData().getItemAt(i).getUri();if(u!=null&&"content".equals(u.getScheme()))uris.add(u);}}
            else if(data.getData()!=null&&"content".equals(data.getData().getScheme()))uris.add(data.getData());
        }
        callback.onReceiveValue(uris.isEmpty()?null:uris.toArray(new Uri[0]));
    }
    @Override protected void onStart(){super.onStart();IntentFilter f=new IntentFilter(AudioService.STATE);if(android.os.Build.VERSION.SDK_INT>=33)registerReceiver(updates,f,AudioService.STATE_PERMISSION,null,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(updates,f,AudioService.STATE_PERMISSION,null);AudioService.requestState(this);}
    @Override protected void onStop(){unregisterReceiver(updates);super.onStop();}
    private void handleIntent(Intent intent){if(intent!=null&&DocumentStore.key(intent.getStringExtra("linked_key"))){String key=intent.getStringExtra("linked_key");if(LinkedDocuments.find(this,key)!=null){new ReadingState(this).openedDocument(key);showSourceDocument("reader.html?linked="+key);}else Toast.makeText(this,tr(R.string.l10n_android_home_linked_unavailable),Toast.LENGTH_SHORT).show();return;}if(intent!=null&&DocumentStore.key(intent.getStringExtra("document_key"))&&new DocumentStore(this).get(intent.getStringExtra("document_key"))!=null){new ReadingState(this).openedDocument(intent.getStringExtra("document_key"));showSourceDocument("reader.html?localdoc="+intent.getStringExtra("document_key"));return;}if(intent!=null&&java.util.Arrays.asList("Home","Read","Library","Listen","Discover").contains(intent.getStringExtra("tab")))route(intent.getStringExtra("tab"));}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);handleIntent(intent);}
    @Override protected void onSaveInstanceState(Bundle state){state.putString("tab",selected);web.saveState(state);super.onSaveInstanceState(state);}
    @Override protected void onPause(){super.onPause();if(!choosing){web.evaluateJavascript("document.querySelectorAll('audio,video').forEach(m=>m.pause())",null);web.onPause();}}
    private void syncReaderAppearance(){
        if(web==null||web.getUrl()==null||!local(Uri.parse(web.getUrl())))return;
        String value=AppAppearance.isLight(this)?"light":"dark";
        web.evaluateJavascript("document.documentElement.classList.add('android-shell');if(window.LisbookAppearance)window.LisbookAppearance.setNativeTheme('"+value+"');",null);
    }
    @Override protected void onAppearanceChanged(){
        if(web==null||content==null)return;
        // Preserve the current WebView/document and the service-owned audio session.
        int previousScroll=homeScroll==null?0:homeScroll.getScrollY();
        boolean visible=home!=null&&home.getVisibility()==View.VISIBLE;
        content.removeView(web);
        ui=new MobileUi(this);
        web.setBackgroundColor(ui.BG);
        shell=ui.mountPage(this);
        content=new FrameLayout(this);
        shell.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        content.addView(web,new FrameLayout.LayoutParams(-1,-1));
        home=createHome();
        content.addView(home,new FrameLayout.LayoutParams(-1,-1));
        home.setVisibility(visible?View.VISIBLE:View.GONE);
        ScrollView restoredScroll=homeScroll;
        if(visible&&restoredScroll!=null)restoredScroll.post(()->restoredScroll.scrollTo(0,previousScroll));
        mini=ui.new MiniPlayer(this::control);shell.addView(mini);nav=null;rebuildNav();
        setReaderImmersive(readerImmersive);
        AudioService.requestState(this);
        syncReaderAppearance();
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        if(refreshAppearance())return;
        if(content!=null&&home!=null){
            boolean visible=home.getVisibility()==View.VISIBLE;
            int previousScroll=homeScroll==null?0:homeScroll.getScrollY();
            content.removeView(home);
            home=createHome();
            content.addView(home,new FrameLayout.LayoutParams(-1,-1));
            home.setVisibility(visible?View.VISIBLE:View.GONE);
            ScrollView restoredScroll=homeScroll;
            if(visible&&restoredScroll!=null)restoredScroll.post(()->restoredScroll.scrollTo(0,previousScroll));
            rebuildNav();
        }
    }
    @Override protected void onResume(){super.onResume();if(web!=null)web.onResume();renderRecent();renderShelf();loadShelf();}
    @Override public void onBackPressed(){handleBack();}
    private void handleBack(){
        if(videoImmersive){exitVideoImmersive();return;}
        if(readerImmersive){
            setReaderImmersive(false);
            web.evaluateJavascript("if(document.body.classList.contains('reader-focus'))document.getElementById('reader-focus').click()",null);
            return;
        }
        if(readerPage()){
            web.evaluateJavascript("(function(){const exit=document.getElementById('reader-exit');if(!exit||!document.body.classList.contains('reading-mode'))return false;exit.click();return true;})()",handled->{
                if(isFinishing()||isDestroyed()||!readerPage()||"true".equals(handled))return;
                if(readerOpenedFromSource)finish();
                else if("Library".equals(selected)&&web.canGoBack())web.goBack();
                else route("Home");
            });
            return;
        }
        if(readerOpenedFromSource)finish();
        else if(!"Home".equals(selected))route("Home");
        else super.onBackPressed();
    }
    @Override protected void onDestroy(){
        setVideoImmersive(false);
        if(Build.VERSION.SDK_INT>=33&&backCallback!=null){getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);backCallback=null;}
        if(pending!=null)pending.onReceiveValue(null);catalogueWorker.shutdownNow();web.destroy();super.onDestroy();
    }
}
