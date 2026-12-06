package org.lisbook.mobile;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import android.text.*;
import org.json.JSONObject;
import java.util.*;
import java.util.concurrent.*;

public final class LibraryActivity extends AppearanceActivity {
    private String tr(int id,Object... args){return AppLanguage.text(this,id,args);}
    private static final int MANAGED=51,REFERENCED=52,AUDIO=53;
    private static final int SHELF_BATCH=24;
    private static final String OFFLINE_BOOK="offline_book";
    // The shelf and its folder screen must serialize writes to the same index.
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private LibraryStore store;
    private LinearLayout rootPanel,itemPanel;private String offlineFingerprint="";private ReadingState reading;private DownloadStore downloads;private boolean favoritesOnly=false,offlineOnly=false;
    private TextView status, countLabel;
    private MobileUi ui;
    private EditorialUi editorial;
    private MobileUi.MiniPlayer mini;
    private LinearLayout chips;
    private String kindFilter="all",activeTab="Library",collectionFilter="";private TextView collectionLabel;
    private ScrollView scroll;
    private boolean openedPicker=false;
    private boolean storageView;
    private String offlineBook;
    private LinearLayout offlineChapters;
    private EditText search;
    private Button moreItems,refresh,retryIndex;
    private FrameLayout searchButton,gridButton,listButton;
    private boolean gridMode=true,recentSort=true;
    private TextView sortLabel;
    private List<LibraryStore.Item> items=new ArrayList<>();
    private Map<String,Boolean> online=new HashMap<>();
    private List<ShelfEntry> shelf=new ArrayList<>();
    private int renderedCount=0,columns=2;
    private boolean busy=false,destroyed=false,visible=false;
    private boolean indexLoaded=false;
    private final Runnable periodic=new Runnable(){public void run(){if(visible&&!busy&&!offlineOnly)reload(true);if(visible)handler.postDelayed(this,30000);}};
    private final Runnable offlineRefresh=new Runnable(){public void run(){if(visible&&itemPanel!=null&&search!=null){String current=downloads.list().toString()+new DocumentStore(LibraryActivity.this).list().toString();if(!current.equals(offlineFingerprint)){render();}handler.postDelayed(this,3000);}}};
    private final BroadcastReceiver updates=new BroadcastReceiver(){public void onReceive(Context c,Intent i){
        mini.update(i);
    }};
    private TextView text(String value,int size){return ui.text(value,size,ui.MUTED,false);}
    private Button button(String value,Runnable click){return ui.button(value,false,click);}
    private void switchTab(String tab){
        if(tab.equals("Library")||tab.equals("Listen")){activeTab="Library";kindFilter=tab.equals("Listen")?"audio":"all";paintChips();restartShelf();rebuildNav();return;}
        Intent intent=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("tab",tab);startActivity(intent);finish();
    }
    private LinearLayout outer,nav;
    private void rebuildNav(){LinearLayout previous=nav;nav=ui.nav(activeTab,this::switchTab);ui.placeNav(outer,previous,nav);}
    static void openOfflineBook(Context context,String book){
        if(DownloadStore.valid(book))context.startActivity(new Intent(context,LibraryActivity.class).putExtra(OFFLINE_BOOK,book));
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);store=new LibraryStore(this);ui=new MobileUi(this);editorial=new EditorialUi(this,ui);reading=new ReadingState(this);downloads=new DownloadStore(this);offlineOnly=getIntent().getBooleanExtra("offline",false);favoritesOnly=getIntent().getBooleanExtra("favorites",false);gridMode=getSharedPreferences("library-ui",MODE_PRIVATE).getBoolean("grid",true);
        String book=getIntent().getStringExtra(OFFLINE_BOOK);
        offlineBook=DownloadStore.valid(book)?book:null;
        storageView=getIntent().getBooleanExtra("storage",false);
        activeTab=getIntent().getStringExtra("tab");kindFilter="Listen".equals(activeTab)?"audio":"all";activeTab="Library";
        if(state!=null){activeTab=state.getString("tab",activeTab);kindFilter=state.getString("kind",kindFilter);openedPicker=state.getBoolean("openedPicker");offlineOnly=state.getBoolean("offlineOnly",offlineOnly);favoritesOnly=state.getBoolean("favoritesOnly",favoritesOnly);collectionFilter=state.getString("collectionFilter","");}
        outer=ui.mountPage(this);
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);outer.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=ui.column();ui.contentInsets(body,MobileUi.SPACE_3,MobileUi.SPACE_5);ui.content(scroll,body);
        status=ui.text("",13,ui.MUTED,false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        if(offlineBook!=null)initializeOfflineBook(body);
        else if(storageView)initializeStorage(body);
        else initializeShelf(body);
        mini=ui.new MiniPlayer(this::control);
        outer.addView(mini);
        if(offlineBook==null&&!storageView){
            rebuildNav();
            if(getIntent().getBooleanExtra("pick_audio",false)&&!openedPicker)handler.post(()->pick(AUDIO));
        }
    }
    private void initializeShelf(LinearLayout body){
        LinearLayout header=ui.screenHeader(tr(R.string.l10n_web_copy_my_library));
        searchButton=shelfAction("search",tr(R.string.l10n_android_library_search_library),this::toggleSearch);
        ui.action(header,searchButton,0);
        ui.action(header,shelfAction("more",tr(R.string.l10n_android_library_manage_library),this::showLibraryActions),MobileUi.SPACE_2);
        ui.pinHeader(scroll,header);
        search=new EditText(this);
        search.setSingleLine(true);
        search.setHint(tr(R.string.l10n_android_library_search_hint));
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        ui.styleInput(search);
        search.setVisibility(View.GONE);
        ui.add(body,search,MobileUi.SPACE_2);
        HorizontalScrollView filterScroll=new HorizontalScrollView(this);
        filterScroll.setHorizontalScrollBarEnabled(false);
        chips=ui.row();
        filterScroll.addView(chips);
        ui.add(body,filterScroll,MobileUi.SPACE_3);
        paintChips();
        collectionLabel=filterButton(collectionFilter.isEmpty()?tr(R.string.l10n_android_library_collections_picker):collectionFilter+" ▾",this::chooseCollection);
        sortLabel=filterButton(tr(R.string.l10n_android_library_recent_picker),()->editorial.menu(sortLabel,new String[]{tr(R.string.l10n_web_copy_last_activity),tr(R.string.l10n_web_copy_title_az)},i->{
            recentSort=i==0;
            sortLabel.setText(recentSort?tr(R.string.l10n_android_library_recent_picker):tr(R.string.l10n_android_library_title_picker));
            restartShelf();
        }));
        LinearLayout filters=ui.row();
        ui.weight(filters,collectionLabel,0);
        ui.weight(filters,sortLabel,MobileUi.SPACE_2);
        ui.add(body,filters,MobileUi.SPACE_3);

        LinearLayout toolbar=ui.row();
        countLabel=ui.text(tr(R.string.l10n_android_library_zero_items),13,ui.MUTED,true);
        toolbar.addView(countLabel,new LinearLayout.LayoutParams(0,-2,1));
        gridButton=shelfAction("grid",tr(R.string.l10n_web_copy_grid_view),()->setGrid(true));
        listButton=shelfAction("list",tr(R.string.l10n_web_copy_list_view),()->setGrid(false));
        paintViewMode();
        ui.action(toolbar,gridButton,MobileUi.SPACE_2);
        ui.action(toolbar,listButton,MobileUi.SPACE_2);
        ui.add(body,toolbar,MobileUi.SPACE_1);
        body.addView(ui.divider());
        ui.add(body,status,0);
        retryIndex=button(tr(R.string.l10n_android_library_retry_refresh),()->reload(true));
        retryIndex.setVisibility(View.GONE);
        ui.add(body,retryIndex,8);
        itemPanel=ui.column();ui.add(body,itemPanel,2);
        moreItems=button(tr(R.string.l10n_android_library_more),this::appendNextBatch);
        moreItems.setVisibility(View.GONE);
        ui.add(body,moreItems,12);
        scroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->{
            if(y>oldY&&body.getHeight()-y-scroll.getHeight()<=ui.dp(240))appendNextBatch();
        });
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){restartShelf();}public void afterTextChanged(Editable e){}});
    }
    private Button filterButton(String label,Runnable action){
        Button control=button(label,action);
        control.setBackground(ui.ripple(ui.SURFACE,MobileUi.CONTROL_RADIUS,0));
        control.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        return control;
    }
    private FrameLayout shelfAction(String icon,String label,Runnable action){
        return ui.plainIconAction(icon,label,false,action);
    }
    private void paintShelfAction(FrameLayout control,String icon,boolean selected){
        control.setSelected(selected);
        control.setBackground(ui.ripple(selected?ui.SOFT:Color.TRANSPARENT,MobileUi.CONTROL_RADIUS,0));
        control.removeAllViews();
        FrameLayout.LayoutParams glyph=new FrameLayout.LayoutParams(ui.dp(23),ui.dp(23),Gravity.CENTER);
        control.addView(ui.icon(icon,selected?ui.ACCENT:ui.INK,23),glyph);
    }
    private void pinDetailHeader(String heading){
        LinearLayout title=ui.screenHeader(heading);
        LinearLayout.LayoutParams backParams=new LinearLayout.LayoutParams(-2,-2);
        backParams.setMarginEnd(ui.dp(MobileUi.SPACE_2));
        title.addView(ui.plainBackAction(tr(R.string.l10n_web_reader_back_previous),this::finish),0,backParams);
        ui.pinHeader(scroll,title);
    }
    private void initializeStorage(LinearLayout body){
        pinDetailHeader(tr(R.string.l10n_android_settings_folders));

        ui.add(body,text(tr(R.string.l10n_android_library_originals),14),0);
        ui.add(body,ui.actionRow("folder",tr(R.string.l10n_web_copy_link_folder),tr(R.string.l10n_android_library_choose_existing),()->pick(REFERENCED)),MobileUi.SPACE_4);
        body.addView(ui.divider());
        ui.add(body,ui.actionRow("library",tr(R.string.l10n_android_library_create),tr(R.string.l10n_android_library_prepare),()->pick(MANAGED)),0);
        refresh=filterButton(tr(R.string.l10n_android_library_refresh_folders),()->reload(true));
        ui.add(body,refresh,MobileUi.SPACE_3);
        ui.add(body,status,MobileUi.SPACE_2);
        rootPanel=ui.column();
        ui.add(body,rootPanel,MobileUi.SPACE_2);
    }
    private void initializeOfflineBook(LinearLayout body){
        pinDetailHeader(tr(R.string.l10n_android_library_offline_chapters));
        ui.add(body,status,0);
        offlineChapters=ui.column();
        ui.add(body,offlineChapters,0);
    }
    private void toggleSearch(){
        boolean opening=search.getVisibility()!=View.VISIBLE;
        InputMethodManager keyboard=getSystemService(InputMethodManager.class);
        if(opening){
            search.setVisibility(View.VISIBLE);
            scroll.scrollTo(0,0);
            search.requestFocus();
            if(keyboard!=null)keyboard.showSoftInput(search,InputMethodManager.SHOW_IMPLICIT);
        }else{
            if(keyboard!=null)keyboard.hideSoftInputFromWindow(search.getWindowToken(),0);
            search.setText("");
            search.setVisibility(View.GONE);
            searchButton.requestFocus();
        }
        String label=opening?tr(R.string.l10n_android_library_close_search):tr(R.string.l10n_android_library_search_library);
        searchButton.setContentDescription(label);
        searchButton.setTooltipText(label);
        paintShelfAction(searchButton,opening?"close":"search",opening);
    }
    private void showLibraryActions(){
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_android_library_manage_library)).setItems(new String[]{
            tr(R.string.l10n_android_library_open_audio),tr(R.string.l10n_android_library_manage_folders),tr(R.string.l10n_android_library_refresh_index),tr(R.string.l10n_android_home_discover_books)
        },(d,i)->{
            switch(i){
                case 0:pick(AUDIO);break;
                case 1:startActivity(new Intent(this,LibraryActivity.class).putExtra("storage",true));break;
                case 2:reload(true);break;
                case 3:startActivity(new Intent(this,DiscoverActivity.class));break;
            }
        }).setNegativeButton(tr(R.string.l10n_common_cancel),null).show();
    }
    private void chooseCollection(){
        List<String> names=new ArrayList<>();
        names.add(tr(R.string.l10n_android_library_all_collections));
        names.addAll(reading.collections());
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_android_library_collections)).setItems(names.toArray(new String[0]),(d,i)->{
            collectionFilter=i==0?"":names.get(i);
            collectionLabel.setText(names.get(i)+" ▾");
            restartShelf();
        }).show();
    }
    @Override protected void onSaveInstanceState(Bundle state){state.putString("tab",activeTab);state.putString("kind",kindFilter);state.putBoolean("openedPicker",openedPicker);state.putBoolean("offlineOnly",offlineOnly);state.putBoolean("favoritesOnly",favoritesOnly);state.putString("collectionFilter",collectionFilter);super.onSaveInstanceState(state);}
    private void paintChips(){
        if(chips==null)return;chips.removeAllViews();
        for(String[] spec:new String[][]{{tr(R.string.l10n_web_copy_all),"all","library"},{"Audio","audio","audio"},{"EPUB","epub","book"},{"PDF","pdf","pdf"},{tr(R.string.l10n_navigation_favorites),"favorites","heart"},{tr(R.string.l10n_android_library_downloaded),"offline","download"},{tr(R.string.l10n_web_copy_video),"video","video"}}){
            String key=spec[1];boolean selected=key.equals("favorites")?favoritesOnly:key.equals("offline")?offlineOnly:!favoritesOnly&&!offlineOnly&&key.equals(kindFilter);
            LinearLayout chip=ui.row();ui.pad(chip,12,0,12,0);chip.setBackground(ui.ripple(selected?ui.ACCENT:ui.SURFACE,24,selected?0:ui.LINE));chip.addView(ui.icon(spec[2],selected?ui.DARK:ui.MUTED,18));TextView t=ui.text(spec[0],12,selected?ui.DARK:ui.INK,true);ui.pad(t,6,0,0,0);chip.addView(t);chip.setSelected(selected);chip.setFocusable(true);chip.setContentDescription(spec[0]+(selected?", sélectionné":""));chip.setOnClickListener(v->{offlineOnly=key.equals("offline");favoritesOnly=key.equals("favorites");kindFilter=offlineOnly||favoritesOnly?"all":key;paintChips();restartShelf();if(!offlineOnly&&!busy)reload(false);});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,ui.dp(48));lp.rightMargin=ui.dp(8);chips.addView(chip,lp);
        }
    }
    private void setGrid(boolean mode){
        if(gridMode==mode)return;
        gridMode=mode;
        getSharedPreferences("library-ui",MODE_PRIVATE).edit().putBoolean("grid",mode).apply();
        paintViewMode();
        render();
    }
    private void paintViewMode(){
        paintShelfAction(gridButton,"grid",gridMode);
        paintShelfAction(listButton,"list",!gridMode);
    }
    private void control(String action){try{startService(new Intent(this,AudioService.class).setAction(action));}catch(Exception e){status.setText(tr(R.string.l10n_android_components_audio_unavailable));}}
    private void pick(int code){
        if(destroyed||busy&&code!=AUDIO)return;
        Intent intent=new Intent(code==AUDIO?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if(code==AUDIO){intent.setType("audio/*");intent.addCategory(Intent.CATEGORY_OPENABLE);}
        if(code==MANAGED)intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try{
            startActivityForResult(intent,code);
            if(code==AUDIO)openedPicker=true;
        }catch(Exception e){status.setText(tr(R.string.l10n_android_library_picker_unavailable));}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();if(!"content".equals(uri.getScheme()))return;
        int flags=data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if(request!=MANAGED)flags &= Intent.FLAG_GRANT_READ_URI_PERMISSION;
        try{getContentResolver().takePersistableUriPermission(uri,flags);}catch(Exception e){status.setText(tr(R.string.l10n_android_library_permission_unavailable));return;}
        if(request==AUDIO){String name=tr(R.string.l10n_android_library_local_audio);try(android.database.Cursor c=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst()&&c.getString(0)!=null)name=c.getString(0);}catch(Exception ignored){}play(uri,name);return;}
        if(request!=MANAGED&&request!=REFERENCED)return;
        busy=true;status.setText(tr(R.string.l10n_android_library_preparing));
        worker.execute(()->{String message;try{store.register(uri,request==MANAGED);message=tr(R.string.l10n_android_library_folder_saved);}catch(Exception e){message=tr(R.string.l10n_android_library_prepare_error,"error",e.getMessage());}
            final String m=message;runOnUiThread(()->{if(destroyed)return;busy=false;status.setText(m);reload(true);});});
    }
    private void play(Uri uri,String name){
        try{startForegroundService(new Intent(this,AudioService.class).setAction(AudioService.OPEN).setData(uri).putExtra("title",name));status.setText(tr(R.string.l10n_android_library_opening,"name",name));}
        catch(Exception e){status.setText("Unable to start playback: "+e.getClass().getSimpleName());}
    }
    private void open(LibraryStore.Item item){
        Uri uri=Uri.parse(item.uri);
        if(item.kind.equals("audio")){play(uri,item.name);return;}
        if(item.kind.equals("pdf")||item.kind.equals("epub")){MainActivity.openLinked(this,item);return;}
        String type=item.kind.equals("pdf")?"application/pdf":item.kind.equals("epub")?"application/epub+zip":item.mime.startsWith("video/")?item.mime:"video/*";
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_android_library_open_external)).setMessage(tr(R.string.l10n_android_library_external_warning)).setNegativeButton(tr(R.string.l10n_common_cancel),null).setPositiveButton(tr(R.string.l10n_android_library_choose_player),(d,w)->{
            try{Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(i,tr(R.string.l10n_android_library_open_file)));}catch(Exception e){status.setText(tr(R.string.l10n_android_library_no_player));}
        }).show();
    }
    private void reload(boolean scan){
        if(busy||destroyed)return;
        busy=true;
        if(refresh!=null)refresh.setEnabled(false);
        if(retryIndex!=null)retryIndex.setEnabled(false);
        status.setText(scan?tr(R.string.l10n_android_library_checking_folders):tr(R.string.l10n_android_library_loading_index));
        worker.execute(()->{
            List<LibraryStore.Root> roots=Collections.emptyList();
            List<LibraryStore.Item> result=Collections.emptyList();
            Map<String,Boolean> availability=new HashMap<>();
            int failed=0;
            boolean loaded=false;
            try{
                roots=store.roots();
                for(LibraryStore.Root root:roots){
                    boolean available=store.online(root);
                    availability.put(root.uri,available);
                    if(scan&&available){
                        try{store.scan(root);}catch(Exception e){failed++;}
                    }
                }
                if(!storageView)result=store.items();
                loaded=true;
            }catch(Exception e){android.util.Log.w("LisbookLibrary","Index refresh failed",e);}
            final List<LibraryStore.Root> updatedRoots=roots;
            final List<LibraryStore.Item> updatedItems=result;
            final int errors=failed;
            final boolean complete=loaded;
            runOnUiThread(()->{
                if(destroyed)return;
                busy=false;
                if(refresh!=null)refresh.setEnabled(true);
                if(retryIndex!=null){
                    retryIndex.setEnabled(true);
                    retryIndex.setVisibility(!complete||errors>0?View.VISIBLE:View.GONE);
                }
                if(!complete){
                    status.setText(indexLoaded?tr(R.string.l10n_android_library_refresh_failed):tr(R.string.l10n_android_library_index_unavailable));
                    return;
                }
                items=updatedItems;
                online=availability;
                indexLoaded=true;
                status.setText(errors==0?"":(errors==1?"1 erreur de lecture":errors+" erreurs de lecture")+" · index conservé");
                if(storageView){
                    showStorageRoots(updatedRoots);
                }else{
                    render(true);
                }
            });
        });
    }
    private void showStorageRoots(List<LibraryStore.Root> roots){
        rootPanel.removeAllViews();
        if(roots.isEmpty()){
            ui.add(rootPanel,ui.emptyState("folder",tr(R.string.l10n_android_library_no_linked),""),8);
            return;
        }
        ui.add(rootPanel,ui.sectionTitle(tr(R.string.l10n_android_library_authorized)),8);
        for(LibraryStore.Root root:roots){
            LinearLayout line=ui.row();
            ui.pad(line,0,8,0,8);
            line.addView(ui.icon("folder",ui.ACCENT,24));
            LinearLayout labels=ui.column();
            ui.pad(labels,10,0,8,0);
            TextView name=ui.heading(root.name,15);
            name.setMaxLines(2);
            labels.addView(name);
            String mode="managed".equals(root.mode)?tr(R.string.l10n_android_library_managed):tr(R.string.l10n_web_storage_linked);
            String availability=Boolean.TRUE.equals(online.get(root.uri))?tr(R.string.l10n_web_storage_available):tr(R.string.l10n_web_storage_unavailable);
            ui.add(labels,text(mode+" · "+availability,12),4);
            line.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            Button unlink=button(tr(R.string.l10n_android_library_unlink),()->new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_android_library_unlink_prompt))
                .setMessage(tr(R.string.l10n_android_library_unlink_warning))
                .setNegativeButton(tr(R.string.l10n_common_cancel),null).setPositiveButton(tr(R.string.l10n_android_library_unlink),(d,w)->{
                    if(busy)return;
                    busy=true;
                    worker.execute(()->{
                        try{store.unlink(root);}
                        finally{runOnUiThread(()->{if(!destroyed){busy=false;reload(false);}});}
                    });
                }).show());
            unlink.setBackground(ui.ripple(Color.TRANSPARENT,12,0));
            unlink.setContentDescription(tr(R.string.l10n_android_library_unlink_named,"name",root.name));
            line.addView(unlink);
            ui.add(rootPanel,line,MobileUi.SPACE_1);
            rootPanel.addView(ui.divider());
        }
    }
    private static final class ShelfEntry {
        String title,author,kind,bookId="",cover="",documentKey="",documentItem="",favoriteKey,linkedUri="",collection="";boolean available=true;int percent=-1,rank=9999;Runnable open,remove;
        ShelfEntry(String t,String a,String k,String key){title=t;author=a;kind=k;favoriteKey=key;}
        boolean displaysSame(ShelfEntry next){
            return title.equals(next.title)&&author.equals(next.author)&&kind.equals(next.kind)
                &&bookId.equals(next.bookId)&&cover.equals(next.cover)&&documentKey.equals(next.documentKey)
                &&documentItem.equals(next.documentItem)&&favoriteKey.equals(next.favoriteKey)
                &&linkedUri.equals(next.linkedUri)&&collection.equals(next.collection)&&available==next.available
                &&percent==next.percent&&(remove==null)==(next.remove==null);
        }
    }
    private void renderOfflineBook(){
        List<JSONObject> chapters=new ArrayList<>();
        for(JSONObject chapter:downloads.list()){
            if(offlineBook.equals(chapter.optString("book")))chapters.add(chapter);
        }
        offlineChapters.removeAllViews();
        if(chapters.isEmpty()){
            ui.add(offlineChapters,ui.emptyState("download",tr(R.string.l10n_android_library_no_chapters),""),8);
            return;
        }

        JSONObject first=chapters.get(0);
        String title=first.optString("bookTitle",tr(R.string.l10n_web_copy_audiobook));
        LinearLayout summary=ui.row();
        summary.setBackground(editorial.gradient());
        ui.pad(summary,12,12,12,12);
        summary.addView(editorial.cover(title,"audio",offlineBook,first.optString("cover"),false),
            new LinearLayout.LayoutParams(ui.dp(76),ui.dp(76)));
        LinearLayout labels=ui.column();
        ui.pad(labels,12,0,0,0);
        labels.addView(ui.heading(title,22));
        String author=first.optString("author");
        if(!author.isEmpty())ui.add(labels,text(author,13),4);
        ui.add(labels,text((chapters.size()==1?tr(R.string.l10n_android_library_download_count_one,"count",chapters.size()):tr(R.string.l10n_android_library_download_count_many,"count",chapters.size())),12),6);
        summary.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        ui.add(offlineChapters,summary,8);

        for(JSONObject chapter:chapters){
            String number=chapter.optString("number");
            String name=chapter.optString("title",tr(R.string.l10n_web_copy_chapter_number,"number",number));
            LinearLayout row=ui.row();
            LinearLayout listen=ui.row();
            listen.setMinimumHeight(ui.dp(56));
            listen.setBackground(ui.ripple(android.graphics.Color.TRANSPARENT,14,0));
            ui.pad(listen,12,4,8,4);
            listen.addView(ui.icon("play",ui.ACCENT,22));
            TextView label=ui.text(number+". "+name,15,ui.INK,true);
            ui.pad(label,12,0,0,0);
            listen.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            listen.setContentDescription(tr(R.string.l10n_android_library_listen_named,"name",name));
            listen.setFocusable(true);
            listen.setOnClickListener(view->playOfflineChapter(chapter,title,name));
            row.addView(listen,new LinearLayout.LayoutParams(0,-2,1));
            ui.action(row,ui.plainIconAction("trash",tr(R.string.l10n_android_library_delete_named,"name",name),false,()->removeOfflineChapter(number,name)),0);
            ui.add(offlineChapters,row,MobileUi.SPACE_1);
            offlineChapters.addView(ui.divider());
        }
    }
    private void playOfflineChapter(JSONObject chapter,String bookTitle,String name){
        String number=chapter.optString("number");
        if(!downloads.saved(offlineBook,number)){
            status.setText(tr(R.string.l10n_android_library_chapter_missing));
            renderOfflineBook();
            return;
        }
        try{
            startForegroundService(new Intent(this,AudioService.class).setAction(AudioService.OPEN)
                .setData(downloads.uri(offlineBook,number)).putExtra("title",bookTitle+" · "+name)
                .putExtra("book_id",offlineBook).putExtra("chapter_number",number)
                .putExtra("cover_url",chapter.optString("cover")).putExtra("offline_only",true));
            status.setText("");
            startActivity(new Intent(this,PlayerActivity.class));
        }catch(Exception e){status.setText(tr(R.string.l10n_android_library_offline_failed));}
    }
    private void removeOfflineChapter(String number,String name){
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_android_library_delete_chapter)).setMessage(name)
            .setNegativeButton(tr(R.string.l10n_common_cancel),null).setPositiveButton(tr(R.string.l10n_web_library_delete),(d,w)->worker.execute(()->{
                try{
                    downloads.remove(offlineBook,number);
                    runOnUiThread(()->{if(!destroyed){status.setText("");renderOfflineBook();}});
                }catch(Exception e){runOnUiThread(()->{if(!destroyed)status.setText(tr(R.string.l10n_android_library_delete_failed));});}
            })).show();
    }
    private boolean matches(ShelfEntry e,String query){
        e.collection=reading.collection(e.favoriteKey);
        return (kindFilter.equals("all")||kindFilter.equals(e.kind))&&(!favoritesOnly||reading.favorite(e.favoriteKey))
            &&(collectionFilter.isEmpty()||collectionFilter.equalsIgnoreCase(e.collection))
            &&(e.title+" "+e.author+" "+e.collection).toLowerCase(Locale.ROOT).contains(query);
    }
    private void render(){render(false);}
    private void render(boolean reuseTiles){
        if(itemPanel==null||search==null||moreItems==null)return;String q=search.getText().toString().toLowerCase(Locale.ROOT).trim();List<ShelfEntry> entries=new ArrayList<>();List<org.json.JSONObject> audio=downloads.list();DocumentStore docs=new DocumentStore(this);List<org.json.JSONObject> documents=docs.list();offlineFingerprint=audio.toString()+documents.toString();
        Map<String,Integer> recent=new HashMap<>();int ix=0;for(org.json.JSONObject o:reading.recent()){Uri uri=Uri.parse(o.optString("uri"));recent.putIfAbsent(ReadingState.key(uri),ix++);}for(String key:reading.documents())recent.putIfAbsent("ebook:"+key,ix++);
        Map<String,List<org.json.JSONObject>> groups=new LinkedHashMap<>();for(org.json.JSONObject o:audio)groups.computeIfAbsent(o.optString("book"),k->new ArrayList<>()).add(o);
        for(Map.Entry<String,List<org.json.JSONObject>> group:groups.entrySet()){String id=group.getKey();List<org.json.JSONObject> chapters=group.getValue();org.json.JSONObject first=chapters.get(0);ShelfEntry e=new ShelfEntry(first.optString("bookTitle"),first.optString("author"),"audio","book:"+id);e.bookId=id;e.cover=first.optString("cover");e.open=()->openOfflineBook(this,id);e.rank=recent.getOrDefault(e.favoriteKey,9999);for(org.json.JSONObject o:reading.recent()){Uri uri=Uri.parse(o.optString("uri"));if(ReadingState.key(uri).equals(e.favoriteKey)){e.percent=editorial.percent(uri.toString());break;}}if(matches(e,q))entries.add(e);}
        for(org.json.JSONObject o:documents){String key=o.optString("key");ShelfEntry e=new ShelfEntry(o.optString("title"),o.optString("author"),o.optString("kind"),"ebook:"+key);e.documentKey=key;e.documentItem=o.optString("item");e.rank=recent.getOrDefault(e.favoriteKey,9999);e.open=()->EbookActivity.open(this,key);e.remove=()->new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_android_library_delete_book)).setNegativeButton(tr(R.string.l10n_common_cancel),null).setPositiveButton(tr(R.string.l10n_web_library_delete),(d,w)->worker.execute(()->{try{docs.remove(key);runOnUiThread(()->{if(!destroyed)render();});}catch(Exception ex){runOnUiThread(()->{if(!destroyed)status.setText(tr(R.string.l10n_android_library_delete_failed_short));});}})).show();if(matches(e,q))entries.add(e);}
        if(!offlineOnly)for(LibraryStore.Item item:items){ShelfEntry e=new ShelfEntry(LinkedDocuments.title(item.name),tr(R.string.l10n_android_library_local_file),item.kind,item.uri);e.linkedUri=item.uri;e.available=item.available&&Boolean.TRUE.equals(online.get(item.root));e.open=()->open(item);e.rank=recent.getOrDefault("ebook:"+LinkedDocuments.key(item.uri),recent.getOrDefault(e.favoriteKey,9999));if(e.kind.equals("audio"))e.percent=editorial.percent(item.uri);if(matches(e,q))entries.add(e);}
        Comparator<ShelfEntry> byTitle=Comparator.comparing(e->e.title.toLowerCase(Locale.ROOT));entries.sort(recentSort?Comparator.comparingInt((ShelfEntry e)->e.rank).thenComparing(byTitle):byTitle);
        countLabel.setText((entries.size()==1?tr(R.string.l10n_android_library_item_count_one,"count",entries.size()):tr(R.string.l10n_android_library_item_count_many,"count",entries.size())));
        int width=ui.contentWidth();
        int newColumns=width>=840?5:width>=600?4:width>=450?3:2;
        if(reuseTiles&&columns==newColumns&&keepRenderedTiles(entries))return;
        columns=newColumns;
        shelf=entries;
        int retainedCount=renderedCount;
        renderedCount=0;
        itemPanel.removeAllViews();
        if(entries.isEmpty()){
            showEmptyShelf(q);
            moreItems.setVisibility(View.GONE);
            return;
        }
        int remainingRows=gridMode?(retainedCount+columns-1)/columns:retainedCount;
        int retainedItems=remainingRows*(gridMode?columns:1);
        appendTiles(Math.max(batchSize(),retainedItems));
    }
    private boolean keepRenderedTiles(List<ShelfEntry> entries){
        if(renderedCount>entries.size()||itemPanel.getChildCount()==0)return false;
        if(renderedCount<entries.size()&&(renderedCount==0||gridMode&&renderedCount%columns!=0))return false;
        for(int i=0;i<renderedCount;i++)if(!shelf.get(i).displaysSame(entries.get(i)))return false;
        for(int i=0;i<renderedCount;i++){
            ShelfEntry current=shelf.get(i);
            ShelfEntry next=entries.get(i);
            // Keep the displayed view and refresh the closures it already refers to.
            current.open=next.open;
            current.remove=next.remove;
            entries.set(i,current);
        }
        shelf=entries;
        moreItems.setVisibility(renderedCount<shelf.size()?View.VISIBLE:View.GONE);
        return true;
    }
    private void restartShelf(){
        renderedCount=0;
        render();
        scroll.scrollTo(0,0);
    }
    private int batchSize(){return gridMode?(SHELF_BATCH+columns-1)/columns*columns:SHELF_BATCH;}
    private void appendNextBatch(){
        if(renderedCount<shelf.size())appendTiles(renderedCount+batchSize());
    }
    private void appendTiles(int limit){
        int end=Math.min(limit,shelf.size());
        LinearLayout row=null;
        for(int i=renderedCount;i<end;i++){
            LinearLayout tile=shelfTile(shelf.get(i));
            if(!gridMode){
                if(i>0)itemPanel.addView(ui.divider());
                ui.add(itemPanel,tile,MobileUi.SPACE_1);
                continue;
            }
            if(i%columns==0){
                row=ui.row();
                row.setGravity(Gravity.TOP);
                ui.add(itemPanel,row,14);
            }
            ui.weight(row,tile,i%columns==0?0:10);
        }
        if(row!=null&&end%columns!=0){
            for(int i=end%columns;i<columns;i++)ui.weight(row,new View(this),10);
        }
        renderedCount=end;
        moreItems.setVisibility(renderedCount<shelf.size()?View.VISIBLE:View.GONE);
    }
    private void showEmptyShelf(String query){
        boolean filtered=!query.isEmpty()||!collectionFilter.isEmpty()||!"all".equals(kindFilter);
        String title=favoritesOnly?tr(R.string.l10n_android_library_no_favorites):offlineOnly?tr(R.string.l10n_android_library_no_downloads):filtered?tr(R.string.l10n_android_library_no_results):tr(R.string.l10n_android_library_empty_title);
        String detail=favoritesOnly?tr(R.string.l10n_android_library_empty_favorites)
            :offlineOnly?tr(R.string.l10n_android_library_empty_downloads)
            :filtered?tr(R.string.l10n_android_library_empty_search)
            :tr(R.string.l10n_android_library_empty_library);
        LinearLayout empty=ui.emptyState(favoritesOnly?"heart":offlineOnly?"download":"library",title,detail);
        ui.boundedAction(empty,ui.button(tr(R.string.l10n_android_home_discover_books),true,()->startActivity(new Intent(this,DiscoverActivity.class))),18);
        if(!favoritesOnly&&!offlineOnly)ui.boundedAction(empty,ui.button(tr(R.string.l10n_web_copy_link_folder),false,()->pick(REFERENCED)),8);
        ui.add(itemPanel,empty,12);
    }
    private LinearLayout shelfTile(ShelfEntry entry){
        LinearLayout tile=gridMode?ui.column():ui.row();
        FrameLayout artwork=DocumentStore.key(entry.documentKey)
            ?editorial.documentCover(entry.title,entry.kind,entry.documentItem,entry.documentKey,false)
            :editorial.cover(entry.title,entry.kind,entry.bookId,entry.cover,false);
        if(!entry.linkedUri.isEmpty()&&(entry.kind.equals("pdf")||entry.kind.equals("epub"))){
            LinkedDocuments.cover(this,artwork,entry.linkedUri,entry.kind);
        }
        String icon,format;
        switch(entry.kind){
            case "audio":icon="audio";format="Audio";break;
            case "pdf":icon="pdf";format="PDF";break;
            case "video":icon="video";format=tr(R.string.l10n_web_copy_video);break;
            default:icon="book";format="EPUB";break;
        }
        if(gridMode){
            FrameLayout mark=new FrameLayout(this);
            mark.setBackground(ui.shape(ui.BG,8,0));
            FrameLayout.LayoutParams glyph=new FrameLayout.LayoutParams(ui.dp(16),ui.dp(16),Gravity.CENTER);
            mark.addView(ui.icon(icon,ui.ACCENT,16),glyph);
            FrameLayout.LayoutParams badge=new FrameLayout.LayoutParams(ui.dp(26),ui.dp(26),Gravity.TOP|Gravity.END);
            badge.setMargins(ui.dp(4),ui.dp(6),ui.dp(6),0);
            artwork.addView(mark,badge);
            int width=ui.dp(Math.max(84,(ui.contentWidth()-(ui.rail()?48:32)-(columns-1)*10)/columns));
            tile.addView(artwork,new LinearLayout.LayoutParams(-1,width*3/2));
        }else{
            ui.pad(tile,0,8,0,8);
            tile.addView(artwork,new LinearLayout.LayoutParams(ui.dp(56),ui.dp(76)));
        }
        artwork.setContentDescription(entry.title+" · "+format);
        if(entry.available){
            artwork.setOnClickListener(v->entry.open.run());
            artwork.setFocusable(true);
        }else{
            tile.setAlpha(.65f);
        }

        LinearLayout info=ui.column();
        if(!gridMode)ui.pad(info,12,0,0,0);
        LinearLayout titleRow=ui.row();
        titleRow.addView(editorial.label(entry.title,gridMode?14:16),new LinearLayout.LayoutParams(0,-2,1));
        FrameLayout more=ui.plainIconAction("more",tr(R.string.l10n_web_library_options,"title",entry.title),false,()->{});
        more.setOnClickListener(v->showShelfOptions(more,entry));
        titleRow.addView(more,new LinearLayout.LayoutParams(ui.dp(48),ui.dp(48)));
        info.addView(titleRow);
        String author=entry.author.isEmpty()?format:entry.author+" · "+format;
        TextView meta=text(author,12);
        meta.setMaxLines(1);
        meta.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(meta);
        if(!entry.collection.isEmpty()){
            TextView label=text(entry.collection,11);
            label.setMaxLines(1);
            label.setEllipsize(TextUtils.TruncateAt.END);
            ui.add(info,label,3);
        }
        editorial.progress(info,entry.percent);
        if(gridMode)ui.add(tile,info,2);
        else tile.addView(info,new LinearLayout.LayoutParams(0,-2,1));
        return tile;
    }
    private void showShelfOptions(View anchor,ShelfEntry entry){
        String favorite=reading.favorite(entry.favoriteKey)?tr(R.string.l10n_web_library_unfavorite):tr(R.string.l10n_web_library_favorite);
        String[] actions=entry.remove==null?new String[]{favorite,tr(R.string.l10n_android_library_open),tr(R.string.l10n_web_library_edit_collection)}
            :new String[]{favorite,tr(R.string.l10n_android_library_open),tr(R.string.l10n_web_library_edit_collection),tr(R.string.l10n_android_library_delete_download)};
        editorial.menu(anchor,actions,option->{
            if(option==0){
                reading.toggle(entry.favoriteKey);
                render();
            }else if(option==1&&entry.available){
                entry.open.run();
            }else if(option==2){
                EditText input=new EditText(this);
                input.setSingleLine(true);
                input.setText(reading.collection(entry.favoriteKey));
                input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});
                new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_web_copy_collection)).setMessage(tr(R.string.l10n_android_library_collection_hint)).setView(input)
                    .setNegativeButton(tr(R.string.l10n_common_cancel),null).setPositiveButton(tr(R.string.l10n_web_copy_save),(d,w)->{
                        reading.collection(entry.favoriteKey,input.getText().toString());
                        render();
                    }).show();
            }else if(option==3&&entry.remove!=null){
                entry.remove.run();
            }
        });
    }
    @Override protected void onStart(){
        super.onStart();
        visible=true;
        IntentFilter filter=new IntentFilter(AudioService.STATE);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(updates,filter,AudioService.STATE_PERMISSION,null,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(updates,filter,AudioService.STATE_PERMISSION,null);
        AudioService.requestState(this);
        if(offlineBook!=null){renderOfflineBook();return;}
        render(true);
        if(!offlineOnly||storageView)reload(true);
        handler.postDelayed(periodic,30000);
        handler.postDelayed(offlineRefresh,3000);
    }
    @Override protected void onStop(){visible=false;handler.removeCallbacks(periodic);handler.removeCallbacks(offlineRefresh);unregisterReceiver(updates);super.onStop();}
    @Override protected void onDestroy(){destroyed=true;super.onDestroy();}
    @Override public void onBackPressed(){
        if(search!=null&&search.getVisibility()==View.VISIBLE)toggleSearch();
        else super.onBackPressed();
    }
}
