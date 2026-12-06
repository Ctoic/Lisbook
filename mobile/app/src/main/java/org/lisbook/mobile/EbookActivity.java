package org.lisbook.mobile;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.TextUtils;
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

public final class EbookActivity extends AppearanceActivity {
    private String tr(int id,Object... args){return AppLanguage.text(this,id,args);}
    private static final int MAX_PAGE=100;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private MobileUi ui;
    private MobileUi.AuxiliaryAudio auxiliaryAudio;
    private EditorialUi editorial;
    private ScrollView scroll;
    private LinearLayout results,pager;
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

        LinearLayout shell=ui.mountPage(this);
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
        ui.contentInsets(body,12,24);
        ui.content(scroll,body);
        LinearLayout header=ui.screenHeader(tr(R.string.l10n_android_ebooks_title));
        LinearLayout.LayoutParams backParams=new LinearLayout.LayoutParams(-2,-2);
        backParams.setMarginEnd(ui.dp(8));
        header.addView(ui.plainBackAction(tr(R.string.l10n_web_reader_back_previous),this::finish),0,backParams);
        ui.pinHeader(scroll,header);

        boolean wide=ui.rail()&&ui.contentWidth()>=600
            &&getResources().getConfiguration().fontScale<=1.35f;
        LinearLayout searchPanel=ui.panel();
        ui.pad(searchPanel,MobileUi.SPACE_3,MobileUi.SPACE_3,MobileUi.SPACE_3,MobileUi.SPACE_3);
        source=ui.new Choice(tr(R.string.l10n_android_ebooks_catalogue),new String[]{"Project Gutenberg · EPUB","Internet Archive · PDF / EPUB"});
        language=ui.new Choice(tr(R.string.l10n_settings_language),new String[]{tr(R.string.l10n_web_copy_all_languages),tr(R.string.l10n_web_copy_english),tr(R.string.l10n_android_discover_french)});
        if(wide){
            LinearLayout filters=ui.row();
            ui.weight(filters,source,0);
            ui.weight(filters,language,8);
            ui.add(searchPanel,filters,0);
        }else{
            ui.add(searchPanel,source,0);
            ui.add(searchPanel,language,8);
        }
        search=new EditText(this);
        search.setSingleLine(true);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        search.setHint(tr(R.string.l10n_android_ebooks_search_hint));
        ui.styleInput(search);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((v,action,event)->{
            if(action!=EditorInfo.IME_ACTION_SEARCH)return false;
            submitSearch();
            return true;
        });
        go=wide?ui.iconLabelButton(tr(R.string.l10n_common_search),R.drawable.lucide_search,true,this::submitSearch)
            :ui.button(tr(R.string.l10n_common_search),true,this::submitSearch);
        if(wide){
            LinearLayout searchActions=ui.row();
            ui.weight(searchActions,search,0);
            LinearLayout.LayoutParams actionParams=new LinearLayout.LayoutParams(-2,-2);
            actionParams.setMarginStart(ui.dp(8));
            searchActions.addView(go,actionParams);
            ui.add(searchPanel,searchActions,8);
        }else{
            ui.add(searchPanel,search,8);
            ui.add(searchPanel,go,8);
        }
        ui.add(body,searchPanel,0);

        LinearLayout feedback=ui.row();
        status=ui.statusText(tr(R.string.l10n_android_ebooks_intro));
        feedback.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        progress=new ProgressBar(this);
        progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(ui.ACCENT));
        progress.setVisibility(View.GONE);
        progress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams progressParams=new LinearLayout.LayoutParams(ui.dp(22),ui.dp(22));
        progressParams.setMarginStart(ui.dp(8));
        feedback.addView(progress,progressParams);
        ui.add(body,feedback,12);
        retry=ui.button(tr(R.string.l10n_common_retry),false,()->{
            if(failedSearch!=null)load(failedSearch);
        });
        retry.setVisibility(View.GONE);
        ui.boundedAction(body,retry,8);

        results=ui.column();
        ui.add(body,results,8);
        pager=ui.row();
        previous=ui.button(tr(R.string.l10n_web_copy_previous),false,()->move(-1));
        next=ui.button(tr(R.string.l10n_web_copy_next),false,()->move(1));
        ui.weight(pager,previous,0);
        ui.weight(pager,next,8);
        ui.add(body,pager,10);
        ui.boundedAction(body,ui.button(tr(R.string.l10n_android_settings_downloads),false,()->startActivity(new Intent(this,DownloadsActivity.class))),12);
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
        pager.setVisibility(displayed==null?View.GONE:View.VISIBLE);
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
        status.setText(tr(R.string.l10n_android_ebooks_loading));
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
                    String label=count==0?tr(R.string.l10n_android_library_no_results):count==1?"1 livre":count+" livres";
                    status.setText(label+" · page "+request.page);
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(dead||isFinishing())return;
                    failedSearch=request;
                    working(false);
                    status.setText(displayed==null?tr(R.string.l10n_android_discover_unavailable)
                        :tr(R.string.l10n_android_ebooks_page_failed));
                });
            }
        });
    }

    private void renderPage(boolean archive,List<EbookCatalog.Entry> list){
        results.removeAllViews();
        if(list.isEmpty()){
            ui.add(results,ui.emptyState("book",tr(R.string.l10n_android_ebooks_broaden),
                hasNext?tr(R.string.l10n_android_ebooks_next_hint)
                    :tr(R.string.l10n_android_ebooks_empty_hint)),0);
            return;
        }
        ui.add(results,ui.sectionTitle(tr(R.string.l10n_web_copy_catalogue_results)),4);
        int width=ui.contentWidth();
        int columns=width>=840?5:width>=600?4:width>=450?3:2;
        int side=ui.rail()?MobileUi.SPACE_5:MobileUi.SPACE_4;
        int coverWidth=(width-2*side-(columns-1)*10)/columns-16;
        LinearLayout row=null;
        int count=0;
        for(EbookCatalog.Entry entry:list){
            if(count%columns==0){
                row=ui.row();
                row.setGravity(Gravity.TOP);
                ui.add(results,row,10);
            }
            LinearLayout card=ui.panel();
            ui.pad(card,8,8,8,10);
            View cover=archive?editorial.documentCover(entry.title,"epub",entry.id,"",!offlineFixture)
                :editorial.cover(entry.title,"epub","","",false);
            cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            card.addView(cover,new LinearLayout.LayoutParams(-1,ui.dp(Math.max(120,coverWidth*3/2))));
            ui.add(card,editorial.label(entry.title,15),8);
            if(!entry.author.isEmpty()){
                TextView author=ui.text(entry.author,13,ui.MUTED,false);
                author.setMaxLines(2);
                author.setEllipsize(TextUtils.TruncateAt.END);
                ui.add(card,author,4);
            }
            ui.add(card,ui.button(archive?tr(R.string.l10n_android_ebooks_formats):tr(R.string.l10n_android_ebooks_view_book),false,()->select(entry,archive)),6);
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
                .setMessage(tr(R.string.l10n_android_ebooks_gutenberg_hint))
                .setNegativeButton(tr(R.string.l10n_common_cancel),null).setPositiveButton(tr(R.string.l10n_android_ebooks_open_source),(d,w)->{
                    try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.gutenberg.org/ebooks/"+entry.id)));}
                    catch(Exception e){status.setText(tr(R.string.l10n_android_ebooks_browser_unavailable));}
                }).show();
            return;
        }
        if(offlineFixture)return;
        working(true);
        status.setText(tr(R.string.l10n_android_ebooks_checking_formats));
        worker.execute(()->{
            try{
                List<EbookCatalog.Choice> list=EbookCatalog.files(entry.id);
                runOnUiThread(()->{
                    if(dead||isFinishing())return;
                    working(false);
                    if(list.isEmpty()){
                        status.setText(tr(R.string.l10n_android_ebooks_no_formats));
                        return;
                    }
                    status.setText(tr(R.string.l10n_android_ebooks_choose_format));
                    String[] options=list.stream().map(f->f.kind.toUpperCase(Locale.ROOT)
                        +String.format(Locale.ROOT," · %.1f Mio",f.size/1048576.0)).toArray(size->new String[size]);
                    new LisbookDialog.Builder(this).setTitle(entry.title).setItems(options,(d,i)->save(entry,list.get(i)))
                        .setNegativeButton(tr(R.string.l10n_common_cancel),null).show();
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(dead||isFinishing())return;
                    working(false);
                    status.setText(tr(R.string.l10n_android_ebooks_format_error));
                });
            }
        });
    }

    private void save(EbookCatalog.Entry entry,EbookCatalog.Choice format){
        if(busy)return;
        working(true);
        status.setText(tr(R.string.l10n_android_ebooks_download_format,"format",format.kind.toUpperCase(Locale.ROOT)));
        worker.execute(()->{
            try{
                String key=new DocumentStore(this).save(entry,format);
                runOnUiThread(()->{
                    if(dead||isFinishing())return;
                    working(false);
                    status.setText(tr(R.string.l10n_android_ebooks_saved));
                    new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_android_ebooks_ready)).setNegativeButton(tr(R.string.l10n_android_ebooks_later),null)
                        .setPositiveButton(tr(R.string.l10n_web_library_read),(d,w)->open(this,key)).show();
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(dead||isFinishing())return;
                    working(false);
                    status.setText(tr(R.string.l10n_android_ebooks_download_failed));
                });
            }
        });
    }

    static void open(Context c,String key){c.startActivity(new Intent(c,MainActivity.class).putExtra("document_key",key));}
    @Override protected void onDestroy(){dead=true;worker.shutdownNow();super.onDestroy();}
    @Override protected void onStart(){super.onStart();auxiliaryAudio.start();}
    @Override protected void onStop(){auxiliaryAudio.stop();super.onStop();}
}
