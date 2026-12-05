package org.lisbook.mobile;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.util.*;
import java.util.concurrent.*;

public final class LibraryActivity extends Activity {
    private static final int MANAGED=51,REFERENCED=52,AUDIO=53;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final int bg=Color.rgb(16,21,19),surface=Color.rgb(25,33,29),ink=Color.rgb(243,245,238),accent=Color.rgb(143,209,79);
    private LibraryStore store;
    private LinearLayout rootPanel,itemPanel,offlinePanel,viewTabs;private String offlineFingerprint="";private ReadingState reading;private DownloadStore downloads;private boolean favoritesOnly=false,offlineOnly=false;private final Set<String> expanded=new HashSet<>();
    private TextView status, countLabel;
    private MobileUi ui;
    private MobileUi.MiniPlayer mini;
    private LinearLayout locationSection, chips;
    private String kindFilter="all",activeTab="Library",collectionFilter="";private TextView collectionLabel;
    private ScrollView scroll;
    private boolean openedPicker=false;
    private EditText search;
    private Button next,previous,refresh;private boolean gridMode=true;private boolean recentSort=true;private TextView sortLabel;private FrameLayout gridButton,listButton;
    private List<LibraryStore.Item> items=new ArrayList<>();
    private Map<String,Boolean> online=new HashMap<>();
    private int page=0;
    private boolean busy=false,destroyed=false,visible=false;
    private final Runnable periodic=new Runnable(){public void run(){if(visible&&!busy&&!offlineOnly)reload(true);if(visible)handler.postDelayed(this,30000);}};
    private final Runnable offlineRefresh=new Runnable(){public void run(){if(visible&&offlinePanel!=null&&search!=null){String current=downloads.list().toString()+new DocumentStore(LibraryActivity.this).list().toString();if(!current.equals(offlineFingerprint)){render();}handler.postDelayed(this,3000);}}};
    private final BroadcastReceiver updates=new BroadcastReceiver(){public void onReceive(Context c,Intent i){
        mini.update(i);
    }};
    private TextView text(String value,int size){return ui.text(value,size,MobileUi.MUTED,false);}
    private Button button(String value,Runnable click){return ui.button(value,false,click);}
    private void pair(LinearLayout parent,Button a,Button b){LinearLayout row=ui.row();ui.weight(row,a,0);ui.weight(row,b,8);ui.add(parent,row,10);}
    private void switchTab(String tab){
        if(tab.equals("Library")||tab.equals("Listen")){activeTab="Library";kindFilter=tab.equals("Listen")?"audio":"all";page=0;paintChips();render();rebuildNav();return;}
        Intent intent=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("tab",tab);startActivity(intent);finish();
    }
    private LinearLayout outer,nav;
    private void rebuildNav(){LinearLayout previous=nav;nav=ui.nav(activeTab,this::switchTab);ui.placeNav(outer,previous,nav);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);store=new LibraryStore(this);ui=new MobileUi(this);reading=new ReadingState(this);downloads=new DownloadStore(this);offlineOnly=getIntent().getBooleanExtra("offline",false);favoritesOnly=getIntent().getBooleanExtra("favorites",false);gridMode=getSharedPreferences("library-ui",MODE_PRIVATE).getBoolean("grid",true);
        activeTab=getIntent().getStringExtra("tab");kindFilter="Listen".equals(activeTab)?"audio":"all";activeTab="Library";
        if(state!=null){activeTab=state.getString("tab",activeTab);kindFilter=state.getString("kind",kindFilter);openedPicker=state.getBoolean("openedPicker");offlineOnly=state.getBoolean("offlineOnly",offlineOnly);favoritesOnly=state.getBoolean("favoritesOnly",favoritesOnly);collectionFilter=state.getString("collectionFilter","");}
        outer=ui.column();outer.setBackgroundColor(MobileUi.BG);ui.mountShell(this,outer);ui.systemInsets(outer);
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);outer.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=ui.column();ui.pad(body,ui.rail()?24:16,16,ui.rail()?24:16,24);ui.content(scroll,body);
        EditorialUi e=new EditorialUi(this,ui);LinearLayout brand=e.brand();brand.addView(ui.iconAction("search","Rechercher dans la bibliothèque",false,()->{search.setVisibility(search.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);if(search.getVisibility()==View.VISIBLE){search.requestFocus();((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(search,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);}else search.setText("");}));FrameLayout menu=ui.iconAction("more","Options de la bibliothèque",false,()->{});menu.setOnClickListener(v->e.menu(menu,new String[]{"Ouvrir un fichier audio","Gérer les dossiers","Actualiser","Découvrir des livres","Paramètres"},i->{if(i==0)pick(AUDIO);else if(i==1){locationSection.setVisibility(locationSection.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);if(locationSection.getVisibility()==View.VISIBLE)reload(true);}else if(i==2)reload(true);else if(i==3)startActivity(new Intent(this,DiscoverActivity.class));else startActivity(new Intent(this,SettingsActivity.class));}));ui.action(brand,menu,8);ui.pinHeader(scroll,brand);
        ui.add(body,ui.heading("Ma bibliothèque",26),14);
        search=new EditText(this);search.setSingleLine(true);search.setHint("Rechercher un titre ou un auteur");search.setTextColor(MobileUi.INK);search.setHintTextColor(MobileUi.MUTED);search.setTextSize(14);search.setBackground(ui.shape(MobileUi.ELEVATED,14,MobileUi.LINE));ui.pad(search,12,12,12,12);search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);search.setVisibility(View.GONE);ui.add(body,search,10);
        HorizontalScrollView filterScroll=new HorizontalScrollView(this);filterScroll.setHorizontalScrollBarEnabled(false);chips=ui.row();filterScroll.addView(chips);ui.add(body,filterScroll,16);paintChips();collectionLabel=ui.text(collectionFilter.isEmpty()?"Toutes les collections ▾":collectionFilter+" ▾",13,MobileUi.INK,true);collectionLabel.setMinimumHeight(ui.dp(48));collectionLabel.setGravity(Gravity.CENTER_VERTICAL);collectionLabel.setFocusable(true);collectionLabel.setOnClickListener(v->{List<String> names=new ArrayList<>();names.add("Toutes les collections");names.addAll(reading.collections());new LisbookDialog.Builder(this).setTitle("Collections").setItems(names.toArray(new String[0]),(d,i)->{collectionFilter=i==0?"":names.get(i);collectionLabel.setText(names.get(i)+" ▾");page=0;render();}).show();});ui.add(body,collectionLabel,4);
        viewTabs=ui.row();viewTabs.setVisibility(View.GONE);body.addView(viewTabs);
        LinearLayout toolbar=ui.row();countLabel=ui.text("0 éléments",12,MobileUi.MUTED,false);toolbar.addView(countLabel,new LinearLayout.LayoutParams(0,-2,1));sortLabel=ui.text("Dernière activité  ▾",11,MobileUi.MUTED,true);sortLabel.setGravity(Gravity.CENTER);sortLabel.setMinimumHeight(ui.dp(48));ui.pad(sortLabel,6,0,6,0);sortLabel.setMaxLines(1);sortLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);sortLabel.setMaxWidth(ui.dp(132));sortLabel.setOnClickListener(v->e.menu(sortLabel,new String[]{"Dernière activité","Titre A–Z"},i->{recentSort=i==0;sortLabel.setText(recentSort?"Dernière activité  ▾":"Titre A–Z  ▾");render();}));toolbar.addView(sortLabel);gridButton=ui.iconAction("grid","Affichage grille",gridMode,()->setGrid(true));listButton=ui.iconAction("list","Affichage liste",!gridMode,()->setGrid(false));ui.action(toolbar,gridButton,8);ui.action(toolbar,listButton,8);ui.add(body,toolbar,8);
        status=ui.text("",11,MobileUi.MUTED,false);ui.add(body,status,0);
        itemPanel=ui.column();ui.add(body,itemPanel,2);offlinePanel=ui.column();offlinePanel.setVisibility(View.GONE);body.addView(offlinePanel);
        previous=button("Précédent",()->{page--;render();});next=button("Suivant",()->{page++;render();});pair(body,previous,next);
        locationSection=ui.column();locationSection.setBackground(ui.shape(MobileUi.SURFACE,16,MobileUi.LINE));ui.pad(locationSection,12,12,12,12);ui.add(locationSection,ui.heading("Emplacements de stockage",16),0);rootPanel=ui.column();locationSection.addView(rootPanel);refresh=button("Actualiser",()->reload(true));ui.add(locationSection,refresh,8);locationSection.setVisibility(getIntent().getBooleanExtra("storage",false)?View.VISIBLE:View.GONE);ui.add(body,locationSection,16);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){page=0;render();}public void afterTextChanged(Editable e){}});
        mini=ui.new MiniPlayer(this::control);outer.addView(mini);rebuildNav();
        if(getIntent().getBooleanExtra("pick_audio",false)&&!openedPicker){openedPicker=true;handler.post(()->pick(AUDIO));}
    }
    @Override protected void onSaveInstanceState(Bundle state){state.putString("tab",activeTab);state.putString("kind",kindFilter);state.putBoolean("openedPicker",openedPicker);state.putBoolean("offlineOnly",offlineOnly);state.putBoolean("favoritesOnly",favoritesOnly);state.putString("collectionFilter",collectionFilter);super.onSaveInstanceState(state);}
    private void paintChips(){
        if(chips==null)return;chips.removeAllViews();
        for(String[] spec:new String[][]{{"Tous","all","library"},{"Audio","audio","audio"},{"EPUB","epub","book"},{"PDF","pdf","pdf"},{"Favoris","favorites","heart"},{"Téléchargés","offline","download"},{"Vidéo","video","video"}}){
            String key=spec[1];boolean selected=key.equals("favorites")?favoritesOnly:key.equals("offline")?offlineOnly:!favoritesOnly&&!offlineOnly&&key.equals(kindFilter);
            LinearLayout chip=ui.row();ui.pad(chip,12,0,12,0);chip.setBackground(ui.ripple(selected?MobileUi.ACCENT:MobileUi.SURFACE,24,selected?0:MobileUi.LINE));chip.addView(ui.icon(spec[2],selected?MobileUi.DARK:MobileUi.MUTED,18));TextView t=ui.text(spec[0],12,selected?MobileUi.DARK:MobileUi.INK,true);ui.pad(t,6,0,0,0);chip.addView(t);chip.setSelected(selected);chip.setFocusable(true);chip.setContentDescription(spec[0]+(selected?", sélectionné":""));chip.setOnClickListener(v->{offlineOnly=key.equals("offline");favoritesOnly=key.equals("favorites");kindFilter=offlineOnly||favoritesOnly?"all":key;page=0;paintChips();render();if(!offlineOnly&&!busy)reload(false);});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,ui.dp(48));lp.rightMargin=ui.dp(8);chips.addView(chip,lp);
        }
    }
    private void setGrid(boolean mode){gridMode=mode;getSharedPreferences("library-ui",MODE_PRIVATE).edit().putBoolean("grid",mode).apply();gridButton.setBackground(ui.ripple(mode?MobileUi.SOFT:MobileUi.ELEVATED,12,MobileUi.LINE));listButton.setBackground(ui.ripple(mode?MobileUi.ELEVATED:MobileUi.SOFT,12,MobileUi.LINE));render();}
    private void control(String action){try{startService(new Intent(this,AudioService.class).setAction(action));}catch(Exception e){status.setText("Service audio indisponible");}}
    private void pick(int code){
        if(busy)return;
        Intent intent=new Intent(code==AUDIO?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if(code==AUDIO){intent.setType("audio/*");intent.addCategory(Intent.CATEGORY_OPENABLE);}
        if(code==MANAGED)intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try{startActivityForResult(intent,code);}catch(Exception e){status.setText("Sélecteur de documents indisponible");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();if(!"content".equals(uri.getScheme()))return;
        int flags=data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if(request!=MANAGED)flags &= Intent.FLAG_GRANT_READ_URI_PERMISSION;
        try{getContentResolver().takePersistableUriPermission(uri,flags);}catch(Exception e){status.setText("Autorisation permanente indisponible. Sélectionnez un autre fournisseur local.");return;}
        if(request==AUDIO){String name="Livre audio local";try(android.database.Cursor c=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst()&&c.getString(0)!=null)name=c.getString(0);}catch(Exception ignored){}play(uri,name);return;}
        if(request!=MANAGED&&request!=REFERENCED)return;
        busy=true;status.setText("Préparation du dossier autorisé…");
        worker.execute(()->{String message;try{store.register(uri,request==MANAGED);message="Dossier enregistré";}catch(Exception e){message="Impossible de préparer le dossier : "+e.getMessage();}
            final String m=message;runOnUiThread(()->{if(destroyed)return;busy=false;status.setText(m);reload(true);});});
    }
    private void play(Uri uri,String name){
        try{startForegroundService(new Intent(this,AudioService.class).setAction(AudioService.OPEN).setData(uri).putExtra("title",name));status.setText("Ouverture : "+name);}
        catch(Exception e){status.setText("Unable to start playback: "+e.getClass().getSimpleName());}
    }
    private void open(LibraryStore.Item item){
        Uri uri=Uri.parse(item.uri);
        if(item.kind.equals("audio")){play(uri,item.name);return;}
        if(item.kind.equals("pdf")||item.kind.equals("epub")){MainActivity.openLinked(this,item);return;}
        String type=item.kind.equals("pdf")?"application/pdf":item.kind.equals("epub")?"application/epub+zip":item.mime.startsWith("video/")?item.mime:"video/*";
        new LisbookDialog.Builder(this).setTitle("Ouvrir dans une autre application ?").setMessage("Le fichier lié sera partagé uniquement avec le lecteur sélectionné. Utilisez le lecteur intégré de Lisbook pour les formats compatibles.").setNegativeButton("Annuler",null).setPositiveButton("Choisir un lecteur",(d,w)->{
            try{Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(i,"Ouvrir le fichier"));}catch(Exception e){status.setText("Aucun lecteur compatible disponible");}
        }).show();
    }
    private void reload(boolean scan){
        if(busy||destroyed)return;busy=true;refresh.setEnabled(false);status.setText(scan?"Vérification des dossiers autorisés…":"Chargement de l’index…");
        worker.execute(()->{
            List<LibraryStore.Root> roots=new ArrayList<>();List<LibraryStore.Item> result=new ArrayList<>();Map<String,Boolean> availability=new HashMap<>();int failed=0;
            try{
                roots=store.roots();
                for(LibraryStore.Root r:roots){boolean available=store.online(r);availability.put(r.uri,available);if(scan&&available)try{store.scan(r);}catch(Exception e){failed++;}}
                result=store.items();
            }catch(Exception e){failed++;}
            final List<LibraryStore.Root> rr=roots;final List<LibraryStore.Item> ii=result;final Map<String,Boolean> aa=availability;final int errors=failed;
            runOnUiThread(()->{if(destroyed)return;items=ii;online=aa;rootPanel.removeAllViews();
                ui.add(rootPanel,ui.text("Gérez vos dossiers sans déplacer ni supprimer vos fichiers originaux.",13,MobileUi.MUTED,false),8);
                pair(rootPanel,button("Créer un dossier",()->pick(MANAGED)),button("Lier un dossier",()->pick(REFERENCED)));
                if(rr.isEmpty()){ui.add(rootPanel,text("Aucun dossier lié.",13),12);}
                for(LibraryStore.Root r:rr){
                    LinearLayout line=ui.row();line.addView(ui.icon("folder",MobileUi.ACCENT,24));LinearLayout labels=ui.column();ui.pad(labels,10,0,8,0);TextView name=ui.heading(r.name,15);name.setMaxLines(2);labels.addView(name);ui.add(labels,text(r.mode+" · "+(Boolean.TRUE.equals(aa.get(r.uri))?"Available":"Unavailable"),12),4);line.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
                    Button unlink=button("Délier",()->new LisbookDialog.Builder(this).setTitle("Délier ce dossier ?").setMessage("Seuls l’index et l’autorisation sont retirés. Les fichiers originaux ne sont pas supprimés.").setNegativeButton("Annuler",null).setPositiveButton("Délier",(d,w)->{
                        if(busy)return;busy=true;worker.execute(()->{try{store.unlink(r);}finally{runOnUiThread(()->{if(destroyed)return;busy=false;reload(false);});}});}).show());
                    line.addView(unlink);ui.add(rootPanel,line,12);
                }
                busy=false;refresh.setEnabled(true);status.setText(errors>0?errors+" erreurs de lecture · index conservé":"");render();});
        });
    }
    private static final class ShelfEntry {
        String title,author,kind,bookId="",cover="",documentKey="",documentItem="",favoriteKey,linkedUri="";boolean available=true;int percent=-1,rank=9999;Runnable open,remove;
        ShelfEntry(String t,String a,String k,String key){title=t;author=a;kind=k;favoriteKey=key;}
    }
    private void showChapters(String id,String title,List<org.json.JSONObject> entries){
        String[] labels=entries.stream().map(o->o.optString("number")+". "+o.optString("title")).toArray(String[]::new);
        new LisbookDialog.Builder(this).setTitle(title).setItems(labels,(d,i)->{org.json.JSONObject o=entries.get(i);String number=o.optString("number"),name=o.optString("title");new LisbookDialog.Builder(this).setTitle(name).setItems(new String[]{"Écouter hors ligne","Supprimer ce chapitre"},(dialog,choice)->{if(choice==0){play(downloads.uri(id,number),title+" · "+name);startActivity(new Intent(this,PlayerActivity.class));}else new LisbookDialog.Builder(this).setTitle("Supprimer ce chapitre ?").setNegativeButton("Annuler",null).setPositiveButton("Supprimer",(dd,w)->worker.execute(()->{try{downloads.remove(id,number);runOnUiThread(()->{if(!destroyed)render();});}catch(Exception ex){runOnUiThread(()->{if(!destroyed)status.setText("Suppression impossible");});}})).show();}).setNegativeButton("Annuler",null).show();}).setNegativeButton("Fermer",null).show();
    }
    private boolean matches(ShelfEntry e,String q){return (kindFilter.equals("all")||kindFilter.equals(e.kind))&&(!favoritesOnly||reading.favorite(e.favoriteKey))&&(collectionFilter.isEmpty()||collectionFilter.equalsIgnoreCase(reading.collection(e.favoriteKey)))&&(e.title+" "+e.author+" "+reading.collection(e.favoriteKey)).toLowerCase(Locale.ROOT).contains(q);}
    private void render(){
        if(itemPanel==null||search==null||previous==null)return;EditorialUi visual=new EditorialUi(this,ui);String q=search.getText().toString().toLowerCase(Locale.ROOT).trim();List<ShelfEntry> entries=new ArrayList<>();List<org.json.JSONObject> audio=downloads.list();DocumentStore docs=new DocumentStore(this);List<org.json.JSONObject> documents=docs.list();offlineFingerprint=audio.toString()+documents.toString();
        Map<String,Integer> recent=new HashMap<>();int ix=0;for(org.json.JSONObject o:reading.recent()){Uri uri=Uri.parse(o.optString("uri"));recent.putIfAbsent(ReadingState.key(uri),ix++);}for(String key:reading.documents())recent.putIfAbsent("ebook:"+key,ix++);
        Map<String,List<org.json.JSONObject>> groups=new LinkedHashMap<>();for(org.json.JSONObject o:audio)groups.computeIfAbsent(o.optString("book"),k->new ArrayList<>()).add(o);
        for(Map.Entry<String,List<org.json.JSONObject>> group:groups.entrySet()){String id=group.getKey();List<org.json.JSONObject> chapters=group.getValue();org.json.JSONObject first=chapters.get(0);ShelfEntry e=new ShelfEntry(first.optString("bookTitle"),first.optString("author"),"audio","book:"+id);e.bookId=id;e.cover=first.optString("cover");e.open=()->showChapters(id,e.title,chapters);e.rank=recent.getOrDefault(e.favoriteKey,9999);for(org.json.JSONObject o:reading.recent()){Uri uri=Uri.parse(o.optString("uri"));if(ReadingState.key(uri).equals(e.favoriteKey)){e.percent=visual.percent(uri.toString());break;}}if(matches(e,q))entries.add(e);}
        for(org.json.JSONObject o:documents){String key=o.optString("key");ShelfEntry e=new ShelfEntry(o.optString("title"),o.optString("author"),o.optString("kind"),"ebook:"+key);e.documentKey=key;e.documentItem=o.optString("item");e.rank=recent.getOrDefault(e.favoriteKey,9999);e.open=()->EbookActivity.open(this,key);e.remove=()->new LisbookDialog.Builder(this).setTitle("Supprimer le livre téléchargé ?").setNegativeButton("Annuler",null).setPositiveButton("Supprimer",(d,w)->worker.execute(()->{try{docs.remove(key);runOnUiThread(()->{if(!destroyed)render();});}catch(Exception ex){runOnUiThread(()->{if(!destroyed)status.setText("Suppression impossible");});}})).show();if(matches(e,q))entries.add(e);}
        if(!offlineOnly)for(LibraryStore.Item item:items){ShelfEntry e=new ShelfEntry(LinkedDocuments.title(item.name),"Fichier local",item.kind,item.uri);e.linkedUri=item.uri;e.available=item.available&&Boolean.TRUE.equals(online.get(item.root));e.open=()->open(item);e.rank=recent.getOrDefault("ebook:"+LinkedDocuments.key(item.uri),recent.getOrDefault(e.favoriteKey,9999));if(e.kind.equals("audio"))e.percent=visual.percent(item.uri);if(matches(e,q))entries.add(e);}
        Comparator<ShelfEntry> byTitle=Comparator.comparing(e->e.title.toLowerCase(Locale.ROOT));entries.sort(recentSort?Comparator.comparingInt((ShelfEntry e)->e.rank).thenComparing(byTitle):byTitle);
        countLabel.setText(entries.size()+" éléments");page=Math.max(0,Math.min(page,Math.max(0,(entries.size()-1)/24)));itemPanel.removeAllViews();
        if(entries.isEmpty()){LinearLayout empty=ui.column();empty.setGravity(Gravity.CENTER_HORIZONTAL);ui.pad(empty,18,30,18,26);empty.setBackground(visual.gradient());empty.addView(ui.tileIcon(favoritesOnly?"heart":"library",MobileUi.ACCENT,60));TextView t=ui.heading(favoritesOnly?"Aucun favori":offlineOnly?"Aucun téléchargement":"Votre bibliothèque",20);t.setGravity(Gravity.CENTER);ui.add(empty,t,14);TextView hint=text(favoritesOnly?"Ajoutez un livre à vos favoris.":"Retrouvez ici vos livres et documents.",13);hint.setGravity(Gravity.CENTER);ui.add(empty,hint,8);ui.boundedAction(empty,ui.button("Découvrir des livres",true,()->startActivity(new Intent(this,DiscoverActivity.class))),16);if(!favoritesOnly&&!offlineOnly)ui.boundedAction(empty,ui.button("Lier un dossier",false,()->pick(REFERENCED)),8);ui.add(itemPanel,empty,12);}
        int columns=ui.contentWidth()>=840?5:ui.contentWidth()>=600?4:ui.contentWidth()>=450?3:2;LinearLayout row=null;int count=0;
        for(int i=page*24;i<Math.min(entries.size(),(page+1)*24);i++){ShelfEntry e=entries.get(i);LinearLayout tile=gridMode?ui.column():ui.row();FrameLayout artwork=DocumentStore.key(e.documentKey)?visual.documentCover(e.title,e.kind,e.documentItem,e.documentKey,false):visual.cover(e.title,e.kind,e.bookId,e.cover,false);if(!e.linkedUri.isEmpty()&&(e.kind.equals("pdf")||e.kind.equals("epub")))LinkedDocuments.cover(this,artwork,e.linkedUri,e.kind);String icon=e.kind.equals("audio")?"audio":e.kind.equals("pdf")?"pdf":"book";FrameLayout mark=new FrameLayout(this);mark.setBackground(ui.shape(MobileUi.BG,9,0));FrameLayout.LayoutParams glyph=new FrameLayout.LayoutParams(ui.dp(18),ui.dp(18),Gravity.CENTER);mark.addView(ui.icon(icon,MobileUi.ACCENT,18),glyph);FrameLayout.LayoutParams badge=new FrameLayout.LayoutParams(ui.dp(28),ui.dp(28),Gravity.TOP|Gravity.RIGHT);badge.setMargins(0,ui.dp(5),ui.dp(5),0);artwork.addView(mark,badge);
            int cardWidth=ui.dp(ui.contentWidth()-(ui.rail()?56:40)-(columns-1)*10)/columns;int height=Math.max(ui.dp(100),cardWidth*3/2);
            if(gridMode)tile.addView(artwork,new LinearLayout.LayoutParams(-1,height));else tile.addView(artwork,new LinearLayout.LayoutParams(ui.dp(62),ui.dp(80)));artwork.setOnClickListener(v->{if(e.available)e.open.run();});artwork.setFocusable(e.available);
            LinearLayout info=ui.column();if(!gridMode)ui.pad(info,10,0,0,0);LinearLayout titleRow=ui.row();TextView name=visual.label(e.title,gridMode?13:15);titleRow.addView(name,new LinearLayout.LayoutParams(0,-2,1));FrameLayout more=ui.iconAction("more","Options : "+e.title,false,()->{});more.setOnClickListener(v->visual.menu(more,e.remove!=null?new String[]{reading.favorite(e.favoriteKey)?"Retirer des favoris":"Ajouter aux favoris","Ouvrir","Modifier la collection","Supprimer le téléchargement"}:new String[]{reading.favorite(e.favoriteKey)?"Retirer des favoris":"Ajouter aux favoris","Ouvrir","Modifier la collection"},option->{if(option==0){reading.toggle(e.favoriteKey);render();}else if(option==1&&e.available)e.open.run();else if(option==2){EditText input=new EditText(this);input.setSingleLine(true);input.setText(reading.collection(e.favoriteKey));input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});new LisbookDialog.Builder(this).setTitle("Collection").setMessage("Vide pour retirer la collection.").setView(input).setNegativeButton("Annuler",null).setPositiveButton("Enregistrer",(d,w)->{reading.collection(e.favoriteKey,input.getText().toString());render();}).show();}else if(option==3&&e.remove!=null)e.remove.run();}));titleRow.addView(more,new LinearLayout.LayoutParams(ui.dp(48),ui.dp(48)));info.addView(titleRow);TextView author=ui.text(e.author,11,MobileUi.MUTED,false);author.setMaxLines(1);author.setEllipsize(TextUtils.TruncateAt.END);info.addView(author);String group=reading.collection(e.favoriteKey);if(!group.isEmpty()){TextView label=ui.text(group,11,MobileUi.MUTED,false);label.setMaxLines(1);label.setEllipsize(TextUtils.TruncateAt.END);info.addView(label);}visual.progress(info,e.percent);if(gridMode)ui.add(tile,info,2);else tile.addView(info,new LinearLayout.LayoutParams(0,-2,1));if(!e.available)tile.setAlpha(.55f);if(gridMode){if(count%columns==0){row=ui.row();row.setGravity(Gravity.TOP);ui.add(itemPanel,row,12);}ui.weight(row,tile,count%columns==0?0:10);count++;}else ui.add(itemPanel,tile,12);}
        if(gridMode&&row!=null&&count%columns!=0)for(int i=count%columns;i<columns;i++)ui.weight(row,new View(this),10);
        previous.setVisibility(entries.size()>24?View.VISIBLE:View.GONE);next.setVisibility(entries.size()>24?View.VISIBLE:View.GONE);previous.setEnabled(page>0);next.setEnabled((page+1)*24<entries.size());
    }
    @Override protected void onStart(){super.onStart();visible=true;IntentFilter f=new IntentFilter(AudioService.STATE);if(Build.VERSION.SDK_INT>=33)registerReceiver(updates,f,AudioService.STATE_PERMISSION,null,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(updates,f,AudioService.STATE_PERMISSION,null);render();if(!offlineOnly||getIntent().getBooleanExtra("storage",false))reload(true);AudioService.requestState(this);handler.postDelayed(periodic,30000);handler.postDelayed(offlineRefresh,3000);}
    @Override protected void onStop(){visible=false;handler.removeCallbacks(periodic);handler.removeCallbacks(offlineRefresh);unregisterReceiver(updates);super.onStop();}
    @Override protected void onDestroy(){destroyed=true;worker.shutdown();super.onDestroy();}
}
