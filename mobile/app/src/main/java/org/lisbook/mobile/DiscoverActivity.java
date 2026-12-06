package org.lisbook.mobile;

import android.app.*;
import android.content.*;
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

public final class DiscoverActivity extends AppearanceActivity {
    private String tr(int id,Object... args){return AppLanguage.text(this,id,args);}
    private static final String[] FIELDS={"title","author","genre"};
    private static final int[] SEARCH_HINTS={R.string.l10n_android_discover_title_hint,R.string.l10n_android_discover_author_hint,R.string.l10n_android_discover_genre_hint};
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
    private LinearLayout catalogueHeader,catalogueEmpty,detailHeader,detailFeedback,detailBody,detailPage,results;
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

        LinearLayout shell=ui.mountPage(this);
        scroll=new ScrollView(this);
        scroll.setVisibility(View.GONE);
        shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        detailBody=ui.column();
        ui.contentInsets(detailBody,8,24);
        ui.content(scroll,detailBody);

        boolean wideCatalogue=ui.rail()&&ui.contentWidth()>=600
            &&getResources().getConfiguration().fontScale<=1.35f;
        LinearLayout headers=ui.column();
        catalogueHeader=ui.screenHeader(tr(R.string.l10n_navigation_discover));
        catalogueHeader.addView(catalogueAction(tr(R.string.l10n_android_settings_downloads),wideCatalogue?R.drawable.lucide_download:0,false,
            ()->startActivity(new Intent(this,DownloadsActivity.class))));
        headers.addView(catalogueHeader);
        detailHeader=ui.screenHeader(tr(R.string.l10n_web_copy_audiobook));
        Button back=ui.plainBackAction(tr(R.string.l10n_web_catalogue_back),this::returnToCatalogue);
        if(ui.contentWidth()>=450)back.setText(tr(R.string.l10n_web_catalogue_back));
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
        catalogueList.setContentDescription(tr(R.string.l10n_web_copy_catalogue_results));
        catalogueList.setFocusableInTouchMode(true);
        shell.addView(catalogueList,shell.indexOfChild(scroll),new LinearLayout.LayoutParams(-1,0,1));
        buildCatalogue(wideCatalogue);

        detailPage=ui.column();
        ui.contentInsets(detailPage,6,8);
        detailPage.setVisibility(View.GONE);
        shell.addView(detailPage,new LinearLayout.LayoutParams(-1,0,1));

        detailFeedback=ui.row();
        detailFeedback.setVisibility(View.GONE);
        status=ui.statusText("");
        detailFeedback.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        loading=spinner();
        detailFeedback.addView(loading,new LinearLayout.LayoutParams(ui.dp(22),ui.dp(22)));
        stop=ui.plainIconAction("close",tr(R.string.l10n_web_copy_cancel_download),false,()->cancel.set(true));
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

    private Button catalogueAction(String label,int icon,boolean primary,Runnable click){
        return icon==0?ui.button(label,primary,click):ui.iconLabelButton(label,icon,primary,click);
    }

    private void buildCatalogue(boolean wide){
        LinearLayout head=ui.column();
        ui.pad(head,0,12,0,12);
        LinearLayout hero=wide?ui.row():ui.column();
        hero.setBackground(editorial.gradient());
        ui.pad(hero,16,16,16,16);
        String description=tr(R.string.l10n_android_discover_intro);
        Button ebooks=catalogueAction(tr(R.string.l10n_android_discover_explore_documents),wide?R.drawable.lucide_book_open:0,false,
            ()->startActivity(new Intent(this,EbookActivity.class)));
        if(wide){
            hero.addView(ui.tileIcon("audio",ui.ACCENT,44));
            TextView introduction=ui.heading(description,17);
            ui.pad(introduction,12,0,12,0);
            hero.addView(introduction,new LinearLayout.LayoutParams(0,-2,1));
            hero.addView(ebooks,new LinearLayout.LayoutParams(-2,-2));
        }else{
            ui.add(hero,ui.text(description,13,ui.MUTED,false),0);
            ui.add(hero,ebooks,10);
        }
        ui.add(head,hero,0);

        LinearLayout searchPanel=ui.panel();
        ui.pad(searchPanel,MobileUi.SPACE_3,MobileUi.SPACE_3,MobileUi.SPACE_3,MobileUi.SPACE_3);
        search=new EditText(this);
        search.setSingleLine(true);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        search.setHint(tr(SEARCH_HINTS[0]));
        ui.styleInput(search);
        LinearLayout filters=wide?ui.row():ui.column();
        filters.setVisibility(View.GONE);
        field=ui.new Choice(tr(R.string.l10n_web_copy_search_by),new String[]{tr(R.string.l10n_web_copy_title),tr(R.string.l10n_web_copy_author),tr(R.string.l10n_web_copy_genre)});
        field.onChange(()->search.setHint(tr(SEARCH_HINTS[field.getSelectedItemPosition()])));
        language=ui.new Choice(tr(R.string.l10n_settings_language),new String[]{tr(R.string.l10n_web_copy_all_languages),tr(R.string.l10n_web_copy_english),tr(R.string.l10n_android_discover_french)});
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
        Button filterButton=ui.button(tr(R.string.l10n_android_discover_filters),false,()->{});
        filterButton.setContentDescription(tr(R.string.l10n_android_discover_show_filters));
        filterButton.setOnClickListener(v->{
            boolean show=filters.getVisibility()!=View.VISIBLE;
            filters.setVisibility(show?View.VISIBLE:View.GONE);
            filterButton.setText(show?tr(R.string.l10n_android_discover_hide_filters):tr(R.string.l10n_android_discover_filters));
            filterButton.setContentDescription(show?tr(R.string.l10n_android_discover_hide_search_filters):tr(R.string.l10n_android_discover_show_filters));
        });
        go=catalogueAction(tr(R.string.l10n_common_search),wide?R.drawable.lucide_search:0,true,this::submitSearch);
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
        ui.add(head,ui.sectionTitle(tr(R.string.l10n_android_discover_catalogue)),16);
        catalogueList.addHeaderView(contentBlock(head),null,false);

        LinearLayout footer=ui.column();
        ui.pad(footer,0,6,0,20);
        LinearLayout feedback=ui.row();
        catalogueStatus=ui.statusText(tr(R.string.l10n_android_discover_catalogue_search));
        feedback.addView(catalogueStatus,new LinearLayout.LayoutParams(0,-2,1));
        catalogueLoading=spinner();
        LinearLayout.LayoutParams progressParams=new LinearLayout.LayoutParams(ui.dp(22),ui.dp(22));
        progressParams.setMarginStart(ui.dp(8));
        feedback.addView(catalogueLoading,progressParams);
        ui.add(footer,feedback,0);
        catalogueEmpty=ui.emptyState("audio",tr(R.string.l10n_android_discover_empty),
            tr(R.string.l10n_android_library_empty_search));
        catalogueEmpty.setVisibility(View.GONE);
        ui.add(footer,catalogueEmpty,0);
        loadMore=ui.button(tr(R.string.l10n_android_discover_load_more),false,()->{
            emptyPages=0;
            requestPage();
        });
        loadMore.setVisibility(View.GONE);
        ui.boundedAction(footer,loadMore,8);
        ui.boundedAction(footer,ui.button(tr(R.string.l10n_android_discover_about),false,()->new LisbookDialog.Builder(this)
            .setTitle("LibriVox / Internet Archive")
            .setMessage(tr(R.string.l10n_android_discover_rights))
            .setPositiveButton(tr(R.string.l10n_common_close),null).show()),12);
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
        int preferredWidth=ui.dp(ui.contentWidth());
        FrameLayout frame=new FrameLayout(this){
            @Override protected void onMeasure(int w,int h){
                FrameLayout.LayoutParams params=(FrameLayout.LayoutParams)content.getLayoutParams();
                int available=MeasureSpec.getMode(w)==MeasureSpec.UNSPECIFIED?preferredWidth:MeasureSpec.getSize(w);
                int horizontalPadding=getPaddingLeft()+getPaddingRight();
                params.width=Math.max(0,Math.min(preferredWidth,available)-horizontalPadding);
                super.onMeasure(w,h);
            }
        };
        ui.contentInsets(frame,0,0);
        frame.addView(content,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER_HORIZONTAL));
        return frame;
    }

    private ProgressBar spinner(){
        ProgressBar spinner=new ProgressBar(this);
        spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(ui.ACCENT));
        spinner.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        spinner.setVisibility(View.GONE);
        return spinner;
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
        String label=(count==1?tr(R.string.l10n_android_discover_verified_count_one,"count",count):tr(R.string.l10n_android_discover_verified_count_many,"count",count));
        if(pageLoading)label=count==0?tr(R.string.l10n_web_catalogue_checking_books):label+" · Chargement de la suite…";
        else if(pageFailed)label=count==0?tr(R.string.l10n_android_discover_unavailable):label+" · Impossible de charger la suite.";
        else if(!catalogueStarted)label=tr(R.string.l10n_android_discover_catalogue_search);
        else if(count==0)label=catalogue.hasNext?tr(R.string.l10n_android_discover_empty_now):tr(R.string.l10n_android_discover_empty);
        else if(!catalogue.hasNext)label+=" · Fin des résultats";
        boolean empty=catalogueStarted&&count==0&&!pageLoading&&!pageFailed&&!catalogue.hasNext;
        catalogueStatus.setVisibility(empty?View.GONE:View.VISIBLE);
        catalogueStatus.setText(label);
        catalogueEmpty.setVisibility(empty?View.VISIBLE:View.GONE);
        catalogueLoading.setVisibility(pageLoading?View.VISIBLE:View.GONE);
        loadMore.setText(pageFailed?tr(R.string.l10n_common_retry):tr(R.string.l10n_android_discover_load_more));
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
        card.setBackground(ui.ripple(ui.SURFACE,MobileUi.PANEL_RADIUS,0));
        card.setClipToOutline(true);
        ui.pad(card,8,8,8,10);
        int side=ui.rail()?MobileUi.SPACE_5:MobileUi.SPACE_4;
        int width=(ui.contentWidth()-2*side-(columns-1)*10)/columns;
        FrameLayout cover=editorial.cover(book.title,"audio",book.id,book.cover,catalogueNetwork);
        cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        card.addView(cover,new LinearLayout.LayoutParams(-1,ui.dp(Math.max(96,width-16))));
        TextView title=editorial.label(book.title,15);
        ui.add(card,title,8);
        TextView author=ui.text(book.author,13,ui.MUTED,false);
        author.setMaxLines(2);
        author.setEllipsize(TextUtils.TruncateAt.END);
        ui.add(card,author,4);
        if(!book.duration.isEmpty())ui.add(card,ui.text(book.language+" · "+book.duration,11,ui.MUTED,false),5);
        else ui.add(card,ui.text(book.language,11,ui.MUTED,false),5);
        card.setContentDescription(book.title+", "+book.author+", Voir les chapitres");
        card.setFocusable(true);
        card.setOnClickListener(v->openBook(book.id));
        return card;
    }

    private void control(String action){try{startService(new Intent(this,AudioService.class).setAction(action));}catch(Exception ignored){}}
    private void play(String book,String chapter,String title){
        try{startForegroundService(new Intent(this,AudioService.class).setAction(AudioService.OPEN).setData(store.uri(book,chapter)).putExtra("title",title));setDetailStatus(tr(R.string.l10n_android_discover_offline_playback));startActivity(new Intent(this,PlayerActivity.class));}
        catch(Exception e){setDetailStatus(tr(R.string.l10n_android_discover_playback_unavailable));}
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
        setDetailStatus(tr(R.string.l10n_web_catalogue_loading_chapters));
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
                    setDetailStatus(tr(R.string.l10n_android_discover_chapter_error));
                    ui.add(results,ui.button(tr(R.string.l10n_common_retry),true,()->openBook(id)),8);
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
            ui.add(tracks,ui.emptyState("audio",tr(R.string.l10n_android_discover_no_chapters),
                tr(R.string.l10n_android_discover_chapters_unavailable)),0);
            ui.add(tracks,ui.button(tr(R.string.l10n_android_discover_hide_book),false,()->{
                catalogue.hide(book.id);
                new ReadingState(this).hideCatalogue(book.id);
                returnToCatalogue();
            }),8);
            return;
        }

        LinearLayout actions=ui.row();
        Button listen=ui.iconLabelButton(tr(R.string.l10n_audio_play),R.drawable.lucide_play,true,()->playChapter(chapters.get(0)));
        ui.weight(actions,listen,0);
        Runnable refresh=()->renderChapters(book,chapters);
        View downloadNext=ui.plainIconAction("download",tr(R.string.l10n_android_discover_download_next),false,()->{
            for(LibriVox.Chapter chapter:chapters){
                if(!store.saved(chapter.book,chapter.number)){
                    confirm(chapter,refresh);
                    return;
                }
            }
            setDetailStatus(tr(R.string.l10n_android_discover_all_saved));
        });
        ui.action(actions,downloadNext,8);
        ui.add(summary,actions,16);

        int total=chapters.size();
        ui.add(tracks,ui.sectionTitle((total==1?tr(R.string.l10n_android_discover_chapter_count_one,"count",total):tr(R.string.l10n_web_catalogue_chapter_count,"count",total))),0);
        int start=chapterPage*12;
        int end=Math.min(start+12,total);
        for(int index=start;index<end;index++){
            if(index==start)ui.gap(tracks,MobileUi.SPACE_2);
            tracks.addView(ui.divider());
            ui.add(tracks,chapterRow(chapters.get(index),refresh),0);
        }
        if(total>12){
            LinearLayout pages=ui.row();
            View previous=ui.plainIconAction("previous",tr(R.string.l10n_web_catalogue_previous_chapters),false,()->{
                chapterPage--;
                renderChapters(book,chapters);
            });
            previous.setEnabled(chapterPage>0);
            if(!previous.isEnabled())previous.setAlpha(.35f);
            ui.action(pages,previous,0);
            TextView number=ui.text((chapterPage+1)+" / "+((total+11)/12),13,ui.MUTED,false);
            number.setGravity(Gravity.CENTER);
            pages.addView(number,new LinearLayout.LayoutParams(0,-2,1));
            View next=ui.plainIconAction("next",tr(R.string.l10n_android_discover_more_chapters),false,()->{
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
        if(!book.author.isEmpty())ui.add(meta,ui.text(book.author,14,ui.MUTED,false),5);
        String languageAndDuration=book.duration.isEmpty()?book.language:book.language+" · "+book.duration;
        ui.add(meta,ui.text(languageAndDuration,12,ui.MUTED,false),6);
        header.addView(meta,split?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));
        summary.addView(header);
    }

    private LinearLayout chapterRow(LibriVox.Chapter chapter,Runnable refresh){
        boolean saved=store.saved(chapter.book,chapter.number);
        LinearLayout row=ui.row();
        row.setMinimumHeight(ui.dp(56));
        TextView number=ui.text(chapter.number,13,ui.MUTED,true);
        number.setMinWidth(ui.dp(30));
        row.addView(number,new LinearLayout.LayoutParams(-2,-2));

        LinearLayout info=ui.column();
        ui.pad(info,4,8,8,8);
        String label=chapter.title.replaceFirst("^[0-9]+[_. -]+","").replace('_',' ').trim();
        TextView title=ui.heading(label.isEmpty()?chapter.title:label,14);
        title.setMaxLines(3);
        title.setEllipsize(TextUtils.TruncateAt.END);
        ui.add(info,title,0);
        if(saved)ui.add(info,ui.text(tr(R.string.l10n_web_copy_offline),11,ui.ACCENT,false),3);
        row.addView(info,new LinearLayout.LayoutParams(0,-2,1));

        String playLabel=(saved?"Écouter hors ligne ":"Écouter en ligne ")+chapter.title;
        ui.action(row,ui.plainIconAction("play",playLabel,saved,()->playChapter(chapter)),0);
        if(saved){
            row.addView(new View(this),new LinearLayout.LayoutParams(ui.dp(52),ui.dp(48)));
        }else{
            ui.action(row,ui.plainIconAction("download",tr(R.string.l10n_android_discover_download_named,"title",chapter.title),false,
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
        setDetailStatus(tr(R.string.l10n_android_discover_connecting));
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
                        setDetailStatus(tr(R.string.l10n_android_discover_streaming));
                        startActivity(new Intent(this,PlayerActivity.class));
                    }catch(Exception e){setDetailStatus(tr(R.string.l10n_android_discover_streaming_unavailable));}
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(!currentDetail(generation))return;
                    setBusy(false);
                    setDetailStatus(tr(R.string.l10n_android_discover_stream_failed));
                });
            }
        });
    }

    private void confirm(LibriVox.Chapter c,Runnable after){
        if(busy)return;
        if(downloading){
            setDetailStatus(tr(R.string.l10n_android_discover_already_downloading));
            return;
        }
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_android_discover_download_prompt))
            .setMessage(tr(R.string.l10n_android_discover_download_warning))
            .setNegativeButton(tr(R.string.l10n_common_cancel),null).setPositiveButton(tr(R.string.l10n_web_catalogue_download),(d,w)->download(c,after)).show();
    }

    private void download(LibriVox.Chapter c,Runnable after){
        if(busy||downloading)return;
        downloading=true;
        setBusy(true);
        cancel.set(false);
        stop.setVisibility(View.VISIBLE);
        setDetailStatus(tr(R.string.l10n_android_discover_downloading));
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
                message=tr(R.string.l10n_android_discover_chapter_saved);
            }catch(Exception e){
                message=cancel.get()?tr(R.string.l10n_android_discover_download_cancelled):LibriVox.downloadError(e);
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
        if(list.isEmpty())ui.add(results,ui.text(tr(R.string.l10n_android_discover_no_downloads),15,ui.MUTED,false),8);
        for(JSONObject item:list){LinearLayout row=ui.column();ui.pad(row,14,12,14,12);row.setBackground(ui.shape(ui.SURFACE,14,ui.LINE));row.addView(ui.heading(item.optString("bookTitle"),17));ui.add(row,ui.text(item.optString("title")+" · "+item.optString("author"),13,ui.MUTED,false),6);ui.add(row,ui.button(tr(R.string.l10n_web_catalogue_listen_offline),true,()->play(item.optString("book"),item.optString("number"),item.optString("bookTitle")+" · "+item.optString("title"))),10);ui.add(row,ui.button(tr(R.string.l10n_android_library_delete_download),false,()->new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_android_discover_delete_prompt)).setMessage(tr(R.string.l10n_android_discover_delete_warning)).setNegativeButton(tr(R.string.l10n_common_cancel),null).setPositiveButton(tr(R.string.l10n_web_library_delete),(d,w)->{
                if(busy)return;setBusy(true);worker.execute(()->{String message;try{store.remove(item.optString("book"),item.optString("number"));message=tr(R.string.l10n_android_discover_deleted);}catch(Exception e){message=tr(R.string.l10n_android_discover_delete_failed);}final String m=message;runOnUiThread(()->{if(destroyed)return;setBusy(false);showSaved();setDetailStatus(m);});});
            }).show()),8);ui.add(results,row,8);}
    }
    @Override public void onBackPressed(){if(detailMode||savedMode)returnToCatalogue();else super.onBackPressed();}
    @Override protected void onStart(){super.onStart();active=true;catalogueList.post(this::maybeLoadMore);IntentFilter f=new IntentFilter(AudioService.STATE);if(Build.VERSION.SDK_INT>=33)registerReceiver(updates,f,AudioService.STATE_PERMISSION,null,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(updates,f,AudioService.STATE_PERMISSION,null);AudioService.requestState(this);}
    @Override protected void onStop(){active=false;unregisterReceiver(updates);super.onStop();}
    @Override protected void onDestroy(){destroyed=true;catalogueWorker.shutdownNow();worker.shutdownNow();if(downloading)transferWorker.shutdown();else transferWorker.shutdownNow();super.onDestroy();}
}
