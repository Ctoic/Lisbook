package org.lisbook.mobile;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

public final class DiscoverActivity extends Activity{
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancel=new AtomicBoolean();
    private MobileUi ui;private DownloadStore store;private LinearLayout catalogueHeader,catalogueBody,detailPage;private int catalogueScrollY;private LinearLayout results, searchPanel, pager, filters;private ScrollView scroll;private boolean detailMode=false;private int chapterPage=0;private TextView status;private ProgressBar loading;private EditText search;private MobileUi.Choice field,language;private Button go,next,previous,stop;
    private int offset=0;private boolean hasNext=false;private boolean busy=false,savedMode=false;private volatile boolean destroyed=false;private boolean downloading=false;private String lastQuery="",lastField="title";private List<LibriVox.Book> books=new ArrayList<>();
    private final BroadcastReceiver updates=new BroadcastReceiver(){public void onReceive(Context c,Intent i){mini.update(i);}};
    private MobileUi.MiniPlayer mini;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);ui=new MobileUi(this);store=new DownloadStore(this);
        LinearLayout shell=ui.column();shell.setBackgroundColor(MobileUi.BG);ui.mountShell(this,shell);ui.systemInsets(shell);
        scroll=new ScrollView(this);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));LinearLayout body=ui.column();ui.pad(body,ui.rail()?24:16,16,ui.rail()?24:16,24);ui.content(scroll,body);catalogueBody=body;
        EditorialUi visual=new EditorialUi(this,ui);LinearLayout brand=visual.brand();brand.addView(ui.iconAction("download","Téléchargements",false,()->startActivity(new Intent(this,DownloadsActivity.class))));ui.action(brand,ui.iconAction("more","Paramètres",false,()->startActivity(new Intent(this,SettingsActivity.class))),8);ui.pinHeader(scroll,brand);
        catalogueHeader=ui.column();ui.add(catalogueHeader,ui.text("EXPLORER LES CATALOGUES",10,MobileUi.ACCENT,true),14);ui.add(catalogueHeader,ui.heading("Découvrir",29),5);ui.add(catalogueHeader,ui.text("Livres audio, ebooks et documents.",13,MobileUi.MUTED,false),6);
        LinearLayout tabs=ui.row();ui.weight(tabs,ui.button("Audio",true,()->{if(!busy){savedMode=false;offset=0;load();}}),0);ui.weight(tabs,ui.button("PDF / EPUB",false,()->startActivity(new Intent(this,EbookActivity.class))),8);ui.add(catalogueHeader,tabs,12);ui.add(body,catalogueHeader,0);
        searchPanel=ui.column();ui.add(body,searchPanel,6);
        search=new EditText(this);search.setSingleLine(true);search.setHint("Titre, auteur ou sujet");search.setTextColor(MobileUi.INK);search.setHintTextColor(MobileUi.MUTED);search.setBackground(ui.shape(MobileUi.ELEVATED,14,MobileUi.LINE));ui.pad(search,14,12,14,12);LinearLayout queryRow=ui.row();queryRow.addView(search,new LinearLayout.LayoutParams(0,ui.dp(48),1));ui.action(queryRow,ui.iconAction("more","Filtres de recherche",false,()->filters.setVisibility(filters.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE)),8);ui.add(searchPanel,queryRow,8);
        filters=ui.column();filters.setVisibility(View.GONE);
        
        searchPanel.addView(filters);
        field=ui.new Choice("Rechercher par",new String[]{"Titre","Auteur","Genre"});ui.add(filters,field,5);
        language=ui.new Choice("Langue",new String[]{"Toutes les langues","Anglais","Français"});ui.add(filters,language,5);
        language.onChange(()->{if(!busy&&!savedMode&&!detailMode&&!books.isEmpty())renderBooks();});
        go=ui.button("Rechercher",true,()->{savedMode=false;offset=0;load();});ui.boundedAction(searchPanel,go,8);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((v,action,event)->{if(action==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH){if(!busy){offset=0;load();}return true;}return false;});
        status=ui.text("Connexion au catalogue libre…",13,MobileUi.MUTED,false);ui.add(body,status,12);
        loading=new ProgressBar(this);loading.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(MobileUi.ACCENT));loading.setContentDescription("Chargement des livres audio ou des chapitres");loading.setVisibility(View.GONE);LinearLayout.LayoutParams loadingParams=new LinearLayout.LayoutParams(ui.dp(36),ui.dp(36));loadingParams.gravity=Gravity.CENTER_HORIZONTAL;body.addView(loading,loadingParams);
        stop=ui.button("Annuler le téléchargement",false,()->cancel.set(true));stop.setVisibility(View.GONE);ui.add(body,stop,6);
        results=ui.column();ui.add(body,results,12);
        pager=ui.row();previous=ui.button("Précédent",false,()->{offset=Math.max(0,offset-LibriVox.PAGE);loadPage();});next=ui.button("Suivant",false,()->{offset+=LibriVox.PAGE;loadPage();});ui.weight(pager,previous,0);ui.weight(pager,next,8);ui.add(body,pager,12);previous.setEnabled(false);next.setEnabled(false);
        ui.add(body,ui.button("À propos de LibriVox",false,()->new LisbookDialog.Builder(this).setTitle("LibriVox / Internet Archive").setMessage("Les enregistrements sont dans le domaine public aux États-Unis. Vérifiez les droits dans votre pays. Les téléchargements utilisent votre connexion Internet et sont stockés localement.").setPositiveButton("Fermer",null).show()),12);
        detailPage=ui.column();ui.pad(detailPage,12,6,12,8);detailPage.setVisibility(View.GONE);shell.addView(detailPage,new LinearLayout.LayoutParams(-1,0,1));
        mini=ui.new MiniPlayer(this::control);shell.addView(mini);
        ui.placeNav(shell,null,ui.nav("Discover",tab->{if(tab.equals("Discover"))return;Intent i=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("tab",tab);startActivity(i);finish();}));
        if(getIntent().getBooleanExtra("downloads",false)){startActivity(new Intent(this,LibraryActivity.class).putExtra("tab","Library").putExtra("offline",true));finish();}else if(!getIntent().getBooleanExtra("ui_test_no_network",false)){String id=getIntent().getStringExtra("book_id");if(DownloadStore.valid(id))openBook(id);else load();}
    }
    private void control(String action){try{startService(new Intent(this,AudioService.class).setAction(action));}catch(Exception ignored){}}
    private void play(String book,String chapter,String title){
        try{startForegroundService(new Intent(this,AudioService.class).setAction(AudioService.OPEN).setData(store.uri(book,chapter)).putExtra("title",title));status.setText("Lecture hors ligne");startActivity(new Intent(this,PlayerActivity.class));}
        catch(Exception e){status.setText("Lecture indisponible");}
    }
    private void setBusy(boolean value){busy=value;loading.setVisibility(value?View.VISIBLE:View.GONE);go.setEnabled(!value);previous.setEnabled(!value&&!savedMode&&!detailMode&&offset>0);next.setEnabled(!value&&!savedMode&&!detailMode&&hasNext);}
    private void load(){if(busy)return;lastQuery=search.getText().toString().trim();lastField=new String[]{"title","author","genre"}[field.getSelectedItemPosition()];loadPage();}
    private void loadPage(){if(busy)return;useDetailPane(false);savedMode=false;detailMode=false;catalogueHeader.setVisibility(View.VISIBLE);searchPanel.setVisibility(View.VISIBLE);pager.setVisibility(View.VISIBLE);setBusy(true);status.setText("Vérification des livres audio…");final int from=offset;worker.execute(()->{
        try{List<LibriVox.Book> raw=LibriVox.catalogue(lastField,lastQuery,from,null);List<LibriVox.Book> list=LibriVox.available(raw);runOnUiThread(()->{if(destroyed)return;hasNext=raw.size()==LibriVox.PAGE;books=list;if(lastQuery.isEmpty())new ReadingState(this).catalogue(list);setBusy(false);renderBooks();});}
        catch(Exception e){runOnUiThread(()->{if(destroyed)return;setBusy(false);status.setText("Catalogue indisponible. Réessayez plus tard. Les téléchargements restent accessibles hors ligne.");});}
    });}
    private ImageView art(String id,String url,boolean online){
        ImageView image=new ImageView(this);image.setBackground(ui.shape(MobileUi.SOFT,10,0));image.setClipToOutline(true);image.setImageResource(android.R.drawable.ic_media_play);image.setScaleType(ImageView.ScaleType.CENTER);image.setContentDescription("Couverture du livre audio");CoverArt.bind(this,image,id,url,online);return image;
    }
    private void openBook(String id){setBusy(true);status.setText("Chargement des chapitres…");worker.execute(()->{try{List<LibriVox.Book> list=LibriVox.catalogue("title","",0,id);if(list.isEmpty())throw new IllegalStateException();LibriVox.Book book=list.get(0);List<LibriVox.Chapter> chapters=LibriVox.chapters(book);runOnUiThread(()->{if(!destroyed){setBusy(false);chapterPage=0;renderChapters(book,chapters);}});}catch(Exception e){runOnUiThread(()->{if(!destroyed){setBusy(false);status.setText("Impossible de charger les chapitres. Relancez la recherche.");}});}});}
    private void renderBooks(){
        useDetailPane(false);
        detailMode=false;savedMode=false;catalogueHeader.setVisibility(View.VISIBLE);searchPanel.setVisibility(View.VISIBLE);pager.setVisibility(View.VISIBLE);results.removeAllViews();String lang=new String[]{"","English","French"}[language.getSelectedItemPosition()];int shown=0;int columns=ui.contentWidth()>=840?5:ui.contentWidth()>=600?4:ui.contentWidth()>=450?3:2;LinearLayout gridRow=null;
        for(LibriVox.Book b:books){if(!lang.isEmpty()&&!lang.equalsIgnoreCase(b.language))continue;shown++;
            LinearLayout card=ui.column();ui.pad(card,0,0,0,8);
            FrameLayout cover=new EditorialUi(this,ui).cover(b.title,"audio",b.id,b.cover,true);int width=(ui.dp(ui.contentWidth()-(ui.rail()?48:32)-(columns-1)*12))/columns;card.addView(cover,new LinearLayout.LayoutParams(-1,Math.max(ui.dp(100),width-ui.dp(8))));
            LinearLayout info=ui.column();ui.pad(info,0,8,0,0);TextView title=ui.heading(b.title,16);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);info.addView(title);
            TextView author=ui.text(b.author,13,MobileUi.MUTED,false);author.setMaxLines(1);author.setEllipsize(android.text.TextUtils.TruncateAt.END);ui.add(info,author,5);ui.add(info,ui.text(b.language+" · "+b.duration,11,MobileUi.MUTED,false),5);
            card.addView(info,new LinearLayout.LayoutParams(-1,-2));card.setContentDescription(b.title+", "+b.author+", Voir les chapitres");card.setFocusable(true);card.setOnClickListener(v->detail(b));if((shown-1)%columns==0){gridRow=ui.row();gridRow.setGravity(Gravity.TOP);ui.add(results,gridRow,20);}ui.weight(gridRow,card,(shown-1)%columns==0?0:12);
        }
        if(gridRow!=null&&shown%columns!=0)for(int i=shown%columns;i<columns;i++)ui.weight(gridRow,new View(this),12);
        status.setText(shown+" livres audio vérifiés · page "+(offset/LibriVox.PAGE+1)+(shown==0?" · Aucun audio confirmé. Essayez une autre page ou réessayez.":""));setBusy(false);
    }
    private void detail(LibriVox.Book b){if(busy)return;setBusy(true);status.setText("Chargement des chapitres…");worker.execute(()->{
        try{List<LibriVox.Book> list=LibriVox.catalogue("title","",0,b.id);if(list.isEmpty())throw new IllegalStateException();LibriVox.Book full=list.get(0);List<LibriVox.Chapter> chapters=LibriVox.chapters(full);
            runOnUiThread(()->{if(destroyed)return;setBusy(false);chapterPage=0;renderChapters(full,chapters);});
        }catch(Exception e){runOnUiThread(()->{if(destroyed)return;setBusy(false);status.setText("Impossible de charger les chapitres.");});}
    });}
    private void useDetailPane(boolean show){
        boolean visible=detailPage.getVisibility()==View.VISIBLE;if(visible==show)return;
        if(show)catalogueScrollY=scroll.getScrollY();
        for(View v:new View[]{status,loading,stop,results})((ViewGroup)v.getParent()).removeView(v);
        LinearLayout target=show?detailPage:catalogueBody;
        int at=show?0:catalogueBody.indexOfChild(pager);
        target.addView(status,at++,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout.LayoutParams spinner=new LinearLayout.LayoutParams(ui.dp(36),ui.dp(36));spinner.gravity=Gravity.CENTER_HORIZONTAL;target.addView(loading,at++,spinner);
        target.addView(stop,at++,new LinearLayout.LayoutParams(-1,-2));
        target.addView(results,at,new LinearLayout.LayoutParams(-1,show?0:-2,show?1:0));
        detailPage.setVisibility(show?View.VISIBLE:View.GONE);scroll.setVisibility(show?View.GONE:View.VISIBLE);
        if(!show)scroll.post(()->scroll.scrollTo(0,catalogueScrollY));
    }
    private void renderChapters(LibriVox.Book book,List<LibriVox.Chapter> chapters){
        ChapterQueue.remember(book.id,chapters);
        boolean split=ui.rail()&&ui.contentWidth()>=600&&!chapters.isEmpty();useDetailPane(split);
        detailMode=true;catalogueHeader.setVisibility(View.GONE);searchPanel.setVisibility(View.GONE);pager.setVisibility(View.GONE);results.removeAllViews();
        LinearLayout backRow=ui.row();backRow.addView(ui.iconAction("down","Retour au catalogue",false,()->{if(books.isEmpty()){load();}else renderBooks();scroll.smoothScrollTo(0,0);}));TextView heading=ui.heading("Le livre",19);ui.pad(heading,10,0,0,0);backRow.addView(heading);ui.add(results,backRow,0);LinearLayout detail=split?ui.row():ui.column();detail.setGravity(Gravity.TOP);LinearLayout summary=ui.column(),tracks=ui.column();if(split){
            ScrollView summaryScroll=new ScrollView(this),trackScroll=new ScrollView(this);summaryScroll.setFillViewport(true);trackScroll.setFillViewport(true);summaryScroll.setVerticalScrollBarEnabled(false);
            summaryScroll.addView(summary,new ScrollView.LayoutParams(-1,-2));trackScroll.addView(tracks,new ScrollView.LayoutParams(-1,-2));
            detail.addView(summaryScroll,new LinearLayout.LayoutParams(ui.dp(ui.contentWidth()>=800?280:220),-1));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);lp.leftMargin=ui.dp(16);detail.addView(trackScroll,lp);
            LinearLayout.LayoutParams area=new LinearLayout.LayoutParams(-1,0,1);area.topMargin=ui.dp(8);results.addView(detail,area);
        }else{detail.addView(summary,new LinearLayout.LayoutParams(-1,-2));ui.add(detail,tracks,16);ui.add(results,detail,14);}LinearLayout header=split?ui.column():ui.row();header.setGravity(split?Gravity.CENTER_HORIZONTAL:Gravity.TOP);header.setBackground(new EditorialUi(this,ui).gradient());ui.pad(header,12,12,12,12);header.addView(new EditorialUi(this,ui).cover(book.title,"audio",book.id,book.cover,true),new LinearLayout.LayoutParams(ui.dp(split?164:124),ui.dp(split?164:124)));LinearLayout meta=ui.column();ui.pad(meta,split?0:14,split?12:4,0,4);TextView bookTitle=ui.heading(book.title,21);meta.addView(bookTitle);ui.add(meta,ui.text(book.author,13,MobileUi.MUTED,false),8);ui.add(meta,ui.text(book.language+" · "+book.duration,12,MobileUi.MUTED,false),6);header.addView(meta,split?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));summary.addView(header);status.setText("");ui.add(tracks,ui.heading(chapters.size()+" chapitres",20),split?0:4);
        if(chapters.isEmpty()){ui.add(results,ui.heading("Aucun chapitre disponible",18),16);ui.add(results,ui.text("Ce livre ne contient actuellement aucun audio utilisable. Revenez au catalogue.",14,MobileUi.MUTED,false),8);ui.add(results,ui.button("Retour au catalogue",true,()->{books.removeIf(b->b.id.equals(book.id));new ReadingState(this).hideCatalogue(book.id);renderBooks();}),12);return;}
        LinearLayout actions=split?ui.column():ui.row();Button listen=ui.button("Écouter",true,()->{LibriVox.Chapter first=chapters.get(0);if(store.saved(first.book,first.number))play(first.book,first.number,first.bookTitle+" · "+first.title);else stream(first);});View saveNext=ui.iconAction("download","Télécharger le prochain chapitre manquant",false,()->{for(LibriVox.Chapter c:chapters)if(!store.saved(c.book,c.number)){confirm(c,()->renderChapters(book,chapters));return;}status.setText("Tous les chapitres sont enregistrés.");});actions.setOrientation(LinearLayout.HORIZONTAL);ui.weight(actions,listen,0);ui.action(actions,saveNext,8);ui.add(summary,actions,12);
        for(LibriVox.Chapter c:chapters.subList(Math.min(chapterPage*12,chapters.size()),Math.min((chapterPage+1)*12,chapters.size()))){
            LinearLayout row=ui.row();ui.pad(row,10,10,10,10);row.setBackground(ui.shape(MobileUi.SURFACE,14,MobileUi.LINE));row.addView(ui.tileIcon("audio",MobileUi.ACCENT,36));LinearLayout info=ui.column();ui.pad(info,10,0,8,0);TextView title=ui.heading(c.number+". "+c.title.replaceFirst("^[0-9]+[_. -]+","").replace('_',' '),14);title.setMaxLines(3);info.addView(title);boolean saved=store.saved(c.book,c.number);ui.add(info,ui.text(saved?"Hors ligne":"MP3",11,MobileUi.MUTED,false),4);row.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            row.addView(ui.iconAction("play",(saved?"Écouter hors ligne ":"Écouter en ligne ")+c.title,saved,()->{if(saved)play(c.book,c.number,c.bookTitle+" · "+c.title);else stream(c);}));
            if(!saved){View download=ui.iconAction("download","Télécharger "+c.title,false,()->confirm(c,()->renderChapters(book,chapters)));LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)download.getLayoutParams();lp.leftMargin=ui.dp(6);row.addView(download,lp);}
            ui.add(tracks,row,8);
        }
        if(chapters.size()>12){LinearLayout pages=ui.row();View back=ui.iconAction("previous","Chapitres précédents",false,()->{chapterPage--;renderChapters(book,chapters);scroll.smoothScrollTo(0,0);});back.setEnabled(chapterPage>0);View more=ui.iconAction("next","Autres chapitres",false,()->{chapterPage++;renderChapters(book,chapters);scroll.smoothScrollTo(0,0);});more.setEnabled((chapterPage+1)*12<chapters.size());ui.action(pages,back,0);TextView number=ui.text((chapterPage+1)+" / "+((chapters.size()+11)/12),13,MobileUi.MUTED,false);number.setGravity(Gravity.CENTER);pages.addView(number,new LinearLayout.LayoutParams(0,-2,1));ui.action(pages,more,0);ui.add(tracks,pages,12);}
        scroll.smoothScrollTo(0,0);
    }
    private void stream(LibriVox.Chapter c){
        if(busy)return;
        setBusy(true);status.setText("Connexion au serveur audio…");
        worker.execute(()->{try{String url=LibriVox.resolveStream(c.url);runOnUiThread(()->{if(destroyed)return;setBusy(false);try{startForegroundService(new Intent(this,AudioService.class).setAction(AudioService.OPEN).setData(Uri.parse(url)).putExtra("title",c.bookTitle+" · "+c.title).putExtra("book_id",c.book).putExtra("chapter_number",c.number).putExtra("cover_url",c.cover));status.setText("Lecture en ligne");startActivity(new Intent(this,PlayerActivity.class));}catch(Exception e){status.setText("Lecture en ligne indisponible");}});}catch(Exception e){runOnUiThread(()->{if(!destroyed){setBusy(false);status.setText("Audio en ligne indisponible. Essayez de le télécharger.");}});}});
    }
    private void confirm(LibriVox.Chapter c,Runnable after){if(busy)return;new LisbookDialog.Builder(this).setTitle("Télécharger ?").setMessage("Le chapitre sera disponible hors ligne. Jusqu’à 100 Mio par chapitre. Vérifiez les droits applicables dans votre pays.").setNegativeButton("Annuler",null).setPositiveButton("Télécharger",(d,w)->download(c,after)).show();}
    private void download(LibriVox.Chapter c,Runnable after){
        if(busy)return;downloading=true;setBusy(true);cancel.set(false);stop.setVisibility(View.VISIBLE);status.setText("Téléchargement… Le chapitre sera disponible dans la bibliothèque.");
        worker.execute(()->{String message;try{store.save(c,(bytes,total)->runOnUiThread(()->{if(!destroyed)status.setText(String.format(Locale.ROOT,"Téléchargement %.1f Mio%s",bytes/1048576.0,total>0?String.format(Locale.ROOT," / %.1f Mio",total/1048576.0):""));}),cancel);message="Chapitre enregistré hors ligne";}
            catch(Exception e){message=cancel.get()?"Téléchargement annulé":LibriVox.downloadError(e);android.util.Log.w("LisbookDownload","book="+c.book+" chapter="+c.number+" "+message);}final String m=message;
            runOnUiThread(()->{downloading=false;if(destroyed)return;setBusy(false);stop.setVisibility(View.GONE);after.run();status.setText(m);});});
    }
    private void showSaved(){if(busy)return;useDetailPane(false);savedMode=true;detailMode=false;searchPanel.setVisibility(View.GONE);pager.setVisibility(View.GONE);results.removeAllViews();setBusy(false);List<JSONObject> list=store.list();status.setText(list.size()+" downloaded chapters · no internet needed");
        if(list.isEmpty())ui.add(results,ui.text("No downloads yet. Search online to add a chapter.",15,MobileUi.MUTED,false),8);
        for(JSONObject item:list){LinearLayout row=ui.column();ui.pad(row,14,12,14,12);row.setBackground(ui.shape(MobileUi.SURFACE,14,MobileUi.LINE));row.addView(ui.heading(item.optString("bookTitle"),17));ui.add(row,ui.text(item.optString("title")+" · "+item.optString("author"),13,MobileUi.MUTED,false),6);ui.add(row,ui.button("Écouter hors ligne",true,()->play(item.optString("book"),item.optString("number"),item.optString("bookTitle")+" · "+item.optString("title"))),10);ui.add(row,ui.button("Supprimer le téléchargement",false,()->new LisbookDialog.Builder(this).setTitle("Supprimer ce téléchargement ?").setMessage("Seul le chapitre LibriVox enregistré est supprimé. Vos dossiers liés restent intacts.").setNegativeButton("Annuler",null).setPositiveButton("Supprimer",(d,w)->{
                if(busy)return;setBusy(true);worker.execute(()->{String message;try{store.remove(item.optString("book"),item.optString("number"));message="Téléchargement supprimé";}catch(Exception e){message="Impossible de supprimer le téléchargement";}final String m=message;runOnUiThread(()->{if(destroyed)return;setBusy(false);showSaved();status.setText(m);});});
            }).show()),8);ui.add(results,row,8);}
    }
    @Override public void onBackPressed(){if(detailMode&&!busy){renderBooks();scroll.smoothScrollTo(0,0);}else super.onBackPressed();}
    @Override protected void onStart(){super.onStart();IntentFilter f=new IntentFilter(AudioService.STATE);if(Build.VERSION.SDK_INT>=33)registerReceiver(updates,f,AudioService.STATE_PERMISSION,null,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(updates,f,AudioService.STATE_PERMISSION,null);AudioService.requestState(this);}
    @Override protected void onStop(){unregisterReceiver(updates);super.onStop();}
    @Override protected void onDestroy(){destroyed=true;if(downloading)worker.shutdown();else worker.shutdownNow();super.onDestroy();}
}
