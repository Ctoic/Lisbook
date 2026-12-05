package org.lisbook.mobile;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public final class EbookActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private MobileUi ui;private LinearLayout results;private EditText search;private Spinner source,language;private TextView status;private ProgressBar progress;private Button go,prev,next;private boolean busy,dead;private int page=1;private String query="",lang="";private boolean archive=false;
    @Override public void onCreate(Bundle state){super.onCreate(state);ui=new MobileUi(this);LinearLayout shell=ui.column();shell.setBackgroundColor(MobileUi.BG);setContentView(shell);ui.systemInsets(shell);
        ScrollView scroll=new ScrollView(this);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));LinearLayout body=ui.column();ui.pad(body,20,20,20,20);scroll.addView(body);
        ui.add(body,ui.heading("Discover ebooks",26),0);ui.add(body,ui.button("‹ Audiobooks",false,this::finish),8);
        source=new Spinner(this);source.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Project Gutenberg · EPUB","Internet Archive · PDF / EPUB"}));ui.add(body,source,12);
        language=new Spinner(this);language.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"All languages","English","French"}));ui.add(body,language,8);
        search=new EditText(this);search.setSingleLine(true);search.setHint("Title or author");search.setTextColor(MobileUi.INK);search.setHintTextColor(MobileUi.MUTED);ui.add(body,search,8);
        go=ui.button("Search",true,()->{page=1;query=search.getText().toString().trim();if(query.length()>100){status.setText("Search is too long");return;}archive=source.getSelectedItemPosition()==1;lang=language.getSelectedItemPosition()==1?"en":language.getSelectedItemPosition()==2?"fr":"";load();});ui.add(body,go,8);
        status=ui.text("Choose a catalogue. Check copyright in your country.",13,MobileUi.MUTED,false);ui.add(body,status,12);
        progress=new ProgressBar(this);progress.setVisibility(View.GONE);body.addView(progress,new LinearLayout.LayoutParams(-1,ui.dp(32)));
        results=ui.column();ui.add(body,results,8);LinearLayout pager=ui.row();prev=ui.button("Previous",false,()->{page--;load();});next=ui.button("Next",false,()->{page++;load();});ui.weight(pager,prev,0);ui.weight(pager,next,8);ui.add(body,pager,8);prev.setEnabled(false);next.setEnabled(false);
        shell.addView(ui.nav("Discover",tab->{if(tab.equals("Discover")){finish();return;}startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("tab",tab));finish();}));
    }
    private void working(boolean value){busy=value;go.setEnabled(!value);source.setEnabled(!value);language.setEnabled(!value);progress.setVisibility(value?View.VISIBLE:View.GONE);prev.setEnabled(false);next.setEnabled(false);}
    private void load(){if(busy)return;working(true);status.setText("Loading catalogue…");results.removeAllViews();worker.execute(()->{try{List<EbookCatalog.Entry> list=EbookCatalog.search(archive,query,lang,page);runOnUiThread(()->{if(dead)return;working(false);status.setText(list.size()+" books · page "+page);prev.setEnabled(page>1);next.setEnabled(list.size()>=(archive?20:32)&&page<100);for(EbookCatalog.Entry e:list){LinearLayout card=ui.row();ui.pad(card,12,12,12,12);card.setBackground(ui.shape(MobileUi.SURFACE,14,MobileUi.LINE));card.addView(ui.tileIcon("book",MobileUi.ACCENT,40));LinearLayout labels=ui.column();ui.pad(labels,10,0,6,0);TextView t=ui.heading(e.title,16);t.setMaxLines(3);labels.addView(t);ui.add(labels,ui.text(e.author,12,MobileUi.MUTED,false),5);card.addView(labels,new LinearLayout.LayoutParams(0,-2,1));card.addView(ui.iconAction(archive?"download":"chevron",archive?"Available formats":"Open Gutenberg",false,()->select(e)));ui.add(results,card,8);}});}catch(Exception e){runOnUiThread(()->{if(!dead){working(false);status.setText("Catalogue unavailable. Try again.");prev.setEnabled(page>1);}});}});}
    private void select(EbookCatalog.Entry entry){if(busy)return;if(!archive){new AlertDialog.Builder(this).setTitle(entry.title).setMessage("Open the official Project Gutenberg page to download an EPUB, then open the file in Lisbook's Read tab. Project Gutenberg restricts automated file access.").setNegativeButton("Cancel",null).setPositiveButton("Open source",(d,w)->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.gutenberg.org/ebooks/"+entry.id)));}catch(Exception e){status.setText("Browser unavailable");}}).show();return;}
        working(true);status.setText("Checking available formats…");worker.execute(()->{try{List<EbookCatalog.Choice> list=EbookCatalog.files(entry.id);runOnUiThread(()->{if(dead)return;working(false);prev.setEnabled(page>1);next.setEnabled(page<100);if(list.isEmpty()){status.setText("No unrestricted PDF / EPUB within reader limits.");return;}String[] options=list.stream().map(f->f.kind.toUpperCase(Locale.ROOT)+String.format(Locale.ROOT," · %.1f MiB",f.size/1048576.0)).toArray(String[]::new);new AlertDialog.Builder(this).setTitle(entry.title).setItems(options,(d,i)->save(entry,list.get(i))).setNegativeButton("Cancel",null).show();});}catch(Exception e){runOnUiThread(()->{if(!dead){working(false);status.setText("Unable to verify files");}});}});}
    private void save(EbookCatalog.Entry entry,EbookCatalog.Choice f){if(busy)return;working(true);status.setText("Downloading "+f.kind.toUpperCase(Locale.ROOT)+"…");worker.execute(()->{try{String key=new DocumentStore(this).save(entry,f);runOnUiThread(()->{if(dead)return;working(false);prev.setEnabled(page>1);next.setEnabled(page<100);status.setText("Saved in Library · Offline");new AlertDialog.Builder(this).setTitle("Ready to read").setNegativeButton("Later",null).setPositiveButton("Read",(d,w)->open(this,key)).show();});}catch(Exception e){runOnUiThread(()->{if(!dead){working(false);status.setText("Download failed or file restricted. Try another edition.");}});}});}
    static void open(Context c,String key){c.startActivity(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("document_key",key));}
    @Override protected void onDestroy(){dead=true;worker.shutdownNow();super.onDestroy();}
}
