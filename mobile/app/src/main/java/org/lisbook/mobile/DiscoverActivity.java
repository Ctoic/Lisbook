package org.lisbook.mobile;

import android.app.*;
import android.content.*;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.*;
import android.text.InputFilter;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

public final class DiscoverActivity extends Activity {
    private static final String[] FIELDS={"title","author","genre"};
    private static final String[] SEARCH_HINTS={"Titre du livre audio","Nom de l’auteur","Genre du livre audio"};
    private static final String[] LANGUAGES={"","English","French"};
    private static final int EMPTY_AUTOMATIC_PAGES=2;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ExecutorService catalogueWorker=Executors.newSingleThreadExecutor();
    private final ExecutorService transferWorker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancel=new AtomicBoolean();
    private final CatalogueResults catalogue=new CatalogueResults();
    private MobileUi ui;
    private EditorialUi editorial;
    private DownloadStore store;
    private ListView catalogueList;
    private BookRows bookRows;
    private ScrollView scroll;
    private LinearLayout catalogueHeader,detailHeader,detailFeedback,detailBody,detailPage,results;
    private int chapterPage,detailGeneration;
    private int cataloguePosition=-1,catalogueTop;
    private TextView status,catalogueStatus;
    private ProgressBar loading,catalogueLoading;
    private EditText search;
    private MobileUi.Choice field,language;
    private Button go,loadMore;
    private View stop;
    private boolean busy,detailMode,savedMode,downloading,active;
    private volatile boolean destroyed;
    private boolean catalogueNetwork,catalogueStarted,pageLoading,pageFailed;
    private int searchGeneration,emptyPages;
    private String lastQuery="",lastField="title";
    private Future<?> pageRequest,detailRequest;
    private CatalogueLoader catalogueLoader;
    private DetailLoader detailLoader;
    private final BroadcastReceiver updates=new BroadcastReceiver(){public void onReceive(Context c,Intent i){mini.update(i);}};
    private MobileUi.MiniPlayer mini;

    interface CatalogueLoader {
        LibriVox.CataloguePage load(String field,String query,int offset)throws Exception;
    }

    interface DetailLoader {
        BookDetail load(String id)throws Exception;
    }

    static final class BookDetail {
        final LibriVox.Book book;
        final List<LibriVox.Chapter> chapters;
        BookDetail(LibriVox.Book book,List<LibriVox.Chapter> chapters){
            this.book=book;
            this.chapters=chapters;
        }
    }

    /** Cursor and confirmed books for one submitted search. */
    static final class CatalogueResults {
        private final Map<String,LibriVox.Book> books=new LinkedHashMap<>();
        private final Set<String> hidden=new HashSet<>();
        int nextOffset;
        boolean hasNext=true;

        void clear(){
            books.clear();
            hidden.clear();
            nextOffset=0;
            hasNext=true;
        }

        void append(List<LibriVox.Book> confirmed,boolean more){
            for(LibriVox.Book book:confirmed){
                if(!hidden.contains(book.id))books.putIfAbsent(book.id,book);
            }
            hasNext=more;
            if(more)nextOffset+=LibriVox.PAGE;
        }

        List<LibriVox.Book> visible(String language){
            List<LibriVox.Book> visible=new ArrayList<>();
            for(LibriVox.Book book:books.values()){
                if(language.isEmpty()||language.equalsIgnoreCase(book.language))visible.add(book);
            }
            return visible;
        }

        void hide(String id){
            books.remove(id);
            hidden.add(id);
        }
    }

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ui=new MobileUi(this);
        editorial=new EditorialUi(this,ui);
        store=new DownloadStore(this);
        catalogueNetwork=!getIntent().getBooleanExtra("ui_test_no_network",false);
        if(catalogueNetwork){
            catalogueLoader=DiscoverActivity::verifiedPage;
            detailLoader=DiscoverActivity::fetchDetail;
        }

        LinearLayout shell=ui.column();
        shell.setBackgroundColor(MobileUi.BG);
        ui.mountShell(this,shell);
        ui.systemInsets(shell);
        scroll=new ScrollView(this);
        scroll.setVisibility(View.GONE);
        shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        detailBody=ui.column();
        ui.pad(detailBody,16,8,16,24);
        ui.content(scroll,detailBody);

        boolean wideCatalogue=ui.rail()&&ui.contentWidth()>=600
            &&getResources().getConfiguration().fontScale<=1.35f;
        LinearLayout headers=ui.column();
        catalogueHeader=ui.screenHeader("Découvrir");
        catalogueHeader.addView(catalogueAction("Téléchargements",wideCatalogue?"download":null,false,
            ()->startActivity(new Intent(this,DownloadsActivity.class))));
        headers.addView(catalogueHeader);
        detailHeader=ui.screenHeader("Livre audio");
        Button back=ui.plainBackAction("Retour au catalogue",this::returnToCatalogue);
        if(ui.contentWidth()>=450)back.setText("Retour au catalogue");
        LinearLayout.LayoutParams backParams=new LinearLayout.LayoutParams(-2,-2);
        backParams.setMarginEnd(ui.dp(8));
        detailHeader.addView(back,0,backParams);
        detailHeader.setVisibility(View.GONE);
        headers.addView(detailHeader);
        ui.pinHeader(scroll,headers);

        catalogueList=new ListView(this);
        catalogueList.setDivider(null);
        catalogueList.setSelector(android.R.color.transparent);
        catalogueList.setItemsCanFocus(true);
        catalogueList.setContentDescription("Résultats du catalogue");
        catalogueList.setFocusableInTouchMode(true);
        shell.addView(catalogueList,shell.indexOfChild(scroll),new LinearLayout.LayoutParams(-1,0,1));
        buildCatalogue(wideCatalogue);

        detailPage=ui.column();
        ui.pad(detailPage,12,6,12,8);
        detailPage.setVisibility(View.GONE);
        shell.addView(detailPage,new LinearLayout.LayoutParams(-1,0,1));

        detailFeedback=ui.row();
        detailFeedback.setVisibility(View.GONE);
        status=ui.text("",13,MobileUi.MUTED,false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        detailFeedback.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        loading=spinner("Chargement des chapitres");
        loading.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        detailFeedback.addView(loading,new LinearLayout.LayoutParams(ui.dp(22),ui.dp(22)));
        stop=ui.plainIconAction("close","Annuler le téléchargement",false,()->cancel.set(true));
        stop.setVisibility(View.GONE);
        ui.action(detailFeedback,stop,4);
        ui.add(headers,detailFeedback,4);
        results=ui.column();
        ui.add(detailBody,results,0);

        mini=ui.new MiniPlayer(this::control);
        shell.addView(mini);
        ui.placeNav(shell,null,ui.nav("Discover",tab->{
            if(tab.equals("Discover"))return;
            Intent i=new Intent(this,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("tab",tab);
            startActivity(i);
            finish();
        }));

        if(getIntent().getBooleanExtra("downloads",false)){
            startActivity(new Intent(this,LibraryActivity.class).putExtra("tab","Library").putExtra("offline",true));
            finish();
        }else if(catalogueNetwork){
            String id=getIntent().getStringExtra("book_id");
            if(DownloadStore.valid(id))openBook(id);
            else submitSearch();
        }else{
            List<LibriVox.Book> cached=new ArrayList<>();
            for(JSONObject item:new ReadingState(this).catalogue()){
                try{
                    JSONObject author=new JSONObject().put("last_name",item.optString("author"));
                    cached.add(new LibriVox.Book(new JSONObject(item.toString())
                        .put("authors",new JSONArray().put(author))));
                }catch(JSONException ignored){}
            }
            catalogueStarted=true;
            catalogue.append(cached,false);
            refreshCatalogue();
        }
    }

    private Button catalogueAction(String label,String icon,boolean primary,Runnable click){
        Button button=ui.button(label,primary,click);
        if(icon!=null){
            Drawable glyph=MobileUi.lucide(this,icon,primary?MobileUi.DARK:MobileUi.INK);
            if(glyph!=null){
                glyph.setBounds(0,0,ui.dp(18),ui.dp(18));
                button.setCompoundDrawablesRelative(glyph,null,null,null);
                button.setCompoundDrawablePadding(ui.dp(6));
            }
        }
        return button;
    }

    private void buildCatalogue(boolean wide){
        LinearLayout head=ui.column();
        ui.pad(head,0,12,0,12);
        LinearLayout hero=wide?ui.row():ui.column();
        hero.setBackground(editorial.gradient());
        ui.pad(hero,16,16,16,16);
        String description="Livres audio, ebooks et documents.";
        Button ebooks=catalogueAction("Explorer les PDF / EPUB",wide?"book":null,false,
            ()->startActivity(new Intent(this,EbookActivity.class)));
        if(wide){
            hero.addView(ui.tileIcon("audio",MobileUi.ACCENT,44));
            TextView introduction=ui.heading(description,17);
            ui.pad(introduction,12,0,12,0);
            hero.addView(introduction,new LinearLayout.LayoutParams(0,-2,1));
            hero.addView(ebooks,new LinearLayout.LayoutParams(-2,-2));
        }else{
            ui.add(hero,ui.text(description,13,MobileUi.MUTED,false),0);
            ui.add(hero,ebooks,10);
        }
        ui.add(head,hero,0);

        LinearLayout searchPanel=ui.column();
        searchPanel.setBackground(ui.shape(MobileUi.SURFACE,16,MobileUi.LINE));
        ui.pad(searchPanel,12,12,12,12);
        search=new EditText(this);
        search.setSingleLine(true);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        search.setHint(SEARCH_HINTS[0]);
        search.setTextColor(MobileUi.INK);
        search.setHintTextColor(MobileUi.MUTED);
        search.setTextSize(15);
        search.setBackground(ui.shape(MobileUi.ELEVATED,12,MobileUi.LINE));
        search.setMinimumHeight(ui.dp(48));
        ui.pad(search,12,10,12,10);
        LinearLayout filters=wide?ui.row():ui.column();
        filters.setVisibility(View.GONE);
        field=ui.new Choice("Rechercher par",new String[]{"Titre","Auteur","Genre"});
        field.onChange(()->search.setHint(SEARCH_HINTS[field.getSelectedItemPosition()]));
        language=ui.new Choice("Langue",new String[]{"Toutes les langues","Anglais","Français"});
        if(wide){
            ui.weight(filters,field,0);
            ui.weight(filters,language,8);
        }else{
            ui.add(filters,field,8);
            ui.add(filters,language,6);
        }
        language.onChange(()->{
            emptyPages=0;
            refreshCatalogue();
        });
        LinearLayout searchActions=ui.row();
        Button filterButton=ui.button("Filtres",false,()->{});
        filterButton.setContentDescription("Afficher les filtres de recherche");
        filterButton.setOnClickListener(v->{
            boolean show=filters.getVisibility()!=View.VISIBLE;
            filters.setVisibility(show?View.VISIBLE:View.GONE);
            filterButton.setText(show?"Masquer les filtres":"Filtres");
            filterButton.setContentDescription(show?"Masquer les filtres de recherche":"Afficher les filtres de recherche");
        });
        go=catalogueAction("Rechercher",wide?"search":null,true,this::submitSearch);
        if(wide){
            ui.weight(searchActions,search,0);
            LinearLayout.LayoutParams filterParams=new LinearLayout.LayoutParams(-2,-2);
            filterParams.setMarginStart(ui.dp(8));
            searchActions.addView(filterButton,filterParams);
            LinearLayout.LayoutParams searchParams=new LinearLayout.LayoutParams(-2,-2);
            searchParams.setMarginStart(ui.dp(8));
            searchActions.addView(go,searchParams);
            ui.add(searchPanel,searchActions,0);
        }else{
            ui.add(searchPanel,search,0);
            ui.weight(searchActions,filterButton,0);
            ui.weight(searchActions,go,8);
            ui.add(searchPanel,searchActions,8);
        }
        ui.add(searchPanel,filters,wide?8:0);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((v,action,event)->{
            if(action!=EditorInfo.IME_ACTION_SEARCH)return false;
            submitSearch();
            return true;
        });
        ui.add(head,searchPanel,12);
        TextView catalogueTitle=ui.heading("Catalogue LibriVox",20);
        if(Build.VERSION.SDK_INT>=28)catalogueTitle.setAccessibilityHeading(true);
        ui.add(head,catalogueTitle,16);
        catalogueList.addHeaderView(contentBlock(head),null,false);

        LinearLayout footer=ui.column();
        ui.pad(footer,0,6,0,20);
        catalogueStatus=ui.text("Recherchez un livre audio dans le catalogue LibriVox.",13,MobileUi.MUTED,false);
        catalogueStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(footer,catalogueStatus,0);
        catalogueLoading=spinner("Chargement du catalogue");
        addSpinner(footer,catalogueLoading);
        loadMore=ui.button("Charger plus",false,()->{
            emptyPages=0;
            requestPage();
        });
        loadMore.setVisibility(View.GONE);
        ui.boundedAction(footer,loadMore,8);
        ui.boundedAction(footer,ui.button("À propos de LibriVox",false,()->new LisbookDialog.Builder(this)
            .setTitle("LibriVox / Internet Archive")
            .setMessage("Les enregistrements sont dans le domaine public aux États-Unis. Vérifiez les droits dans votre pays. Les téléchargements utilisent votre connexion Internet et sont stockés localement.")
            .setPositiveButton("Fermer",null).show()),12);
        catalogueList.addFooterView(contentBlock(footer),null,false);

        bookRows=new BookRows();
        catalogueList.setAdapter(bookRows);
        catalogueList.setOnScrollListener(new AbsListView.OnScrollListener(){
            @Override public void onScrollStateChanged(AbsListView view,int state){}
            @Override public void onScroll(AbsListView view,int first,int visible,int total){maybeLoadMore();}
        });
        catalogueList.requestFocus();
    }

    private FrameLayout contentBlock(View content){
        int horizontalPadding=ui.dp(ui.rail()?48:32);
        int preferredWidth=ui.dp(ui.contentWidth())-horizontalPadding;
        FrameLayout frame=new FrameLayout(this){
            @Override protected void onMeasure(int w,int h){
                FrameLayout.LayoutParams params=(FrameLayout.LayoutParams)content.getLayoutParams();
                int available=MeasureSpec.getMode(w)==MeasureSpec.UNSPECIFIED?preferredWidth:MeasureSpec.getSize(w)-horizontalPadding;
                params.width=Math.max(0,Math.min(preferredWidth,available));
                super.onMeasure(w,h);
            }
        };
        frame.addView(content,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER_HORIZONTAL));
        return frame;
    }

    private ProgressBar spinner(String description){
        ProgressBar spinner=new ProgressBar(this);
        spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(MobileUi.ACCENT));
        spinner.setContentDescription(description);
        spinner.setVisibility(View.GONE);
        return spinner;
    }

    private void addSpinner(LinearLayout parent,ProgressBar spinner){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(ui.dp(36),ui.dp(36));
        params.gravity=Gravity.CENTER_HORIZONTAL;
        params.topMargin=ui.dp(6);
        parent.addView(spinner,params);
    }

    void setCatalogueLoaderForTest(CatalogueLoader loader){
        if(catalogueNetwork)throw new IllegalStateException("Test data requires an offline activity");
        catalogueLoader=Objects.requireNonNull(loader);
        submitSearch();
    }

    private static LibriVox.CataloguePage verifiedPage(String field,String query,int offset)throws Exception{
        LibriVox.CataloguePage page=LibriVox.cataloguePage(field,query,offset,null);
        List<LibriVox.Book> confirmed=LibriVox.available(page.books);
        // Opening a book fetches its current chapters. Retain only card metadata across the feed.
        for(LibriVox.Book book:confirmed)book.sections=null;
        return new LibriVox.CataloguePage(confirmed,page.hasNext);
    }

    private void dismissSearchKeyboard(){
        InputMethodManager keyboard=getSystemService(InputMethodManager.class);
        if(keyboard!=null)keyboard.hideSoftInputFromWindow(search.getWindowToken(),0);
        search.clearFocus();
    }

    private void submitSearch(){
        if(busy||catalogueLoader==null)return;
        dismissSearchKeyboard();
        catalogueList.requestFocus();
        if(pageRequest!=null)pageRequest.cancel(true);
        searchGeneration++;
        catalogueStarted=true;
        pageLoading=false;
        pageFailed=false;
        emptyPages=0;
        lastQuery=search.getText().toString().trim();
        lastField=FIELDS[field.getSelectedItemPosition()];
        cataloguePosition=-1;
        catalogue.clear();
        showCatalogue();
        catalogueList.setSelection(0);
        requestPage();
    }

    private void maybeLoadMore(){
        if(!active||busy||detailMode||savedMode||pageFailed||emptyPages>=EMPTY_AUTOMATIC_PAGES
            ||catalogueList.getVisibility()!=View.VISIBLE||catalogueList.getLastVisiblePosition()<catalogueList.getCount()-2)return;
        requestPage();
    }

    private void requestPage(){
        if(destroyed||catalogueLoader==null||!catalogueStarted||pageLoading||!catalogue.hasNext||busy||detailMode||savedMode)return;
        pageLoading=true;
        pageFailed=false;
        refreshCatalogueStatus();
        final int generation=searchGeneration,offset=catalogue.nextOffset;
        final String query=lastQuery,by=lastField;
        final CatalogueLoader loader=catalogueLoader;
        pageRequest=catalogueWorker.submit(()->{
            try{
                LibriVox.CataloguePage page=loader.load(by,query,offset);
                runOnUiThread(()->{
                    if(destroyed||generation!=searchGeneration)return;
                    int previous=bookRows.books.size();
                    catalogue.append(page.books,page.hasNext);
                    List<LibriVox.Book> visible=catalogue.visible(LANGUAGES[language.getSelectedItemPosition()]);
                    emptyPages=visible.size()==previous?emptyPages+1:0;
                    pageLoading=false;
                    bindCatalogue(visible);
                    if(catalogueNetwork&&query.isEmpty()&&!page.books.isEmpty())new ReadingState(this).catalogue(catalogue.visible(""));
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(destroyed||generation!=searchGeneration)return;
                    pageLoading=false;
                    pageFailed=true;
                    refreshCatalogueStatus();
                });
            }
        });
    }

    private void refreshCatalogue(){
        bindCatalogue(catalogue.visible(LANGUAGES[language.getSelectedItemPosition()]));
    }

    private void bindCatalogue(List<LibriVox.Book> books){
        bookRows.books=books;
        bookRows.notifyDataSetChanged();
        refreshCatalogueStatus();
        if(active)catalogueList.post(this::maybeLoadMore);
    }

    private void refreshCatalogueStatus(){
        int count=bookRows.books.size();
        String label=count==1?"1 livre audio vérifié":count+" livres audio vérifiés";
        if(pageLoading)label=count==0?"Vérification des livres audio…":label+" · Chargement de la suite…";
        else if(pageFailed)label=count==0?"Catalogue indisponible. Réessayez.":label+" · Impossible de charger la suite.";
        else if(!catalogueStarted)label="Recherchez un livre audio dans le catalogue LibriVox.";
        else if(count==0)label=catalogue.hasNext?"Aucun résultat pour le moment.":"Aucun livre audio vérifié pour cette recherche.";
        else if(!catalogue.hasNext)label+=" · Fin des résultats";
        catalogueStatus.setText(label);
        catalogueLoading.setVisibility(pageLoading?View.VISIBLE:View.GONE);
        loadMore.setText(pageFailed?"Réessayer":"Charger plus");
        loadMore.setVisibility(catalogueStarted&&!pageLoading&&catalogue.hasNext?View.VISIBLE:View.GONE);
    }

    private void showCatalogue(){
        detailMode=false;
        savedMode=false;
        detailPage.setVisibility(View.GONE);
        detailHeader.setVisibility(View.GONE);
        detailFeedback.setVisibility(View.GONE);
        scroll.setVisibility(View.GONE);
        catalogueHeader.setVisibility(View.VISIBLE);
        catalogueList.setVisibility(View.VISIBLE);
        refreshCatalogue();
        if(cataloguePosition>=0){
            int position=Math.min(cataloguePosition,Math.max(0,catalogueList.getCount()-2));
            View first=catalogueList.getChildAt(0);
            if(first==null||catalogueList.getFirstVisiblePosition()!=position||first.getTop()!=catalogueTop){
                catalogueList.setSelectionFromTop(position,catalogueTop-catalogueList.getPaddingTop());
            }
            cataloguePosition=-1;
        }
    }

    private final class BookRows extends BaseAdapter {
        private final int columns=ui.contentWidth()>=840?5:ui.contentWidth()>=600?4:ui.contentWidth()>=450?3:2;
        private List<LibriVox.Book> books=Collections.emptyList();

        @Override public int getCount(){return (books.size()+columns-1)/columns;}
        @Override public LibriVox.Book getItem(int position){return books.get(position*columns);}
        @Override public long getItemId(int position){return position;}

        @Override public View getView(int position,View recycled,ViewGroup parent){
            FrameLayout item;
            LinearLayout row;
            if(recycled instanceof FrameLayout&&recycled.getTag() instanceof LinearLayout){
                item=(FrameLayout)recycled;
                row=(LinearLayout)item.getTag();
            }else{
                row=ui.row();
                row.setGravity(Gravity.TOP);
                ui.pad(row,0,0,0,12);
                for(int i=0;i<columns;i++)ui.weight(row,ui.column(),i==0?0:10);
                item=contentBlock(row);
                item.setTag(row);
            }
            for(int i=0;i<columns;i++){
                LinearLayout slot=(LinearLayout)row.getChildAt(i);
                int index=position*columns+i;
                LibriVox.Book book=index<books.size()?books.get(index):null;
                if(slot.getTag()==book)continue;
                slot.setTag(book);
                slot.removeAllViews();
                if(book!=null)slot.addView(bookCard(book,columns));
            }
            return item;
        }
    }

    private LinearLayout bookCard(LibriVox.Book book,int columns){
        LinearLayout card=ui.column();
        card.setBackground(ui.ripple(MobileUi.SURFACE,14,MobileUi.LINE));
        ui.pad(card,8,8,8,10);
        int side=ui.rail()?24:16;
        int width=(ui.contentWidth()-2*side-(columns-1)*10)/columns;
        FrameLayout cover=editorial.cover(book.title,"audio",book.id,book.cover,catalogueNetwork);
        cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        card.addView(cover,new LinearLayout.LayoutParams(-1,ui.dp(Math.max(96,width-16))));
        TextView title=editorial.label(book.title,15);
        ui.add(card,title,8);
        TextView author=ui.text(book.author,13,MobileUi.MUTED,false);
        author.setMaxLines(2);
        author.setEllipsize(TextUtils.TruncateAt.END);
        ui.add(card,author,4);
        if(!book.duration.isEmpty())ui.add(card,ui.text(book.language+" · "+book.duration,11,MobileUi.MUTED,false),5);
        else ui.add(card,ui.text(book.language,11,MobileUi.MUTED,false),5);
        card.setContentDescription(book.title+", "+book.author+", Voir les chapitres");
        card.setFocusable(true);
        card.setOnClickListener(v->openBook(book.id));
        return card;
    }

    private void control(String action){try{startService(new Intent(this,AudioService.class).setAction(action));}catch(Exception ignored){}}
    private void play(String book,String chapter,String title){
        try{startForegroundService(new Intent(this,AudioService.class).setAction(AudioService.OPEN).setData(store.uri(book,chapter)).putExtra("title",title));setDetailStatus("Lecture hors ligne");startActivity(new Intent(this,PlayerActivity.class));}
        catch(Exception e){setDetailStatus("Lecture indisponible");}
    }

    private void setBusy(boolean value){
        busy=value;
        loading.setVisibility(value?View.VISIBLE:View.GONE);
        go.setEnabled(!value);
        updateDetailFeedback();
    }

    private void setDetailStatus(String message){
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setText(message);
        updateDetailFeedback();
    }

    private void updateDetailFeedback(){
        boolean hasMessage=status.length()>0;
        status.setVisibility(hasMessage?View.VISIBLE:View.GONE);
        boolean show=detailHeader.getVisibility()==View.VISIBLE
            &&(hasMessage||busy||stop.getVisibility()==View.VISIBLE);
        detailFeedback.setVisibility(show?View.VISIBLE:View.GONE);
    }

    private boolean currentDetail(int generation){
        return !destroyed&&!isFinishing()&&generation==detailGeneration;
    }

    void setDetailLoaderForTest(DetailLoader loader){
        if(catalogueNetwork)throw new IllegalStateException("Test data requires an offline activity");
        detailLoader=Objects.requireNonNull(loader);
    }

    private static BookDetail fetchDetail(String id)throws Exception{
        List<LibriVox.Book> list=LibriVox.catalogue("title","",0,id);
        if(list.isEmpty())throw new IllegalStateException();
        LibriVox.Book book=list.get(0);
        return new BookDetail(book,LibriVox.chapters(book));
    }

    private void openBook(String id){
        if(busy||detailLoader==null)return;
        dismissSearchKeyboard();
        detailMode=true;
        useDetailPane(false);
        results.removeAllViews();
        scroll.scrollTo(0,0);
        setBusy(true);
        setDetailStatus("Chargement des chapitres…");
        int generation=++detailGeneration;
        DetailLoader loader=detailLoader;
        detailRequest=worker.submit(()->{
            try{
                BookDetail detail=loader.load(id);
                runOnUiThread(()->{
                    if(!currentDetail(generation))return;
                    setBusy(false);
                    chapterPage=0;
                    renderChapters(detail.book,detail.chapters);
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(!currentDetail(generation))return;
                    setBusy(false);
                    setDetailStatus("Impossible de charger les chapitres.");
                    ui.add(results,ui.button("Réessayer",true,()->openBook(id)),8);
                });
            }
        });
    }

    private void returnToCatalogue(){
        detailGeneration++;
        if(detailRequest!=null){
            detailRequest.cancel(true);
            detailRequest=null;
        }
        setBusy(false);
        stop.setVisibility(View.GONE);
        if(catalogueStarted)showCatalogue();
        else submitSearch();
    }

    private void useDetailPane(boolean split){
        if(catalogueList.getVisibility()==View.VISIBLE){
            View first=catalogueList.getChildAt(0);
            if(first!=null){
                cataloguePosition=catalogueList.getFirstVisiblePosition();
                catalogueTop=first.getTop();
            }
        }
        LinearLayout target=split?detailPage:detailBody;
        if(results.getParent()!=target){
            ((ViewGroup)results.getParent()).removeView(results);
            target.addView(results,new LinearLayout.LayoutParams(-1,split?0:-2,split?1:0));
        }
        catalogueList.setVisibility(View.GONE);
        catalogueHeader.setVisibility(View.GONE);
        detailHeader.setVisibility(View.VISIBLE);
        detailPage.setVisibility(split?View.VISIBLE:View.GONE);
        scroll.setVisibility(split?View.GONE:View.VISIBLE);
    }
    private void renderChapters(LibriVox.Book book,List<LibriVox.Chapter> chapters){
        ChapterQueue.remember(book.id,chapters);
        boolean split=ui.rail()&&ui.contentWidth()>=600&&!chapters.isEmpty();
        useDetailPane(split);
        detailMode=true;
        results.removeAllViews();
        setDetailStatus("");

        LinearLayout detail=split?ui.row():ui.column();
        detail.setGravity(Gravity.TOP);
        LinearLayout summary=ui.column(),tracks=ui.column();
        if(split){
            ScrollView summaryScroll=new ScrollView(this),trackScroll=new ScrollView(this);
            summaryScroll.setFillViewport(true);
            trackScroll.setFillViewport(true);
            summaryScroll.setVerticalScrollBarEnabled(false);
            summaryScroll.addView(summary,new ScrollView.LayoutParams(-1,-2));
            trackScroll.addView(tracks,new ScrollView.LayoutParams(-1,-2));
            detail.addView(summaryScroll,new LinearLayout.LayoutParams(ui.dp(ui.contentWidth()>=800?280:220),-1));
            LinearLayout.LayoutParams trackParams=new LinearLayout.LayoutParams(0,-1,1);
            trackParams.setMarginStart(ui.dp(24));
            detail.addView(trackScroll,trackParams);
            results.addView(detail,new LinearLayout.LayoutParams(-1,0,1));
        }else{
            detail.addView(summary,new LinearLayout.LayoutParams(-1,-2));
            ui.add(detail,tracks,24);
            ui.add(results,detail,8);
        }
        addBookSummary(summary,book,split);
        if(chapters.isEmpty()){
            ui.add(tracks,ui.heading("Aucun chapitre disponible",18),0);
            ui.add(tracks,ui.button("Masquer ce livre des résultats",false,()->{
                catalogue.hide(book.id);
                new ReadingState(this).hideCatalogue(book.id);
                returnToCatalogue();
            }),8);
            return;
        }

        LinearLayout actions=ui.row();
        Button listen=catalogueAction("Écouter","play",true,()->playChapter(chapters.get(0)));
        ui.weight(actions,listen,0);
        Runnable refresh=()->renderChapters(book,chapters);
        View downloadNext=ui.plainIconAction("download","Télécharger le prochain chapitre manquant",false,()->{
            for(LibriVox.Chapter chapter:chapters){
                if(!store.saved(chapter.book,chapter.number)){
                    confirm(chapter,refresh);
                    return;
                }
            }
            setDetailStatus("Tous les chapitres sont enregistrés.");
        });
        ui.action(actions,downloadNext,8);
        ui.add(summary,actions,16);

        int total=chapters.size();
        TextView heading=ui.heading(total==1?"1 chapitre":total+" chapitres",20);
        if(Build.VERSION.SDK_INT>=28)heading.setAccessibilityHeading(true);
        ui.add(tracks,heading,0);
        int start=chapterPage*12;
        int end=Math.min(start+12,total);
        for(int index=start;index<end;index++){
            View separator=new View(this);
            separator.setBackgroundColor(MobileUi.LINE);
            LinearLayout.LayoutParams rule=new LinearLayout.LayoutParams(-1,ui.dp(1));
            if(index==start)rule.topMargin=ui.dp(8);
            tracks.addView(separator,rule);
            ui.add(tracks,chapterRow(chapters.get(index),refresh),0);
        }
        if(total>12){
            LinearLayout pages=ui.row();
            View previous=ui.plainIconAction("previous","Chapitres précédents",false,()->{
                chapterPage--;
                renderChapters(book,chapters);
            });
            previous.setEnabled(chapterPage>0);
            if(!previous.isEnabled())previous.setAlpha(.35f);
            ui.action(pages,previous,0);
            TextView number=ui.text((chapterPage+1)+" / "+((total+11)/12),13,MobileUi.MUTED,false);
            number.setGravity(Gravity.CENTER);
            pages.addView(number,new LinearLayout.LayoutParams(0,-2,1));
            View next=ui.plainIconAction("next","Autres chapitres",false,()->{
                chapterPage++;
                renderChapters(book,chapters);
            });
            next.setEnabled(end<total);
            if(!next.isEnabled())next.setAlpha(.35f);
            ui.action(pages,next,0);
            ui.add(tracks,pages,8);
        }
        scroll.smoothScrollTo(0,0);
    }

    private void addBookSummary(LinearLayout summary,LibriVox.Book book,boolean split){
        LinearLayout header=split?ui.column():ui.row();
        header.setGravity(split?Gravity.CENTER_HORIZONTAL:Gravity.TOP);
        FrameLayout cover=editorial.cover(book.title,"audio",book.id,book.cover,catalogueNetwork);
        cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        header.addView(cover,new LinearLayout.LayoutParams(ui.dp(split?156:100),ui.dp(split?184:122)));

        LinearLayout meta=ui.column();
        ui.pad(meta,split?0:14,split?12:4,0,0);
        TextView title=ui.heading(book.title,23);
        if(Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);
        ui.add(meta,title,0);
        if(!book.author.isEmpty())ui.add(meta,ui.text(book.author,14,MobileUi.MUTED,false),5);
        String languageAndDuration=book.duration.isEmpty()?book.language:book.language+" · "+book.duration;
        ui.add(meta,ui.text(languageAndDuration,12,MobileUi.MUTED,false),6);
        header.addView(meta,split?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));
        summary.addView(header);
    }

    private LinearLayout chapterRow(LibriVox.Chapter chapter,Runnable refresh){
        boolean saved=store.saved(chapter.book,chapter.number);
        LinearLayout row=ui.row();
        row.setMinimumHeight(ui.dp(56));
        TextView number=ui.text(chapter.number,13,MobileUi.MUTED,true);
        number.setMinWidth(ui.dp(30));
        row.addView(number,new LinearLayout.LayoutParams(-2,-2));

        LinearLayout info=ui.column();
        ui.pad(info,4,8,8,8);
        String label=chapter.title.replaceFirst("^[0-9]+[_. -]+","").replace('_',' ').trim();
        TextView title=ui.heading(label.isEmpty()?chapter.title:label,14);
        title.setMaxLines(3);
        title.setEllipsize(TextUtils.TruncateAt.END);
        ui.add(info,title,0);
        if(saved)ui.add(info,ui.text("Hors ligne",11,MobileUi.ACCENT,false),3);
        row.addView(info,new LinearLayout.LayoutParams(0,-2,1));

        String playLabel=(saved?"Écouter hors ligne ":"Écouter en ligne ")+chapter.title;
        ui.action(row,ui.plainIconAction("play",playLabel,saved,()->playChapter(chapter)),0);
        if(saved){
            row.addView(new View(this),new LinearLayout.LayoutParams(ui.dp(52),ui.dp(48)));
        }else{
            ui.action(row,ui.plainIconAction("download","Télécharger "+chapter.title,false,
                ()->confirm(chapter,refresh)),4);
        }
        return row;
    }

    private void playChapter(LibriVox.Chapter chapter){
        if(busy)return;
        if(store.saved(chapter.book,chapter.number)){
            play(chapter.book,chapter.number,chapter.bookTitle+" · "+chapter.title);
        }else stream(chapter);
    }

    private void stream(LibriVox.Chapter c){
        if(busy)return;
        setBusy(true);
        setDetailStatus("Connexion au serveur audio…");
        int generation=detailGeneration;
        detailRequest=worker.submit(()->{
            try{
                String url=LibriVox.resolveStream(c.url);
                runOnUiThread(()->{
                    if(!currentDetail(generation))return;
                    setBusy(false);
                    try{
                        startForegroundService(new Intent(this,AudioService.class).setAction(AudioService.OPEN)
                            .setData(Uri.parse(url)).putExtra("title",c.bookTitle+" · "+c.title)
                            .putExtra("book_id",c.book).putExtra("chapter_number",c.number).putExtra("cover_url",c.cover));
                        setDetailStatus("Lecture en ligne");
                        startActivity(new Intent(this,PlayerActivity.class));
                    }catch(Exception e){setDetailStatus("Lecture en ligne indisponible");}
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(!currentDetail(generation))return;
                    setBusy(false);
                    setDetailStatus("Audio en ligne indisponible. Essayez de le télécharger.");
                });
            }
        });
    }

    private void confirm(LibriVox.Chapter c,Runnable after){
        if(busy)return;
        if(downloading){
            setDetailStatus("Un téléchargement est déjà en cours.");
            return;
        }
        new LisbookDialog.Builder(this).setTitle("Télécharger ?")
            .setMessage("Le chapitre sera disponible hors ligne. Jusqu’à 100 Mio par chapitre. Vérifiez les droits applicables dans votre pays.")
            .setNegativeButton("Annuler",null).setPositiveButton("Télécharger",(d,w)->download(c,after)).show();
    }

    private void download(LibriVox.Chapter c,Runnable after){
        if(busy||downloading)return;
        downloading=true;
        setBusy(true);
        cancel.set(false);
        stop.setVisibility(View.VISIBLE);
        setDetailStatus("Téléchargement… Le chapitre sera disponible dans la bibliothèque.");
        int generation=detailGeneration;
        transferWorker.execute(()->{
            String message;
            try{
                store.save(c,(bytes,total)->runOnUiThread(()->{
                    if(!currentDetail(generation))return;
                    status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_NONE);
                    status.setText(String.format(Locale.ROOT,"Téléchargement %.1f Mio%s",
                        bytes/1048576.0,total>0?String.format(Locale.ROOT," / %.1f Mio",total/1048576.0):""));
                }),cancel);
                message="Chapitre enregistré hors ligne";
            }catch(Exception e){
                message=cancel.get()?"Téléchargement annulé":LibriVox.downloadError(e);
                android.util.Log.w("LisbookDownload","book="+c.book+" chapter="+c.number+" "+message);
            }
            String result=message;
            runOnUiThread(()->{
                downloading=false;
                if(!currentDetail(generation))return;
                setBusy(false);
                stop.setVisibility(View.GONE);
                after.run();
                setDetailStatus(result);
            });
        });
    }
    private void showSaved(){if(busy)return;useDetailPane(false);savedMode=true;detailMode=false;results.removeAllViews();setBusy(false);List<JSONObject> list=store.list();setDetailStatus(list.size()+" downloaded chapters · no internet needed");
        if(list.isEmpty())ui.add(results,ui.text("No downloads yet. Search online to add a chapter.",15,MobileUi.MUTED,false),8);
        for(JSONObject item:list){LinearLayout row=ui.column();ui.pad(row,14,12,14,12);row.setBackground(ui.shape(MobileUi.SURFACE,14,MobileUi.LINE));row.addView(ui.heading(item.optString("bookTitle"),17));ui.add(row,ui.text(item.optString("title")+" · "+item.optString("author"),13,MobileUi.MUTED,false),6);ui.add(row,ui.button("Écouter hors ligne",true,()->play(item.optString("book"),item.optString("number"),item.optString("bookTitle")+" · "+item.optString("title"))),10);ui.add(row,ui.button("Supprimer le téléchargement",false,()->new LisbookDialog.Builder(this).setTitle("Supprimer ce téléchargement ?").setMessage("Seul le chapitre LibriVox enregistré est supprimé. Vos dossiers liés restent intacts.").setNegativeButton("Annuler",null).setPositiveButton("Supprimer",(d,w)->{
                if(busy)return;setBusy(true);worker.execute(()->{String message;try{store.remove(item.optString("book"),item.optString("number"));message="Téléchargement supprimé";}catch(Exception e){message="Impossible de supprimer le téléchargement";}final String m=message;runOnUiThread(()->{if(destroyed)return;setBusy(false);showSaved();setDetailStatus(m);});});
            }).show()),8);ui.add(results,row,8);}
    }
    @Override public void onBackPressed(){if(detailMode||savedMode)returnToCatalogue();else super.onBackPressed();}
    @Override protected void onStart(){super.onStart();active=true;catalogueList.post(this::maybeLoadMore);IntentFilter f=new IntentFilter(AudioService.STATE);if(Build.VERSION.SDK_INT>=33)registerReceiver(updates,f,AudioService.STATE_PERMISSION,null,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(updates,f,AudioService.STATE_PERMISSION,null);AudioService.requestState(this);}
    @Override protected void onStop(){active=false;unregisterReceiver(updates);super.onStop();}
    @Override protected void onDestroy(){destroyed=true;catalogueWorker.shutdownNow();worker.shutdownNow();if(downloading)transferWorker.shutdown();else transferWorker.shutdownNow();super.onDestroy();}
}
