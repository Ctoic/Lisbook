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
    private LinearLayout rootPanel,itemPanel;
    private TextView status,now;
    private EditText search;
    private Spinner filter;
    private Button next,previous,refresh;
    private List<LibraryStore.Item> items=new ArrayList<>();
    private Map<String,Boolean> online=new HashMap<>();
    private int page=0;
    private boolean busy=false,destroyed=false,visible=false;
    private final Runnable periodic=new Runnable(){public void run(){if(visible&&!busy)reload(true);if(visible)handler.postDelayed(this,30000);}};
    private final BroadcastReceiver updates=new BroadcastReceiver(){public void onReceive(Context c,Intent i){
        now.setText(i.getStringExtra("title")+" · "+i.getStringExtra("state")+" · "+clock(i.getIntExtra("position",0))+" / "+clock(i.getIntExtra("duration",0)));
    }};
    private static String clock(int ms){int s=Math.max(0,ms/1000);return String.format(Locale.ROOT,"%d:%02d",s/60,s%60);}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private TextView text(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextColor(ink);t.setTextSize(size);t.setPadding(0,dp(6),0,dp(6));return t;}
    private Button button(String s,Runnable click){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(bg);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(accent));b.setMinHeight(dp(48));b.setOnClickListener(v->click.run());return b;}
    private void pair(LinearLayout parent,Button a,Button b){LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.addView(a,new LinearLayout.LayoutParams(0,-2,1));row.addView(b,new LinearLayout.LayoutParams(0,-2,1));parent.addView(row);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);store=new LibraryStore(this);
        LinearLayout outer=column();outer.setBackgroundColor(bg);
        outer.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        setContentView(outer);outer.requestApplyInsets();
        LinearLayout heading=column();heading.setPadding(dp(16),dp(6),dp(16),dp(4));outer.addView(heading);
        TextView brand=text("lisbook. / Library",24);brand.setTextColor(accent);heading.addView(brand);
        ScrollView scroll=new ScrollView(this);outer.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));LinearLayout body=column();body.setPadding(dp(16),0,dp(16),dp(12));scroll.addView(body);
        body.addView(text("Your folders. Your knowledge.",20));
        body.addView(text("Choose a folder once. Lisbook keeps access with your permission, including supported SD-card locations. Originals stay in place.",14));
        pair(body,button("Create library",()->pick(MANAGED)),button("Link folder",()->pick(REFERENCED)));
        pair(body,button("Open audio",()->pick(AUDIO)),refresh=button("Refresh",()->reload(true)));
        status=text("Ready",14);body.addView(status);rootPanel=column();body.addView(rootPanel);
        body.addView(text("My media",20));
        search=new EditText(this);search.setSingleLine(true);search.setHint("Search files");search.setTextColor(ink);search.setHintTextColor(Color.LTGRAY);body.addView(search);
        filter=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"All","Audio","Video","PDF","EPUB"});filter.setAdapter(adapter);body.addView(filter);
        itemPanel=column();body.addView(itemPanel);
        previous=button("Previous",()->{page--;render();});next=button("Next",()->{page++;render();});pair(body,previous,next);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){page=0;render();}public void afterTextChanged(Editable e){}});
        filter.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int i,long id){page=0;render();}public void onNothingSelected(AdapterView<?> p){}});
        LinearLayout mini=column();mini.setBackgroundColor(surface);mini.setPadding(dp(12),dp(4),dp(12),dp(4));outer.addView(mini);
        now=text("No native audio playing",14);mini.addView(now);
        pair(mini,button("−15 sec",()->control(AudioService.BACK)),button("+30 sec",()->control(AudioService.FORWARD)));
        pair(mini,button("Play / Pause",()->control(AudioService.TOGGLE)),button("Stop",()->control(AudioService.STOP)));
        LinearLayout nav=new LinearLayout(this);nav.addView(button("Home / Readers",this::finish),new LinearLayout.LayoutParams(0,-2,1));nav.addView(button("Library",()->scroll.smoothScrollTo(0,0)),new LinearLayout.LayoutParams(0,-2,1));outer.addView(nav);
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
                for(LibraryStore.Root r:rr){TextView label=text(r.name+" · "+r.mode+" · "+(Boolean.TRUE.equals(aa.get(r.uri))?"Available":"Unavailable / permission required"),14);rootPanel.addView(label);
                    rootPanel.addView(button("Unlink "+r.name,()->new AlertDialog.Builder(this).setTitle("Unlink library?").setMessage("Only this index and its permission are removed. Original files are not deleted.").setNegativeButton("Cancel",null).setPositiveButton("Unlink",(d,w)->{
                        if(busy)return;busy=true;worker.execute(()->{try{store.unlink(r);}finally{runOnUiThread(()->{if(destroyed)return;busy=false;reload(false);});}});}).show()));
                }busy=false;refresh.setEnabled(true);status.setText(items.size()+" indexed files"+(errors>0?" · "+errors+" scan errors; previous index retained":""));render();});
        });
    }
    private void render(){
        if(itemPanel==null||search==null||filter==null||previous==null)return;
        String q=search.getText().toString().toLowerCase(Locale.ROOT),k=String.valueOf(filter.getSelectedItem()).toLowerCase(Locale.ROOT);
        List<LibraryStore.Item> shown=new ArrayList<>();
        for(LibraryStore.Item item:items)if((k.equals("all")||k.equals(item.kind))&&item.name.toLowerCase(Locale.ROOT).contains(q))shown.add(item);
        page=Math.max(0,Math.min(page,Math.max(0,(shown.size()-1)/25)));itemPanel.removeAllViews();
        itemPanel.addView(text(shown.size()+" files · page "+(page+1),14));
        for(int i=page*25;i<Math.min(shown.size(),(page+1)*25);i++){
            LibraryStore.Item item=shown.get(i);boolean available=item.available&&Boolean.TRUE.equals(online.get(item.root));
            Button b=button(item.name+" · "+item.kind+(available?"":" · unavailable"),()->open(item));b.setEnabled(available);itemPanel.addView(b);
        }
        previous.setEnabled(page>0);next.setEnabled((page+1)*25<shown.size());
    }
    @Override protected void onStart(){super.onStart();visible=true;IntentFilter f=new IntentFilter(AudioService.STATE);if(Build.VERSION.SDK_INT>=33)registerReceiver(updates,f,AudioService.STATE_PERMISSION,null,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(updates,f,AudioService.STATE_PERMISSION,null);reload(true);control(AudioService.STATE);handler.postDelayed(periodic,30000);}
    @Override protected void onStop(){visible=false;handler.removeCallbacks(periodic);unregisterReceiver(updates);super.onStop();}
    @Override protected void onDestroy(){destroyed=true;worker.shutdown();super.onDestroy();}
}
