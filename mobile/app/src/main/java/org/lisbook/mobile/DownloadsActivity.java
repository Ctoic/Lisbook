package org.lisbook.mobile;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

public final class DownloadsActivity extends Activity {
    private MobileUi ui;private MobileUi.AuxiliaryAudio auxiliaryAudio;private LinearLayout content;private final Handler handler=new Handler(Looper.getMainLooper());private String signature="";
    private final Runnable refresh=new Runnable(){public void run(){render();handler.postDelayed(this,2500);}};
    @Override public void onCreate(Bundle b){super.onCreate(b);ui=new MobileUi(this);LinearLayout root=ui.column();root.setBackgroundColor(MobileUi.BG);ui.mountShell(this,root);ui.systemInsets(root);ScrollView scroll=new ScrollView(this);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));auxiliaryAudio=ui.new AuxiliaryAudio(root);ui.auxiliaryNav(this,root,"Library");LinearLayout body=ui.column();ui.pad(body,16,14,16,24);ui.content(scroll,body);LinearLayout header=ui.row();TextView pageTitle=ui.heading("Téléchargements",22);pageTitle.setSingleLine(true);pageTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);header.addView(pageTitle,new LinearLayout.LayoutParams(0,-2,1));header.addView(ui.iconAction("down","Fermer",false,this::finish));ui.pinHeader(scroll,header);ui.add(body,ui.text("Vos contenus disponibles sans connexion.",13,MobileUi.MUTED,false),8);content=ui.column();ui.add(body,content,16);ui.add(body,ui.button("Gérer dans la bibliothèque",false,()->startActivity(new Intent(this,LibraryActivity.class).putExtra("offline",true))),16);}
    private void render(){DownloadStore audio=new DownloadStore(this);DocumentStore docs=new DocumentStore(this);List<JSONObject> chapters=audio.list(),books=docs.list();String next=chapters.toString()+books.toString();if(next.equals(signature))return;signature=next;content.removeAllViews();Map<String,List<JSONObject>> groups=new LinkedHashMap<>();for(JSONObject o:chapters)groups.computeIfAbsent(o.optString("book"),k->new ArrayList<>()).add(o);EditorialUi e=new EditorialUi(this,ui);LinearLayout summary=ui.column();summary.setBackground(e.gradient());ui.pad(summary,16,16,16,16);ui.add(summary,ui.heading((groups.size()+books.size())+" livres",26),0);ui.add(summary,ui.text(chapters.size()+" chapitres audio · "+books.size()+" documents",13,MobileUi.MUTED,false),6);ui.add(content,summary,0);ui.add(content,ui.heading("Disponibles hors ligne",19),18);
        for(List<JSONObject> items:groups.values()){JSONObject o=items.get(0);entry(e,o.optString("bookTitle"),items.size()+" chapitres · Audio",o.optString("book"),o.optString("cover"),"audio",()->startActivity(new Intent(this,LibraryActivity.class).putExtra("offline",true)));}
        for(JSONObject o:books)entry(e,o.optString("title"),o.optString("kind").toUpperCase(Locale.ROOT),o.optString("item"),o.optString("key"),o.optString("kind"),()->EbookActivity.open(this,o.optString("key")));
        if(groups.isEmpty()&&books.isEmpty())ui.add(content,ui.text("Aucun téléchargement terminé. Explorez le catalogue pour commencer.",14,MobileUi.MUTED,false),10);
        ui.add(content,ui.text("Les transferts en cours et leur annulation restent visibles dans le catalogue d'origine.",12,MobileUi.MUTED,false),16);
    }
    private void entry(EditorialUi e,String title,String sub,String id,String url,String kind,Runnable open){LinearLayout row=ui.row();row.setBackground(ui.shape(MobileUi.SURFACE,14,MobileUi.LINE));ui.pad(row,10,10,10,10);row.addView(kind.equals("audio")?e.cover(title,kind,id,url,false):e.documentCover(title,kind,id,url,false),new LinearLayout.LayoutParams(ui.dp(56),ui.dp(72)));LinearLayout text=ui.column();ui.pad(text,12,0,6,0);text.addView(e.label(title,15));ui.add(text,ui.text(sub,12,MobileUi.MUTED,false),6);row.addView(text,new LinearLayout.LayoutParams(0,-2,1));row.addView(ui.iconAction("check","Disponible hors ligne : "+title,true,open));ui.add(content,row,8);}
    @Override protected void onStart(){super.onStart();auxiliaryAudio.start();signature="";refresh.run();}
    @Override protected void onStop(){handler.removeCallbacks(refresh);auxiliaryAudio.stop();super.onStop();}
}
