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
    private String kindFilter="all",activeTab="Library";
    private ScrollView scroll;
    private boolean openedPicker=false;
    private EditText search;
    private Button next,previous,refresh;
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
    private void rebuildNav(){if(nav!=null)outer.removeView(nav);nav=ui.nav(activeTab,this::switchTab);outer.addView(nav);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);store=new LibraryStore(this);ui=new MobileUi(this);reading=new ReadingState(this);downloads=new DownloadStore(this);offlineOnly=getIntent().getBooleanExtra("offline",false);favoritesOnly=getIntent().getBooleanExtra("favorites",false);
        activeTab=getIntent().getStringExtra("tab");kindFilter="Listen".equals(activeTab)?"audio":"all";activeTab="Library";
        if(state!=null){activeTab=state.getString("tab",activeTab);kindFilter=state.getString("kind",kindFilter);openedPicker=state.getBoolean("openedPicker");offlineOnly=state.getBoolean("offlineOnly",offlineOnly);favoritesOnly=state.getBoolean("favoritesOnly",favoritesOnly);}
        outer=ui.column();outer.setBackgroundColor(MobileUi.BG);setContentView(outer);ui.systemInsets(outer);
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);outer.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=ui.column();ui.pad(body,20,20,20,20);scroll.addView(body);
        LinearLayout heading=ui.row();heading.addView(ui.tileIcon("library",MobileUi.ACCENT,40));LinearLayout labels=ui.column();ui.pad(labels,12,0,0,0);labels.addView(ui.text("YOUR KNOWLEDGE SPACE",10,MobileUi.ACCENT,true));ui.add(labels,ui.heading("My library",28),5);heading.addView(labels,new LinearLayout.LayoutParams(0,-2,1));body.addView(heading);
        ui.add(body,ui.text("Your files, organized and ready whenever you are.",14,MobileUi.MUTED,false),12);
        ui.add(body,ui.button("Open audio file",true,()->pick(AUDIO)),18);
        viewTabs=ui.row();ui.add(body,viewTabs,8);paintViews();
        locationSection=ui.column();locationSection.setBackground(ui.shape(MobileUi.SURFACE,18,MobileUi.LINE));ui.pad(locationSection,14,12,14,14);
        LinearLayout storageHeader=ui.row();storageHeader.addView(ui.icon("folder",MobileUi.ACCENT,22));TextView storageTitle=ui.heading("Storage locations",15);ui.pad(storageTitle,10,0,0,0);storageHeader.addView(storageTitle,new LinearLayout.LayoutParams(0,-2,1));Button manage=button("Manage",()->{boolean show=rootPanel.getVisibility()!=View.VISIBLE;rootPanel.setVisibility(show?View.VISIBLE:View.GONE);});storageHeader.addView(manage,new LinearLayout.LayoutParams(-2,ui.dp(48)));locationSection.addView(storageHeader);
        rootPanel=ui.column();rootPanel.setVisibility(View.GONE);locationSection.addView(rootPanel);
        ui.add(body,locationSection,12);
        LinearLayout browseHeader=ui.row();browseHeader.addView(ui.heading("Browse files",22),new LinearLayout.LayoutParams(0,-2,1));refresh=button("Refresh",()->reload(true));browseHeader.addView(refresh);ui.add(body,browseHeader,24);
        search=new EditText(this);search.setSingleLine(true);search.setHint("Search your library");search.setTextColor(MobileUi.INK);search.setHintTextColor(MobileUi.MUTED);search.setTextSize(15);search.setBackground(ui.shape(MobileUi.ELEVATED,14,MobileUi.LINE));ui.pad(search,16,14,16,14);search.setMinHeight(ui.dp(52));search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);ui.add(body,search,10);
        HorizontalScrollView filterScroll=new HorizontalScrollView(this);filterScroll.setHorizontalScrollBarEnabled(false);chips=ui.row();filterScroll.addView(chips);ui.add(body,filterScroll,12);paintChips();
        countLabel=ui.text("",12,MobileUi.MUTED,false);ui.add(body,countLabel,16);
        status=ui.text(offlineOnly?"Saved on this device":"Loading your library…",12,MobileUi.MUTED,false);ui.add(body,status,6);
        offlinePanel=ui.column();ui.add(body,offlinePanel,8);itemPanel=ui.column();ui.add(body,itemPanel,8);
        previous=button("Previous",()->{page--;render();});next=button("Next",()->{page++;render();});pair(body,previous,next);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){page=0;render();}public void afterTextChanged(Editable e){}});
        mini=ui.new MiniPlayer(this::control);outer.addView(mini);rebuildNav();
        if(getIntent().getBooleanExtra("pick_audio",false)&&!openedPicker){openedPicker=true;handler.post(()->pick(AUDIO));}
    }
    @Override protected void onSaveInstanceState(Bundle state){state.putString("tab",activeTab);state.putString("kind",kindFilter);state.putBoolean("openedPicker",openedPicker);state.putBoolean("offlineOnly",offlineOnly);state.putBoolean("favoritesOnly",favoritesOnly);super.onSaveInstanceState(state);}
    private void paintChips(){
        if(chips==null)return;chips.removeAllViews();
        for(String[] spec:new String[][]{{"All","all"},{"Audio","audio"},{"Video","video"},{"PDF","pdf"},{"EPUB","epub"}}){
            boolean selected=spec[1].equals(kindFilter);TextView chip=ui.text(spec[0],13,selected?MobileUi.DARK:MobileUi.MUTED,true);chip.setGravity(Gravity.CENTER);ui.pad(chip,16,0,16,0);chip.setBackground(ui.ripple(selected?MobileUi.ACCENT:MobileUi.SURFACE,24,selected?0:MobileUi.LINE));chip.setSelected(selected);chip.setFocusable(true);chip.setContentDescription(spec[0]+(selected?", selected":""));chip.setOnClickListener(v->{kindFilter=spec[1];page=0;paintChips();render();});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,ui.dp(48));lp.rightMargin=ui.dp(8);chips.addView(chip,lp);
        }
    }
    private void control(String action){try{startService(new Intent(this,AudioService.class).setAction(action));}catch(Exception e){status.setText("Playback service unavailable");}}
    private void pick(int code){
        if(busy)return;
        Intent intent=new Intent(code==AUDIO?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if(code==AUDIO){intent.setType("audio/*");intent.addCategory(Intent.CATEGORY_OPENABLE);}
        if(code==MANAGED)intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try{startActivityForResult(intent,code);}catch(Exception e){status.setText("No document picker available");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();if(!"content".equals(uri.getScheme()))return;
        int flags=data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if(request!=MANAGED)flags &= Intent.FLAG_GRANT_READ_URI_PERMISSION;
        try{getContentResolver().takePersistableUriPermission(uri,flags);}catch(Exception e){status.setText("Persistent permission unavailable. Select another local provider.");return;}
        if(request==AUDIO){String name="Local audiobook";try(android.database.Cursor c=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst()&&c.getString(0)!=null)name=c.getString(0);}catch(Exception ignored){}play(uri,name);return;}
        if(request!=MANAGED&&request!=REFERENCED)return;
        busy=true;status.setText("Preparing authorized folder…");
        worker.execute(()->{String message;try{store.register(uri,request==MANAGED);message="Folder saved";}catch(Exception e){message="Folder setup failed: "+e.getMessage();}
            final String m=message;runOnUiThread(()->{if(destroyed)return;busy=false;status.setText(m);reload(true);});});
    }
    private void play(Uri uri,String name){
        try{startForegroundService(new Intent(this,AudioService.class).setAction(AudioService.OPEN).setData(uri).putExtra("title",name));status.setText("Opening "+name);}
        catch(Exception e){status.setText("Unable to start playback: "+e.getClass().getSimpleName());}
    }
    private void open(LibraryStore.Item item){
        Uri uri=Uri.parse(item.uri);
        if(item.kind.equals("audio")){play(uri,item.name);return;}
        String type=item.kind.equals("pdf")?"application/pdf":item.kind.equals("epub")?"application/epub+zip":item.mime.startsWith("video/")?item.mime:"video/*";
        new AlertDialog.Builder(this).setTitle("Open in another app?").setMessage("The linked file will be shared only with the selected viewer. You can also open it in Lisbook's integrated reader using Home / Readers.").setNegativeButton("Cancel",null).setPositiveButton("Choose viewer",(d,w)->{
            try{Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(i,"Open file"));}catch(Exception e){status.setText("No compatible viewer available");}
        }).show();
    }
    private void reload(boolean scan){
        if(busy||destroyed)return;busy=true;refresh.setEnabled(false);status.setText(scan?"Checking authorized folders…":"Loading index…");
        worker.execute(()->{
            List<LibraryStore.Root> roots=new ArrayList<>();List<LibraryStore.Item> result=new ArrayList<>();Map<String,Boolean> availability=new HashMap<>();int failed=0;
            try{
                roots=store.roots();
                for(LibraryStore.Root r:roots){boolean available=store.online(r);availability.put(r.uri,available);if(scan&&available)try{store.scan(r);}catch(Exception e){failed++;}}
                result=store.items();
            }catch(Exception e){failed++;}
            final List<LibraryStore.Root> rr=roots;final List<LibraryStore.Item> ii=result;final Map<String,Boolean> aa=availability;final int errors=failed;
            runOnUiThread(()->{if(destroyed)return;items=ii;online=aa;rootPanel.removeAllViews();
                ui.add(rootPanel,ui.text("Manage folders without moving or deleting your original files.",13,MobileUi.MUTED,false),8);
                pair(rootPanel,button("Create folder",()->pick(MANAGED)),button("Link folder",()->pick(REFERENCED)));
                if(rr.isEmpty()){ui.add(rootPanel,text("No folders linked yet.",13),12);}
                for(LibraryStore.Root r:rr){
                    LinearLayout line=ui.row();line.addView(ui.icon("folder",MobileUi.ACCENT,24));LinearLayout labels=ui.column();ui.pad(labels,10,0,8,0);TextView name=ui.heading(r.name,15);name.setMaxLines(2);labels.addView(name);ui.add(labels,text(r.mode+" · "+(Boolean.TRUE.equals(aa.get(r.uri))?"Available":"Unavailable"),12),4);line.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
                    Button unlink=button("Unlink",()->new AlertDialog.Builder(this).setTitle("Unlink library?").setMessage("Only the index and permission are removed. Original files are not deleted.").setNegativeButton("Cancel",null).setPositiveButton("Unlink",(d,w)->{
                        if(busy)return;busy=true;worker.execute(()->{try{store.unlink(r);}finally{runOnUiThread(()->{if(destroyed)return;busy=false;reload(false);});}});}).show());
                    line.addView(unlink);ui.add(rootPanel,line,12);
                }
                busy=false;refresh.setEnabled(true);status.setText(errors>0?errors+" scan errors · previous index retained":"Folders up to date");render();});
        });
    }
    private void paintViews(){
        viewTabs.removeAllViews();ui.weight(viewTabs,ui.button("All",!offlineOnly&&!favoritesOnly,()->setView(false,false)),0);ui.weight(viewTabs,ui.button("Offline",offlineOnly,()->setView(true,false)),6);ui.weight(viewTabs,ui.button("Favorites",favoritesOnly,()->setView(false,true)),6);
    }
    private void setView(boolean offline,boolean favorites){offlineOnly=offline;favoritesOnly=favorites;kindFilter="all";page=0;paintViews();paintChips();render();if(!offlineOnly&&!busy)reload(false);}
    private void renderDocuments(String q){
        DocumentStore docs=new DocumentStore(this);
        for(org.json.JSONObject o:docs.list()){
            String key=o.optString("key"),title=o.optString("title"),kind=o.optString("kind"),favoriteKey="ebook:"+key;
            if(!kindFilter.equals("all")&&!kindFilter.equals(kind))continue;if(favoritesOnly&&!reading.favorite(favoriteKey))continue;if(!(title+" "+o.optString("author")).toLowerCase(Locale.ROOT).contains(q))continue;
            LinearLayout row=ui.row();ui.pad(row,10,10,10,10);row.setBackground(ui.shape(MobileUi.SURFACE,14,MobileUi.LINE));row.addView(ui.tileIcon("book",MobileUi.ACCENT,40));LinearLayout info=ui.column();ui.pad(info,8,0,4,0);TextView label=ui.heading(title,15);label.setMaxLines(2);info.addView(label);ui.add(info,text(kind.toUpperCase(Locale.ROOT)+" · Offline",12),4);row.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            row.addView(ui.iconAction("book","Read "+title,true,()->EbookActivity.open(this,key)));row.addView(ui.iconAction("heart","Toggle favorite "+title,reading.favorite(favoriteKey),()->{reading.toggle(favoriteKey);render();}));row.setOnLongClickListener(v->{new AlertDialog.Builder(this).setTitle("Remove saved book?").setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->worker.execute(()->{try{docs.remove(key);runOnUiThread(()->{if(!destroyed)render();});}catch(Exception e){runOnUiThread(()->{if(!destroyed)status.setText("Unable to remove book");});}})).show();return true;});ui.add(offlinePanel,row,8);
        }
    }
    private void renderOffline(String q){
        offlinePanel.removeAllViews();List<org.json.JSONObject> savedItems=downloads.list();offlineFingerprint=savedItems.toString()+new DocumentStore(this).list().toString();renderDocuments(q);
        if(!kindFilter.equals("all")&&!kindFilter.equals("audio"))return;
        Map<String,List<org.json.JSONObject>> groups=new LinkedHashMap<>();
        for(org.json.JSONObject item:savedItems){
            String id=item.optString("book");
            if(favoritesOnly&&!reading.favorite("book:"+id))continue;
            groups.computeIfAbsent(id,k->new ArrayList<>()).add(item);
        }
        int visibleGroups=0;
        for(Map.Entry<String,List<org.json.JSONObject>> group:groups.entrySet()){
            String id=group.getKey();List<org.json.JSONObject> entries=group.getValue();org.json.JSONObject first=entries.get(0);
            String title=first.optString("bookTitle");String author=first.optString("author");
            boolean matches=(title+" "+author).toLowerCase(Locale.ROOT).contains(q);
            if(!matches)for(org.json.JSONObject item:entries)if(item.optString("title").toLowerCase(Locale.ROOT).contains(q)){matches=true;break;}
            if(!matches)continue;visibleGroups++;
            LinearLayout box=ui.column();ui.pad(box,12,10,12,10);box.setBackground(ui.shape(MobileUi.SURFACE,14,MobileUi.LINE));
            LinearLayout top=ui.row();ImageView cover=new ImageView(this);cover.setBackground(ui.shape(MobileUi.SOFT,10,0));cover.setClipToOutline(true);cover.setImageResource(android.R.drawable.ic_media_play);cover.setScaleType(ImageView.ScaleType.CENTER);cover.setContentDescription("Audiobook cover");CoverArt.bind(this,cover,id,first.optString("cover",""),false);top.addView(cover,new LinearLayout.LayoutParams(ui.dp(64),ui.dp(76)));LinearLayout labels=ui.column();ui.pad(labels,10,0,6,0);TextView titleView=ui.heading(title,16);titleView.setMaxLines(2);labels.addView(titleView);ui.add(labels,text(entries.size()+" offline chapter(s)",12),5);top.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            top.addView(ui.iconAction("heart",(reading.favorite("book:"+id)?"Remove favorite ":"Add favorite ")+title,reading.favorite("book:"+id),()->{reading.toggle("book:"+id);render();}));
            box.addView(top);ui.add(box,ui.button(expanded.contains(id)?"Hide chapters":"Chapters",false,()->{if(!expanded.remove(id))expanded.add(id);render();}),6);
            if(expanded.contains(id))for(org.json.JSONObject item:entries){
                String number=item.optString("number"),name=item.optString("title");LinearLayout line=ui.row();TextView label=ui.heading(number+". "+name,14);label.setMaxLines(2);line.addView(label,new LinearLayout.LayoutParams(0,-2,1));
                line.addView(ui.iconAction("play","Play offline "+name,true,()->play(downloads.uri(id,number),title+" · "+name)));
                line.addView(ui.iconAction("trash","Remove download "+name,false,()->new AlertDialog.Builder(this).setTitle("Remove chapter?").setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->{worker.execute(()->{try{downloads.remove(id,number);runOnUiThread(()->{if(!destroyed)render();});}catch(Exception e){runOnUiThread(()->{if(!destroyed)status.setText("Unable to remove download");});}});}).show()));ui.add(box,line,6);
            }
            ui.add(offlinePanel,box,8);
        }
        if(visibleGroups==0&&offlineOnly&&offlinePanel.getChildCount()==0)ui.add(offlinePanel,text("No saved audiobooks. Download chapters in Discover.",14),8);
    }
    private void render(){
        if(itemPanel==null||search==null||previous==null)return;
        String q=search.getText().toString().toLowerCase(Locale.ROOT).trim();
        List<LibraryStore.Item> shown=new ArrayList<>();
        renderOffline(q);for(LibraryStore.Item item:items)if(!offlineOnly&&(!favoritesOnly||reading.favorite(item.uri))&&(kindFilter.equals("all")||kindFilter.equals(item.kind))&&item.name.toLowerCase(Locale.ROOT).contains(q))shown.add(item);
        page=Math.max(0,Math.min(page,Math.max(0,(shown.size()-1)/25)));itemPanel.removeAllViews();
        countLabel.setText((offlineOnly?"Offline audiobooks":shown.size()+" local "+(shown.size()==1?"file":"files"))+(shown.size()>25?" · page "+(page+1):""));
        if(shown.isEmpty()&&favoritesOnly&&offlinePanel.getChildCount()==0){ui.add(itemPanel,text("No favorites yet. Tap a heart in your library.",14),8);}
        else if(shown.isEmpty()&&!offlineOnly&&offlinePanel.getChildCount()==0){
            LinearLayout empty=ui.column();empty.setGravity(Gravity.CENTER_HORIZONTAL);ui.pad(empty,18,24,18,24);empty.setBackground(ui.shape(MobileUi.SURFACE,18,MobileUi.LINE));empty.addView(ui.tileIcon("library",MobileUi.ACCENT,52));TextView title=ui.heading(items.isEmpty()?"Make it yours":"No matching files",18);title.setGravity(Gravity.CENTER);ui.add(empty,title,16);TextView hint=text(items.isEmpty()?"Find free audiobooks, link a folder or open a local file.":"Try another search or media type.",14);hint.setGravity(Gravity.CENTER);ui.add(empty,hint,8);if(items.isEmpty()){ui.add(empty,ui.button("Find free audiobooks",true,()->startActivity(new Intent(this,DiscoverActivity.class))),16);ui.add(empty,ui.button("Link a folder",false,()->pick(REFERENCED)),8);}ui.add(itemPanel,empty,8);
        }
        for(int i=page*25;i<Math.min(shown.size(),(page+1)*25);i++){
            LibraryStore.Item item=shown.get(i);boolean available=item.available&&Boolean.TRUE.equals(online.get(item.root));
            LinearLayout row=ui.row();ui.pad(row,12,12,12,12);row.setMinimumHeight(ui.dp(76));row.setBackground(ui.ripple(MobileUi.SURFACE,16,MobileUi.LINE));
            row.addView(ui.tileIcon(item.kind.equals("epub")?"book":item.kind,available?MobileUi.ACCENT:MobileUi.MUTED,44));
            LinearLayout labels=ui.column();ui.pad(labels,12,0,8,0);TextView name=ui.heading(item.name,15);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);labels.addView(name);
            ui.add(labels,text(item.kind.toUpperCase(Locale.ROOT)+(available?" · On device":" · Unavailable"),12),5);row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));row.addView(ui.iconAction("heart",(reading.favorite(item.uri)?"Remove favorite ":"Add favorite ")+item.name,reading.favorite(item.uri),()->{reading.toggle(item.uri);render();}));
            row.setContentDescription(item.name+", "+item.kind+(available?", open":", unavailable"));row.setEnabled(true);row.setFocusable(available);if(available)row.setOnClickListener(v->open(item));else row.setAlpha(.6f);ui.add(itemPanel,row,8);
        }
        previous.setVisibility(shown.size()>25?View.VISIBLE:View.GONE);next.setVisibility(shown.size()>25?View.VISIBLE:View.GONE);
        previous.setEnabled(page>0);next.setEnabled((page+1)*25<shown.size());
    }
    @Override protected void onStart(){super.onStart();visible=true;IntentFilter f=new IntentFilter(AudioService.STATE);if(Build.VERSION.SDK_INT>=33)registerReceiver(updates,f,AudioService.STATE_PERMISSION,null,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(updates,f,AudioService.STATE_PERMISSION,null);render();if(!offlineOnly)reload(true);control(AudioService.STATE);handler.postDelayed(periodic,30000);handler.postDelayed(offlineRefresh,3000);}
    @Override protected void onStop(){visible=false;handler.removeCallbacks(periodic);handler.removeCallbacks(offlineRefresh);unregisterReceiver(updates);super.onStop();}
    @Override protected void onDestroy(){destroyed=true;worker.shutdown();super.onDestroy();}
}
