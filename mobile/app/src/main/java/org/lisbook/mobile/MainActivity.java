package org.lisbook.mobile;

import android.app.Activity;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.*;
import android.view.View;
import android.view.Gravity;
import android.widget.*;
import java.io.*;
import java.util.*;

public final class MainActivity extends Activity {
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
    private View home;private LinearLayout recentPanel,shelfPanel,heroArt,contextPanel;private org.json.JSONObject contextBook;private final java.util.concurrent.ExecutorService catalogueWorker=java.util.concurrent.Executors.newSingleThreadExecutor();private boolean catalogueRequested=false;
    private String selected="Home";private boolean readerImmersive=false;
    private final BroadcastReceiver updates=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){mini.update(i);}};
    private void control(String action){try{startService(new Intent(this,AudioService.class).setAction(action));}catch(Exception ignored){}}
    private void library(String tab){startActivity(new Intent(this,LibraryActivity.class).putExtra("tab",tab));}
    private void setReaderImmersive(boolean value){readerImmersive=value;if(nav!=null)nav.setVisibility(value?View.GONE:View.VISIBLE);if(mini!=null)mini.suppress(value);}
    private void route(String tab){
        setReaderImmersive(false);
        if(tab.equals("Discover")){startActivity(new Intent(this,DiscoverActivity.class));return;}
        if(tab.equals("Library")||tab.equals("Listen")){library(tab);return;}
        selected=tab;if(tab.equals("Home"))renderRecent();home.setVisibility(tab.equals("Home")?View.VISIBLE:View.GONE);web.setVisibility(tab.equals("Home")?View.GONE:View.VISIBLE);
        if(tab.equals("Read"))web.loadUrl("https://"+HOST+"/reader.html");
        rebuildNav();
    }
    private void showWeb(String path){setReaderImmersive(false);selected="Read";home.setVisibility(View.GONE);web.setVisibility(View.VISIBLE);web.loadUrl("https://"+HOST+"/"+path);rebuildNav();}
    private void rebuildNav(){LinearLayout previous=nav;nav=ui.nav(selected,this::route);ui.placeNav(shell,previous,nav);nav.setVisibility(readerImmersive?View.GONE:View.VISIBLE);}
    private View createHome(){
        EditorialUi e=new EditorialUi(this,ui);ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);LinearLayout page=ui.column();page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));LinearLayout body=ui.column();ui.pad(body,ui.rail()?24:16,16,ui.rail()?24:16,24);ui.content(scroll,body);
        contextPanel=null;heroArt=null;if(ui.rail())return createLandscapeHome(page,scroll,body,e);
        LinearLayout brand=e.brand();brand.addView(ui.iconAction("search","Rechercher",false,()->route("Discover")));final FrameLayout menu=ui.iconAction("more","Menu",false,()->{});menu.setOnClickListener(v->e.menu(menu,new String[]{"Ouvrir un audio","Gérer les dossiers","Bibliothèque web","Paramètres"},i->{if(i==0)startActivity(new Intent(this,LibraryActivity.class).putExtra("tab","Listen").putExtra("pick_audio",true));else if(i==1)startActivity(new Intent(this,LibraryActivity.class).putExtra("storage",true));else if(i==2)showWeb("library.html");else startActivity(new Intent(this,SettingsActivity.class));}));ui.action(brand,menu,8);ui.pinHeader(scroll,brand);
        LinearLayout hero=ui.row();hero.setGravity(Gravity.CENTER_VERTICAL);hero.setBackground(e.gradient());ui.pad(hero,12,16,10,16);LinearLayout copy=ui.column();copy.addView(ui.text("VOTRE ESPACE DE LECTURE",10,MobileUi.ACCENT,true));TextView headline=ui.heading("Lire, écouter\net apprendre.",27);android.text.SpannableString sp=new android.text.SpannableString(headline.getText());int at=sp.toString().indexOf("apprendre.");sp.setSpan(new android.text.style.ForegroundColorSpan(MobileUi.ACCENT),at,sp.length(),0);headline.setText(sp);ui.add(copy,headline,8);ui.add(copy,ui.text("Livres audio, ebooks et documents, où que vous soyez.",12,MobileUi.MUTED,false),8);ui.boundedAction(copy,ui.button("Explorer le catalogue",true,()->route("Discover")),12);hero.addView(copy,new LinearLayout.LayoutParams(0,-2,3));
        heroArt=ui.row();heroArt.setGravity(Gravity.CENTER);hero.addView(heroArt,ui.wide()?new LinearLayout.LayoutParams(ui.dp(230),ui.dp(184)):new LinearLayout.LayoutParams(0,ui.dp(148),2));ui.add(body,hero,12);
        recentPanel=ui.column();ui.add(body,recentPanel,14);
        LinearLayout shortcuts=ui.row();ui.weight(shortcuts,e.shortcut("folder","Dossiers",()->startActivity(new Intent(this,LibraryActivity.class).putExtra("storage",true))),0);ui.weight(shortcuts,e.shortcut("download","Hors ligne",()->startActivity(new Intent(this,DownloadsActivity.class))),8);ui.weight(shortcuts,e.shortcut("heart","Favoris",()->startActivity(new Intent(this,LibraryActivity.class).putExtra("favorites",true))),8);ui.weight(shortcuts,e.shortcut("book","Documents",()->route("Read")),8);ui.add(body,shortcuts,14);
        LinearLayout section=ui.row();section.addView(ui.heading("Découvrir des livres",20),new LinearLayout.LayoutParams(0,-2,1));TextView all=ui.text("Voir tout  ›",13,MobileUi.ACCENT,true);all.setGravity(Gravity.CENTER);all.setMinimumHeight(ui.dp(48));all.setOnClickListener(v->route("Discover"));section.addView(all);ui.add(body,section,16);
        shelfPanel=ui.column();ui.add(body,shelfPanel,2);ui.add(body,ui.button("Explorer les ebooks · PDF / EPUB",false,()->startActivity(new Intent(this,EbookActivity.class))),14);ui.add(body,ui.text("ANDROID "+BuildConfig.VERSION_NAME+" · "+BuildConfig.REVISION,10,MobileUi.MUTED,false),18);
        renderRecent();renderShelf();return page;
    }
    /** Desktop-inspired home: useful information, no promotional hero on tablets. */
    private View createLandscapeHome(LinearLayout page,ScrollView scroll,LinearLayout body,EditorialUi e){
        LinearLayout toolbar=ui.row();
        LinearLayout search=ui.row();search.setBackground(ui.ripple(MobileUi.ELEVATED,12,MobileUi.LINE));ui.pad(search,12,0,8,0);search.setMinimumHeight(ui.dp(48));search.addView(ui.icon("search",MobileUi.MUTED,20));TextView prompt=ui.text("Rechercher un livre ou un auteur",13,MobileUi.MUTED,false);prompt.setSingleLine(true);prompt.setEllipsize(android.text.TextUtils.TruncateAt.END);ui.pad(prompt,8,0,0,0);search.addView(prompt,new LinearLayout.LayoutParams(0,-2,1));search.setFocusable(true);search.setContentDescription("Rechercher un livre ou un auteur");search.setOnClickListener(v->route("Discover"));toolbar.addView(search,new LinearLayout.LayoutParams(0,ui.dp(48),1));
        ui.action(toolbar,ui.iconAction("settings","Paramètres",false,()->startActivity(new Intent(this,SettingsActivity.class))),8);
        ui.pinHeader(scroll,toolbar);ui.add(body,ui.heading("Accueil",26),0);ui.add(body,ui.text("Vos lectures et vos écoutes, au même endroit.",13,MobileUi.MUTED,false),4);
        LinearLayout panes=ui.row();panes.setGravity(Gravity.TOP);LinearLayout main=ui.column();panes.addView(main,new LinearLayout.LayoutParams(0,-2,1));
        if(MobileUi.contextPaneFor(ui.contentWidth())){
            contextPanel=ui.column();contextPanel.setBackground(ui.shape(MobileUi.SURFACE,14,MobileUi.LINE));ui.pad(contextPanel,12,12,12,12);
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(ui.dp(ui.contentWidth()>=900?270:220),-2);cp.leftMargin=ui.dp(12);panes.addView(contextPanel,cp);
        }
        ui.add(main,ui.heading("Reprendre",18),0);recentPanel=ui.column();ui.add(main,recentPanel,8);
        LinearLayout section=ui.row();section.addView(ui.heading("Découvrir",18),new LinearLayout.LayoutParams(0,-2,1));TextView all=ui.text("Voir tout ›",13,MobileUi.ACCENT,true);all.setGravity(Gravity.CENTER);all.setMinimumHeight(ui.dp(48));all.setFocusable(true);all.setOnClickListener(v->route("Discover"));section.addView(all);ui.add(main,section,8);shelfPanel=ui.column();main.addView(shelfPanel);
        LinearLayout shortcuts=ui.row();ui.weight(shortcuts,e.shortcut("folder","Dossiers",()->startActivity(new Intent(this,LibraryActivity.class).putExtra("storage",true))),0);ui.weight(shortcuts,e.shortcut("download","Hors ligne",()->startActivity(new Intent(this,DownloadsActivity.class))),8);ui.weight(shortcuts,e.shortcut("heart","Favoris",()->startActivity(new Intent(this,LibraryActivity.class).putExtra("favorites",true))),8);ui.add(main,shortcuts,12);ui.add(main,ui.button("Explorer les PDF et EPUB",false,()->startActivity(new Intent(this,EbookActivity.class))),8);
        ui.add(body,panes,16);renderRecent();renderShelf();return page;
    }
    private void selectContext(org.json.JSONObject book){
        contextBook=book;renderContext();
    }
    private void renderContext(){
        if(contextPanel==null)return;contextPanel.removeAllViews();EditorialUi e=new EditorialUi(this,ui);
        org.json.JSONObject book=contextBook;boolean recent=false;
        if(book==null){for(org.json.JSONObject item:new ReadingState(this).recent()){if(DownloadStore.valid(item.optString("book_id"))){book=item;recent=true;break;}}}
        if(book==null){List<org.json.JSONObject> cached=new ReadingState(this).catalogue();if(!cached.isEmpty())book=cached.get(0);}
        if(book==null){ui.add(contextPanel,ui.heading("Détails du livre",17),0);ui.add(contextPanel,ui.text("Sélectionnez un livre pour consulter ses chapitres.",13,MobileUi.MUTED,false),8);return;}
        final String id=book.optString(recent?"book_id":"id"),title=book.optString("title","Livre audio").split(" · ",2)[0],cover=book.optString("cover");
        if(!DownloadStore.valid(id))return;
        LinearLayout header=ui.row();header.setGravity(Gravity.TOP);header.addView(e.cover(title,"audio",id,cover,true),new LinearLayout.LayoutParams(ui.dp(58),ui.dp(78)));LinearLayout meta=ui.column();ui.pad(meta,8,0,0,0);TextView name=ui.heading(title,16);name.setMaxLines(3);name.setEllipsize(android.text.TextUtils.TruncateAt.END);meta.addView(name);String author=book.optString("author");if(!author.isEmpty())ui.add(meta,ui.text(author,12,MobileUi.MUTED,false),5);ui.add(meta,ui.text("Livre audio",11,MobileUi.ACCENT,true),5);header.addView(meta,new LinearLayout.LayoutParams(0,-2,1));contextPanel.addView(header);
        ui.add(contextPanel,ui.button("Voir les chapitres",true,()->startActivity(new Intent(this,DiscoverActivity.class).putExtra("book_id",id))),12);
        ui.add(contextPanel,ui.heading("Chapitres téléchargés",14),14);
        DownloadStore store=new DownloadStore(this);int shown=0;for(org.json.JSONObject item:store.list()){
            if(!id.equals(item.optString("book"))||!DownloadStore.valid(item.optString("number")))continue;
            String number=item.optString("number");if(!store.saved(id,number))continue;String chapter=item.optString("title");
            LinearLayout line=ui.row();line.setMinimumHeight(ui.dp(48));line.addView(ui.icon("play",MobileUi.ACCENT,18));TextView text=ui.text(number+" · "+chapter,12,MobileUi.INK,false);text.setMaxLines(2);text.setEllipsize(android.text.TextUtils.TruncateAt.END);ui.pad(text,8,0,0,0);line.addView(text,new LinearLayout.LayoutParams(0,-2,1));line.setFocusable(true);line.setContentDescription("Écouter "+chapter);line.setBackground(ui.ripple(MobileUi.ELEVATED,8,0));line.setOnClickListener(v->{try{startForegroundService(new Intent(this,AudioService.class).setAction(AudioService.OPEN).setData(store.uri(id,number)).putExtra("title",title+" · "+chapter).putExtra("book_id",id).putExtra("cover_url",cover));}catch(Exception ex){Toast.makeText(this,"Audio indisponible",Toast.LENGTH_SHORT).show();}});ui.add(contextPanel,line,6);if(++shown>=5)break;
        }
        if(shown==0)ui.add(contextPanel,ui.text("Aucun chapitre enregistré sur cet appareil.",12,MobileUi.MUTED,false),8);
    }
    private void renderShelf(){
        if(shelfPanel==null)return;EditorialUi e=new EditorialUi(this,ui);List<org.json.JSONObject> entries=new ReadingState(this).catalogue();shelfPanel.removeAllViews();if(heroArt!=null)heroArt.removeAllViews();renderContext();
        if(entries.isEmpty()){if(heroArt!=null)heroArt.addView(ui.tileIcon("library",MobileUi.ACCENT,80));ui.add(shelfPanel,ui.text("Explorez le catalogue pour retrouver les livres ici.",13,MobileUi.MUTED,false),6);return;}
        if(heroArt!=null)for(int i=0;i<Math.min(2,entries.size());i++){org.json.JSONObject o=entries.get(i);FrameLayout art=e.cover(o.optString("title"),"audio",o.optString("id"),o.optString("cover"),true);LinearLayout.LayoutParams lp=ui.wide()?new LinearLayout.LayoutParams(ui.dp(i==0?110:98),ui.dp(i==0?150:132)):new LinearLayout.LayoutParams(0,ui.dp(i==0?132:104),1);if(i>0)lp.leftMargin=-ui.dp(13);heroArt.addView(art,lp);art.setRotation(i==0?-5:5);}
        HorizontalScrollView carousel=new HorizontalScrollView(this);carousel.setHorizontalScrollBarEnabled(false);LinearLayout strip=ui.row();strip.setGravity(Gravity.TOP);carousel.addView(strip);for(org.json.JSONObject o:entries){String id=o.optString("id"),title=o.optString("title");LinearLayout tile=ui.column();FrameLayout art=e.cover(title,"audio",id,o.optString("cover"),true);tile.addView(art,new LinearLayout.LayoutParams(-1,ui.dp(104)));ui.add(tile,e.label(title,13),7);tile.setOnClickListener(v->{if(contextPanel!=null)selectContext(o);else startActivity(new Intent(this,DiscoverActivity.class).putExtra("book_id",id));});tile.setFocusable(true);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(ui.dp(104),-2);lp.rightMargin=ui.dp(10);strip.addView(tile,lp);}ui.add(shelfPanel,carousel,4);
    }
    private void loadShelf(){if(catalogueWorker.isShutdown()||catalogueRequested||getIntent().getBooleanExtra("ui_test_no_network",false)||!new ReadingState(this).catalogue().isEmpty())return;catalogueRequested=true;catalogueWorker.execute(()->{try{List<LibriVox.Book> books=LibriVox.available(LibriVox.catalogue("title","",0,null));new ReadingState(this).catalogue(books);runOnUiThread(()->{if(!isDestroyed())renderShelf();});}catch(Exception ignored){}});}
    private void renderRecent(){
        if(recentPanel==null)return;recentPanel.removeAllViews();EditorialUi e=new EditorialUi(this,ui);ReadingState history=new ReadingState(this);DownloadStore downloads=new DownloadStore(this);DocumentStore docs=new DocumentStore(this);
        LinearLayout listening=ui.column();listening.setBackground(ui.shape(MobileUi.SURFACE,16,MobileUi.LINE));ui.pad(listening,12,12,12,12);LinearLayout label=ui.row();label.addView(ui.icon("audio",MobileUi.ACCENT,20));TextView h=ui.heading("Continuer l’écoute",16);ui.pad(h,8,0,0,0);label.addView(h);listening.addView(label);
        boolean hasAudio=false;for(org.json.JSONObject item:history.recent()){Uri uri=Uri.parse(item.optString("uri"));String id=item.optString("book_id"),cover=item.optString("cover");if(DownloadStore.AUTHORITY.equals(uri.getAuthority())){List<String> p=uri.getPathSegments();if(p.size()!=2||!DownloadStore.valid(p.get(0))||!DownloadStore.valid(p.get(1))||!downloads.saved(p.get(0),p.get(1)))continue;id=p.get(0);}if(!"content".equals(uri.getScheme())&&!"https".equals(uri.getScheme()))continue;String title=item.optString("title","Livre audio");final String recentId=id,recentCover=cover;LinearLayout line=ui.row();line.addView(e.cover(title,"audio",id,cover,false),new LinearLayout.LayoutParams(ui.dp(56),ui.dp(72)));LinearLayout info=ui.column();ui.pad(info,10,0,5,0);info.addView(e.label(title,14));int pos=getSharedPreferences("audio-progress",MODE_PRIVATE).getInt(uri.toString(),0);e.progress(info,e.percent(uri.toString()));ui.add(info,ui.text(pos>0?"Reprendre à "+MobileUi.clock(pos):"Écouter",11,MobileUi.MUTED,false),5);line.addView(info,new LinearLayout.LayoutParams(0,-2,1));line.addView(ui.iconAction("play","Reprendre "+title,true,()->{try{startForegroundService(new Intent(this,AudioService.class).setAction(AudioService.OPEN).setData(uri).putExtra("title",title).putExtra("book_id",recentId).putExtra("chapter_number",item.optString("chapter_number")).putExtra("cover_url",recentCover));startActivity(new Intent(this,PlayerActivity.class));}catch(Exception ex){Toast.makeText(this,"Audio indisponible",Toast.LENGTH_SHORT).show();}}));ui.add(listening,line,10);hasAudio=true;break;}
        if(!hasAudio){ui.add(listening,ui.text("Aucune écoute récente.",12,MobileUi.MUTED,false),12);ui.add(listening,ui.button("Trouver un livre audio",false,()->route("Discover")),6);}
        LinearLayout reading=ui.column();reading.setBackground(ui.shape(MobileUi.SURFACE,16,MobileUi.LINE));ui.pad(reading,12,12,12,12);LinearLayout rl=ui.row();rl.addView(ui.icon("book",MobileUi.ACCENT,20));TextView rh=ui.heading("Continuer la lecture",16);ui.pad(rh,8,0,0,0);rl.addView(rh);reading.addView(rl);boolean hasDoc=false;for(String key:history.documents()){org.json.JSONObject o=docs.get(key);if(o==null){LibraryStore.Item linked=LinkedDocuments.find(this,key);if(linked==null)continue;String title=LinkedDocuments.title(linked.name);LinearLayout line=ui.row();FrameLayout thumb=e.cover(title,linked.kind,"","",false);LinkedDocuments.cover(this,thumb,linked.uri,linked.kind);line.addView(thumb,new LinearLayout.LayoutParams(ui.dp(56),ui.dp(72)));LinearLayout info=ui.column();ui.pad(info,10,0,6,0);info.addView(e.label(title,14));ui.add(info,ui.text(linked.kind.toUpperCase(Locale.ROOT)+" · Fichier lié",11,MobileUi.MUTED,false),4);line.addView(info,new LinearLayout.LayoutParams(0,-2,1));line.addView(ui.iconAction("book","Reprendre "+title,true,()->openLinked(this,linked)));ui.add(reading,line,10);hasDoc=true;break;}String title=o.optString("title");LinearLayout line=ui.row();line.addView(e.documentCover(title,o.optString("kind"),o.optString("item"),key,false),new LinearLayout.LayoutParams(ui.dp(56),ui.dp(72)));LinearLayout info=ui.column();ui.pad(info,10,0,6,0);info.addView(e.label(title,14));ui.add(info,ui.text(o.optString("kind").toUpperCase(Locale.ROOT)+" · Hors ligne",11,MobileUi.MUTED,false),6);line.addView(info,new LinearLayout.LayoutParams(0,-2,1));line.addView(ui.iconAction("book","Reprendre "+title,true,()->EbookActivity.open(this,key)));ui.add(reading,line,10);hasDoc=true;break;}
        if(!hasDoc){ui.add(reading,ui.text("Aucune lecture récente.",12,MobileUi.MUTED,false),12);ui.add(reading,ui.button("Ouvrir",false,()->route("Read")),6);}
        if(ui.contentWidth()-(contextPanel==null?0:ui.contentWidth()>=900?282:232)>=700){LinearLayout row=ui.row();row.setGravity(Gravity.TOP);ui.weight(row,listening,0);ui.weight(row,reading,12);recentPanel.addView(row);}else{recentPanel.addView(listening);ui.add(recentPanel,reading,8);}
    }
    static void openLinked(Context c,LibraryStore.Item item){c.startActivity(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("linked_key",LinkedDocuments.key(item.uri)));}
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
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(16,21,19));getWindow().setNavigationBarColor(Color.rgb(16,21,19));
        web=new WebView(this);web.setBackgroundColor(Color.rgb(16,21,19));
        ui=new MobileUi(this);shell=ui.column();shell.setBackgroundColor(MobileUi.BG);ui.mountShell(this,shell);
        content=new FrameLayout(this);shell.addView(content,new LinearLayout.LayoutParams(-1,0,1));content.addView(web,new FrameLayout.LayoutParams(-1,-1));
        home=createHome();content.addView(home,new FrameLayout.LayoutParams(-1,-1));web.setVisibility(View.GONE);
        mini=ui.new MiniPlayer(this::control);shell.addView(mini);rebuildNav();ui.systemInsets(shell);
        WebView.setWebContentsDebuggingEnabled((getApplicationInfo().flags&ApplicationInfo.FLAG_DEBUGGABLE)!=0);
        WebSettings s=web.getSettings();
        s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setSupportMultipleWindows(false);s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setUserAgentString(s.getUserAgentString()+" LisbookAndroid/1.0");
        CookieManager.getInstance().setAcceptCookie(false);
        web.setWebViewClient(new WebViewClient(){
            @Override public void onPageFinished(WebView v,String url){if(url==null||!"/reader.html".equals(Uri.parse(url).getPath()))setReaderImmersive(false);if(url!=null&&local(Uri.parse(url)))v.evaluateJavascript("document.documentElement.classList.add(\'android-shell\')",null);}
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){if(!local(req.getUrl()))return true;String path=req.getUrl().getPath();if(path!=null&&path.startsWith("/reader-shell/")){if(req.isForMainFrame()&&web.getVisibility()==View.VISIBLE&&"Read".equals(selected)&&v.getUrl()!=null&&local(Uri.parse(v.getUrl()))&&"/reader.html".equals(Uri.parse(v.getUrl()).getPath())){if("/reader-shell/focus/on".equals(path))setReaderImmersive(true);else if("/reader-shell/focus/off".equals(path))setReaderImmersive(false);}return true;}if(req.isForMainFrame()&&("/online.html".equals(req.getUrl().getPath())||"/explore.html".equals(req.getUrl().getPath()))){route("Discover");return true;}return false;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
                Uri uri=req.getUrl();
                if(!local(uri)||!"GET".equals(req.getMethod()))return blocked(403);
                String path=uri.getPath();
                if(path!=null&&path.matches("/linked-ebook/[a-f0-9]{32}/(metadata|book)")){String[] parts=path.split("/");LibraryStore.Item item=LinkedDocuments.find(MainActivity.this,parts[2]);if(item==null)return blocked(404);try{Map<String,String> headers=new HashMap<>();headers.put("Cache-Control","no-store");headers.put("X-Content-Type-Options","nosniff");if(parts[3].equals("metadata"))return new WebResourceResponse("application/json","UTF-8",200,"OK",headers,new ByteArrayInputStream(new org.json.JSONObject().put("title",LinkedDocuments.title(item.name)).put("kind",item.kind).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));return new WebResourceResponse(item.kind.equals("pdf")?"application/pdf":"application/epub+zip",null,200,"OK",headers,LinkedDocuments.open(MainActivity.this,item));}catch(Exception e){return blocked(404);}}
                if(path!=null&&path.matches("/saved-ebook/[a-f0-9]{32}/(metadata|book)")){
                    String[] parts=path.split("/");DocumentStore docs=new DocumentStore(MainActivity.this);org.json.JSONObject meta=docs.get(parts[2]);if(meta==null)return blocked(404);
                    try{Map<String,String> headers=new HashMap<>();headers.put("Cache-Control","no-store");headers.put("X-Content-Type-Options","nosniff");
                        if(parts[3].equals("metadata"))return new WebResourceResponse("application/json","UTF-8",200,"OK",headers,new ByteArrayInputStream(meta.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                        String kind=meta.optString("kind");return new WebResourceResponse(kind.equals("pdf")?"application/pdf":"application/epub+zip",null,200,"OK",headers,new FileInputStream(docs.file(parts[2],kind)));
                    }catch(IOException e){return blocked(404);}
                }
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
                intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","video/*","application/pdf","application/epub+zip","application/octet-stream"});
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,params.getMode()==FileChooserParams.MODE_OPEN_MULTIPLE);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try{startActivityForResult(intent,PICK);}catch(Exception e){pending=null;choosing=false;callback.onReceiveValue(null);}
                return true;
            }
        });
        if(state==null||web.restoreState(state)==null)web.loadUrl(START);
        if(state!=null&&"Read".equals(state.getString("tab"))){selected="Read";home.setVisibility(View.GONE);web.setVisibility(View.VISIBLE);rebuildNav();}
        handleIntent(getIntent());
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
    private void handleIntent(Intent intent){if(intent!=null&&DocumentStore.key(intent.getStringExtra("linked_key"))){String key=intent.getStringExtra("linked_key");if(LinkedDocuments.find(this,key)!=null){new ReadingState(this).openedDocument(key);showWeb("reader.html?linked="+key);}else Toast.makeText(this,"Document lié indisponible",Toast.LENGTH_SHORT).show();return;}if(intent!=null&&DocumentStore.key(intent.getStringExtra("document_key"))&&new DocumentStore(this).get(intent.getStringExtra("document_key"))!=null){new ReadingState(this).openedDocument(intent.getStringExtra("document_key"));showWeb("reader.html?localdoc="+intent.getStringExtra("document_key"));return;}if(intent!=null&&java.util.Arrays.asList("Home","Read","Library","Listen","Discover").contains(intent.getStringExtra("tab")))route(intent.getStringExtra("tab"));}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);handleIntent(intent);}
    @Override protected void onSaveInstanceState(Bundle state){state.putString("tab",selected);web.saveState(state);super.onSaveInstanceState(state);}
    @Override protected void onPause(){super.onPause();if(!choosing){web.evaluateJavascript("document.querySelectorAll('audio,video').forEach(m=>m.pause())",null);web.onPause();}}
    @Override public void onConfigurationChanged(android.content.res.Configuration config){super.onConfigurationChanged(config);if(content!=null&&home!=null){boolean visible=home.getVisibility()==View.VISIBLE;content.removeView(home);home=createHome();content.addView(home,new FrameLayout.LayoutParams(-1,-1));home.setVisibility(visible?View.VISIBLE:View.GONE);rebuildNav();}}
    @Override protected void onResume(){super.onResume();if(web!=null)web.onResume();renderRecent();renderShelf();loadShelf();}
    @Override public void onBackPressed(){if(readerImmersive){setReaderImmersive(false);web.evaluateJavascript("if(document.body.classList.contains('reader-focus'))document.getElementById('reader-focus').click()",null);return;}if(!"Home".equals(selected)){if(web.canGoBack()&&web.getUrl()!=null&&!web.getUrl().endsWith("/reader.html"))web.goBack();else route("Home");}else super.onBackPressed();}
    @Override protected void onDestroy(){if(pending!=null)pending.onReceiveValue(null);catalogueWorker.shutdownNow();web.destroy();super.onDestroy();}
}
