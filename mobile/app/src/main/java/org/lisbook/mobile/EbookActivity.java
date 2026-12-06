package org.lisbook.mobile;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class EbookActivity extends Activity {
    private static final int MAX_PAGE=100;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private MobileUi ui;
    private MobileUi.AuxiliaryAudio auxiliaryAudio;
    private EditorialUi editorial;
    private ScrollView scroll;
    private LinearLayout results;
    private EditText search;
    private MobileUi.Choice source,language;
    private TextView status;
    private ProgressBar progress;
    private Button go,previous,next,retry;
    private boolean busy,dead,offlineFixture,hasNext;
    private Search displayed,failedSearch;
    private SearchLoader searchLoader;

    interface SearchLoader {
        EbookCatalog.Page load(boolean archive,String query,String language,int page)throws Exception;
    }

    private static final class Search {
        final boolean archive;
        final String query,language;
        final int page;
        Search(boolean archive,String query,String language,int page){
            this.archive=archive;
            this.query=query;
            this.language=language;
            this.page=page;
        }
        Search at(int nextPage){return new Search(archive,query,language,nextPage);}
    }

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ui=new MobileUi(this);
        editorial=new EditorialUi(this,ui);
        offlineFixture=getIntent().getBooleanExtra("ui_test_no_network",false);
        if(!offlineFixture)searchLoader=EbookCatalog::search;

        LinearLayout shell=ui.column();
        shell.setBackgroundColor(MobileUi.BG);
        ui.mountShell(this,shell);
        ui.systemInsets(shell);
        scroll=new ScrollView(this);
        shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        auxiliaryAudio=ui.new AuxiliaryAudio(shell);
        ui.placeNav(shell,null,ui.nav("Discover",tab->{
            if(tab.equals("Discover"))return;
            startActivity(new Intent(this,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("tab",tab));
            finish();
        }));

        LinearLayout body=ui.column();
        ui.pad(body,16,14,16,24);
        ui.content(scroll,body);
        LinearLayout header=ui.screenHeader("PDF et EPUB");
        LinearLayout.LayoutParams backParams=new LinearLayout.LayoutParams(-2,-2);
        backParams.setMarginEnd(ui.dp(8));
        header.addView(ui.backAction("Retour à l’écran précédent",this::finish),0,backParams);
        ui.pinHeader(scroll,header);

        source=ui.new Choice("Catalogue",new String[]{"Project Gutenberg · EPUB","Internet Archive · PDF / EPUB"});
        ui.add(body,source,0);
        language=ui.new Choice("Langue",new String[]{"Toutes les langues","Anglais","Français"});
        ui.add(body,language,8);
        search=new EditText(this);
        search.setSingleLine(true);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        search.setHint("Titre ou auteur");
        search.setBackground(ui.shape(MobileUi.ELEVATED,14,MobileUi.LINE));
        search.setMinimumHeight(ui.dp(48));
        ui.pad(search,12,10,12,10);
        search.setTextColor(MobileUi.INK);
        search.setHintTextColor(MobileUi.MUTED);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((v,action,event)->{
            if(action!=EditorInfo.IME_ACTION_SEARCH)return false;
            submitSearch();
            return true;
        });
        ui.add(body,search,8);
        go=ui.button("Rechercher",true,this::submitSearch);
        ui.boundedAction(body,go,8);

        status=ui.text("Choisissez un catalogue. Vérifiez les droits dans votre pays.",13,MobileUi.MUTED,false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(body,status,12);
        progress=new ProgressBar(this);
        progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(MobileUi.ACCENT));
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressParams=new LinearLayout.LayoutParams(ui.dp(32),ui.dp(32));
        progressParams.gravity=Gravity.CENTER_HORIZONTAL;
        body.addView(progress,progressParams);
        retry=ui.button("Réessayer",false,()->{
            if(failedSearch!=null)load(failedSearch);
        });
        retry.setVisibility(View.GONE);
        ui.boundedAction(body,retry,8);

        results=ui.column();
        ui.add(body,results,8);
        LinearLayout pager=ui.row();
        previous=ui.button("Précédent",false,()->move(-1));
        next=ui.button("Suivant",false,()->move(1));
        ui.weight(pager,previous,0);
        ui.weight(pager,next,8);
        ui.add(body,pager,10);
        ui.boundedAction(body,ui.button("Téléchargements",false,()->startActivity(new Intent(this,DownloadsActivity.class))),12);
        updateControls();
    }

    void setSearchLoaderForTest(SearchLoader loader){
        if(!offlineFixture)throw new IllegalStateException("Test data requires an offline activity");
        searchLoader=Objects.requireNonNull(loader);
        updateControls();
    }

    private void submitSearch(){
        if(busy||searchLoader==null)return;
        InputMethodManager keyboard=getSystemService(InputMethodManager.class);
        if(keyboard!=null)keyboard.hideSoftInputFromWindow(search.getWindowToken(),0);
        search.clearFocus();
        int lang=language.getSelectedItemPosition();
        load(new Search(source.getSelectedItemPosition()==1,search.getText().toString().trim(),
            lang==1?"en":lang==2?"fr":"",1));
    }

    private void move(int direction){
        if(busy||displayed==null)return;
        if(direction<0&&displayed.page>1)load(displayed.at(displayed.page-1));
        else if(direction>0&&hasNext)load(displayed.at(displayed.page+1));
    }

    private void updateControls(){
        go.setEnabled(!busy&&searchLoader!=null);
        source.setEnabled(!busy);
        language.setEnabled(!busy);
        search.setEnabled(!busy);
        progress.setVisibility(busy?View.VISIBLE:View.GONE);
        previous.setEnabled(!busy&&displayed!=null&&displayed.page>1);
        next.setEnabled(!busy&&hasNext);
        retry.setVisibility(!busy&&failedSearch!=null?View.VISIBLE:View.GONE);
    }

    private void working(boolean value){
        busy=value;
        updateControls();
    }

    private void load(Search request){
        if(busy||searchLoader==null)return;
        SearchLoader loader=searchLoader;
        failedSearch=null;
        working(true);
        status.setText("Chargement du catalogue…");
        scroll.smoothScrollTo(0,0);
        worker.execute(()->{
            try{
                EbookCatalog.Page page=loader.load(request.archive,request.query,request.language,request.page);
                runOnUiThread(()->{
                    if(dead||isFinishing())return;
                    displayed=request;
                    hasNext=request.page<MAX_PAGE&&page.hasNext;
                    renderPage(request.archive,page.entries);
                    working(false);
                    int count=page.entries.size();
                    String label=count==0?"Aucun résultat":count==1?"1 livre":count+" livres";
                    status.setText(label+" · page "+request.page);
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(dead||isFinishing())return;
                    failedSearch=request;
                    working(false);
                    status.setText(displayed==null?"Catalogue indisponible. Réessayez."
                        :"Impossible de charger la page demandée. Les résultats précédents restent affichés.");
                });
            }
        });
    }

    private void renderPage(boolean archive,List<EbookCatalog.Entry> list){
        results.removeAllViews();
        int width=ui.contentWidth();
        int columns=width>=840?5:width>=600?4:width>=450?3:2;
        int cardWidth=ui.dp((width-32-(columns-1)*10)/columns);
        LinearLayout row=null;
        int count=0;
        for(EbookCatalog.Entry entry:list){
            if(count%columns==0){
                row=ui.row();
                row.setGravity(Gravity.TOP);
                ui.add(results,row,10);
            }
            LinearLayout card=ui.column();
            ui.pad(card,0,0,0,8);
            View cover=archive?editorial.documentCover(entry.title,"epub",entry.id,"",!offlineFixture)
                :editorial.cover(entry.title,"epub","","",false);
            card.addView(cover,new LinearLayout.LayoutParams(-1,Math.max(ui.dp(120),cardWidth*3/2)));
            LinearLayout labels=ui.column();
            ui.pad(labels,0,8,0,0);
            TextView title=ui.heading(entry.title,16);
            title.setMaxLines(3);
            labels.addView(title);
            ui.add(labels,ui.text(entry.author,12,MobileUi.MUTED,false),5);
            card.addView(labels,new LinearLayout.LayoutParams(-1,-2));
            ui.add(card,ui.button(archive?"Formats disponibles":"Voir le livre",false,()->select(entry,archive)),6);
            ui.weight(row,card,count%columns==0?0:10);
            count++;
        }
        if(row!=null&&count%columns!=0){
            for(int i=count%columns;i<columns;i++)ui.weight(row,new View(this),10);
        }
    }

    private void select(EbookCatalog.Entry entry,boolean archive){
        if(busy)return;
        if(!archive){
            new LisbookDialog.Builder(this).setTitle(entry.title)
                .setMessage("Ouvrez la page officielle de Project Gutenberg pour télécharger un EPUB, puis ouvrez le fichier dans Lisbook. Project Gutenberg limite les accès automatisés.")
                .setNegativeButton("Annuler",null).setPositiveButton("Ouvrir la source",(d,w)->{
                    try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.gutenberg.org/ebooks/"+entry.id)));}
                    catch(Exception e){status.setText("Navigateur indisponible");}
                }).show();
            return;
        }
        if(offlineFixture)return;
        working(true);
        status.setText("Vérification des formats disponibles…");
        worker.execute(()->{
            try{
                List<EbookCatalog.Choice> list=EbookCatalog.files(entry.id);
                runOnUiThread(()->{
                    if(dead||isFinishing())return;
                    working(false);
                    if(list.isEmpty()){
                        status.setText("Aucun PDF ou EPUB librement accessible dans les limites du lecteur.");
                        return;
                    }
                    status.setText("Choisissez un format à télécharger.");
                    String[] options=list.stream().map(f->f.kind.toUpperCase(Locale.ROOT)
                        +String.format(Locale.ROOT," · %.1f Mio",f.size/1048576.0)).toArray(size->new String[size]);
                    new LisbookDialog.Builder(this).setTitle(entry.title).setItems(options,(d,i)->save(entry,list.get(i)))
                        .setNegativeButton("Annuler",null).show();
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(dead||isFinishing())return;
                    working(false);
                    status.setText("Impossible de vérifier les fichiers. Réessayez.");
                });
            }
        });
    }

    private void save(EbookCatalog.Entry entry,EbookCatalog.Choice format){
        if(busy)return;
        working(true);
        status.setText("Téléchargement "+format.kind.toUpperCase(Locale.ROOT)+"…");
        worker.execute(()->{
            try{
                String key=new DocumentStore(this).save(entry,format);
                runOnUiThread(()->{
                    if(dead||isFinishing())return;
                    working(false);
                    status.setText("Enregistré dans la bibliothèque · Hors ligne");
                    new LisbookDialog.Builder(this).setTitle("Prêt à lire").setNegativeButton("Plus tard",null)
                        .setPositiveButton("Lire",(d,w)->open(this,key)).show();
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(dead||isFinishing())return;
                    working(false);
                    status.setText("Échec du téléchargement ou fichier restreint. Essayez une autre édition.");
                });
            }
        });
    }

    static void open(Context c,String key){c.startActivity(new Intent(c,MainActivity.class).putExtra("document_key",key));}
    @Override protected void onDestroy(){dead=true;worker.shutdownNow();super.onDestroy();}
    @Override protected void onStart(){super.onStart();auxiliaryAudio.start();}
    @Override protected void onStop(){auxiliaryAudio.stop();super.onStop();}
}
