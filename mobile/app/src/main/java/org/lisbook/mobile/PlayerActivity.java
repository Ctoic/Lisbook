package org.lisbook.mobile;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class PlayerActivity extends AppearanceActivity {
    private String tr(int id,Object... args){return AppLanguage.text(this,id,args);}
    private MobileUi ui;
    private ReadingState reading;
    private LinearLayout playerPage, chaptersPage, chapterControls, favorite, download, speedTile, timerTile;
    private TextView title, status, chapter, elapsed, remaining, speed, timer, chapterBook, chapterSummary;
    private FrameLayout chapterPrev, chapterNext;
    private View rewind, forward, stop;
    private Button chaptersButton;
    private ImageView art, play;
    private SeekBar seek;
    private ListView chapterList;
    private ChapterAdapter chapterAdapter;
    private final List<JSONObject> queue=new ArrayList<>();
    private String titleText="",activeBook="",favoriteKey="",lastArt=null,lastQueue=null;
    private int currentChapter=-1,duration;
    private boolean dragging,ready,chaptersVisible,restoreChapters,localQueue,offlineOnly;

    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){update(intent);}
    };

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ui=new MobileUi(this);
        reading=new ReadingState(this);
        restoreChapters=state!=null&&state.getBoolean("chaptersVisible");
        LinearLayout root=ui.mountPage(this);

        FrameLayout pages=new FrameLayout(this);
        root.addView(pages,new LinearLayout.LayoutParams(-1,0,1));
        playerPage=createPlayer();
        chaptersPage=createChapters();
        pages.addView(playerPage,new FrameLayout.LayoutParams(-1,-1));
        pages.addView(chaptersPage,new FrameLayout.LayoutParams(-1,-1));
        chaptersPage.setVisibility(View.GONE);
    }

    private LinearLayout createPlayer(){
        LinearLayout page=ui.column();
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        ui.pinHeader(scroll,createPlayerHeader());

        LinearLayout body=ui.column();
        ui.contentInsets(body,MobileUi.SPACE_3,MobileUi.SPACE_5);
        ui.content(scroll,body);
        boolean landscape=ui.rail();
        LinearLayout stage=landscape?ui.row():ui.column();
        stage.setGravity(Gravity.TOP);
        LinearLayout artwork=createArtwork(landscape);
        LinearLayout controls=createControls();
        if(landscape){
            stage.addView(artwork,new LinearLayout.LayoutParams(0,-2,2));
            LinearLayout.LayoutParams beside=new LinearLayout.LayoutParams(0,-2,3);
            beside.leftMargin=ui.dp(MobileUi.SPACE_5);
            stage.addView(controls,beside);
        }else{
            ui.add(stage,artwork,0);
            ui.add(stage,controls,MobileUi.SPACE_4);
        }
        body.addView(stage,new LinearLayout.LayoutParams(-1,-2));
        return page;
    }

    private LinearLayout createPlayerHeader(){
        LinearLayout titleRow=ui.screenHeader(tr(R.string.l10n_web_copy_audio_reading));
        View back=ui.plainBackAction(tr(R.string.l10n_web_reader_back_previous),this::finish);
        stop=ui.plainIconAction("stop",tr(R.string.l10n_android_player_stop),false,()->send(AudioService.STOP));
        setControlEnabled(stop,false);
        if(ui.contentWidth()>=240*fontScale()){
            LinearLayout.LayoutParams backParams=new LinearLayout.LayoutParams(-2,-2);
            backParams.rightMargin=ui.dp(MobileUi.SPACE_3);
            titleRow.addView(back,0,backParams);
            ui.action(titleRow,stop,0);
            return titleRow;
        }
        LinearLayout header=ui.column();
        LinearLayout actions=ui.row();
        actions.addView(back);
        actions.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        ui.action(actions,stop,0);
        header.addView(actions);
        ui.add(header,titleRow,0);
        return header;
    }

    private float fontScale(){
        return getResources().getConfiguration().fontScale;
    }

    private LinearLayout createArtwork(boolean landscape){
        LinearLayout surface=ui.column();
        surface.setGravity(Gravity.CENTER_HORIZONTAL);
        ui.pad(surface,8,8,8,8);
        FrameLayout frame=new FrameLayout(this);
        frame.setBackground(ui.shape(ui.SURFACE,16,0));
        frame.setClipToOutline(true);
        frame.setElevation(ui.dp(8));
        frame.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        FrameLayout fallback=new FrameLayout(this);
        fallback.setBackground(new EditorialUi(this,ui).gradient());
        FrameLayout.LayoutParams symbol=new FrameLayout.LayoutParams(ui.dp(62),ui.dp(62),Gravity.CENTER);
        fallback.addView(ui.icon("audio",ui.ACCENT,62),symbol);
        frame.addView(fallback,new FrameLayout.LayoutParams(-1,-1));
        art=new ImageView(this);
        art.setScaleType(ImageView.ScaleType.FIT_CENTER);
        frame.addView(art,new FrameLayout.LayoutParams(-1,-1));
        int height=getResources().getConfiguration().screenHeightDp;
        int width=ui.contentWidth()-(landscape?76:52);
        if(landscape)width=width*2/5;
        int heightBudget=landscape?height-124:fontScale()>1.3f?height/3:height*3/8;
        int size=ui.dp(Math.max(72,Math.min(320,Math.min(width,heightBudget))));
        surface.addView(frame,new LinearLayout.LayoutParams(size,size));
        return surface;
    }

    private LinearLayout createControls(){
        LinearLayout panel=ui.column();
        addTrackIdentity(panel);
        addTimeline(panel);
        addTransport(panel);
        addChapterControls(panel);
        ui.gap(panel,MobileUi.SPACE_2);
        panel.addView(ui.divider());
        addTools(panel);
        return panel;
    }

    private void addChapterControls(LinearLayout panel){
        chapterControls=ui.row();
        chapterControls.setGravity(Gravity.CENTER);
        chapterPrev=ui.plainIconAction("previous",tr(R.string.l10n_web_copy_prev_chapter),false,()->openChapter(currentChapter-1));
        chapterNext=ui.plainIconAction("next",tr(R.string.l10n_web_copy_next_chapter),false,()->openChapter(currentChapter+1));
        setControlEnabled(chapterPrev,false);
        setControlEnabled(chapterNext,false);
        chaptersButton=asTextAction(ui.iconLabelButton(tr(R.string.l10n_web_copy_chapters),R.drawable.lucide_list_tree,false,()->showChapters(true)));
        chaptersButton.setGravity(Gravity.CENTER);
        chaptersButton.setContentDescription(tr(R.string.l10n_android_player_show_chapters));
        FrameLayout chapterAction=new FrameLayout(this);
        chapterAction.addView(chaptersButton,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        chapterControls.addView(chapterPrev);
        chapterControls.addView(chapterAction,new LinearLayout.LayoutParams(0,-2,1));
        chapterControls.addView(chapterNext);
        chapterControls.setVisibility(View.GONE);
        addCenteredControls(panel,chapterControls,MobileUi.SPACE_1);
    }

    private void addTrackIdentity(LinearLayout panel){
        title=ui.heading(tr(R.string.l10n_android_player_no_audio),27);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(3);
        title.setEllipsize(TextUtils.TruncateAt.END);
        ui.add(panel,title,0);
        chapter=ui.text("",15,ui.MUTED,false);
        chapter.setGravity(Gravity.CENTER);
        chapter.setMaxLines(2);
        chapter.setEllipsize(TextUtils.TruncateAt.END);
        chapter.setVisibility(View.GONE);
        ui.add(panel,chapter,4);
        status=ui.statusText(tr(R.string.l10n_android_player_choose_audio));
        status.setGravity(Gravity.CENTER);
        ui.add(panel,status,8);
    }

    private void addTimeline(LinearLayout panel){
        seek=new SeekBar(this);
        seek.setMax(1000);
        seek.setMinimumHeight(ui.dp(48));
        ui.pad(seek,4,0,4,0);
        seek.setProgressTintList(ColorStateList.valueOf(ui.ACCENT));
        seek.setThumbTintList(ColorStateList.valueOf(ui.ACCENT));
        seek.setProgressBackgroundTintList(ColorStateList.valueOf(ui.CONTROL_BORDER));
        seek.setContentDescription(tr(R.string.l10n_web_copy_playback_position));
        setControlEnabled(seek,false);
        ui.add(panel,seek,8);
        LinearLayout clock=ui.row();
        elapsed=ui.text("",13,ui.INK,true);
        remaining=ui.text("",13,ui.MUTED,false);
        remaining.setGravity(Gravity.END);
        ui.weight(clock,elapsed,0);
        ui.weight(clock,remaining,8);
        ui.pad(clock,4,0,4,0);
        ui.add(panel,clock,0);
        updateTime(0);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onStartTrackingTouch(SeekBar bar){dragging=true;}
            @Override public void onProgressChanged(SeekBar bar,int progress,boolean user){
                if(!user||!ready)return;
                int position=sliderPosition(progress);
                updateTime(position);
                if(!dragging)seekTo(position);
            }
            @Override public void onStopTrackingTouch(SeekBar bar){
                dragging=false;
                if(ready)seekTo(sliderPosition(bar.getProgress()));
            }
        });
    }

    private Button asTextAction(Button button){
        button.setBackground(ui.ripple(Color.TRANSPARENT,12,0));
        button.setTextColor(ui.ACCENT);
        android.graphics.drawable.Drawable start=button.getCompoundDrawablesRelative()[0];
        if(start!=null)start.setTintList(button.getTextColors());
        return button;
    }

    private void addTransport(LinearLayout panel){
        LinearLayout row=ui.row();
        row.setGravity(Gravity.CENTER);
        rewind=skipAction("rewind","15",tr(R.string.l10n_web_copy_rewind),AudioService.BACK);
        forward=skipAction("forward","30",tr(R.string.l10n_web_copy_forward),AudioService.FORWARD);
        play=ui.playbackButton(72,tr(R.string.l10n_web_library_read),()->{if(ready)send(AudioService.TOGGLE);});
        setControlEnabled(play,false);
        row.addView(rewind,new LinearLayout.LayoutParams(0,ui.dp(56),1));
        row.addView(play,new LinearLayout.LayoutParams(ui.dp(72),ui.dp(72)));
        row.addView(forward,new LinearLayout.LayoutParams(0,ui.dp(56),1));
        addCenteredControls(panel,row,MobileUi.SPACE_3);
    }

    private int controlWidth(){
        int width=ui.contentWidth();
        return Math.max(0,ui.rail()?(width-3*MobileUi.SPACE_5)*3/5:width-2*MobileUi.SPACE_4);
    }

    private void addCenteredControls(LinearLayout panel,LinearLayout controls,int top){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(ui.dp(Math.min(320,controlWidth())),-2);
        params.gravity=Gravity.CENTER_HORIZONTAL;
        params.topMargin=ui.dp(top);
        panel.addView(controls,params);
    }

    private View skipAction(String icon,String seconds,String description,String action){
        FrameLayout button=new FrameLayout(this){
            @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
        };
        button.setBackground(ui.ripple(Color.TRANSPARENT,24,0));
        FrameLayout.LayoutParams center=new FrameLayout.LayoutParams(ui.dp(32),ui.dp(32),Gravity.CENTER);
        button.addView(ui.icon(icon,ui.INK,32),center);
        TextView value=ui.text(seconds,9,ui.INK,true);
        value.setGravity(Gravity.CENTER);
        value.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams valueParams=new FrameLayout.LayoutParams(ui.dp(24),ui.dp(22),Gravity.CENTER);
        valueParams.topMargin=ui.dp(2);
        button.addView(value,valueParams);
        button.setContentDescription(description);
        button.setFocusable(true);
        button.setOnClickListener(v->send(action));
        setControlEnabled(button,false);
        return button;
    }

    private void addTools(LinearLayout panel){
        GridLayout tools=new GridLayout(this);
        int columns=controlWidth()<260*fontScale()?2:4;
        tools.setColumnCount(columns);
        tools.setContentDescription(tr(R.string.l10n_android_player_secondary));
        speed=ui.text("1×",17,ui.INK,true);
        speed.setGravity(Gravity.CENTER);
        speed.setMinimumHeight(ui.dp(24));
        speedTile=tool(speed,tr(R.string.l10n_web_copy_speed_short),tr(R.string.l10n_web_copy_speed),this::speedDialog);
        timerTile=tool(ui.icon("moon",ui.INK,24),tr(R.string.l10n_android_player_timer),tr(R.string.l10n_android_player_timer),this::timerDialog);
        timer=(TextView)timerTile.getChildAt(1);
        favorite=tool(ui.icon("heart",ui.INK,24),tr(R.string.l10n_web_copy_favorite),tr(R.string.l10n_web_library_favorite),()->{
            if(!favoriteKey.isEmpty())paintFavorite(reading.toggle(favoriteKey));
        });
        download=tool(ui.icon("download",ui.INK,24),tr(R.string.l10n_web_copy_offline),tr(R.string.l10n_android_player_book_downloads),()->openBook(activeBook));
        LinearLayout[] actions={speedTile,timerTile,favorite,download};
        for(int index=0;index<actions.length;index++){
            LinearLayout tile=actions[index];
            GridLayout.LayoutParams params=new GridLayout.LayoutParams(
                GridLayout.spec(index/columns,GridLayout.FILL),GridLayout.spec(index%columns,GridLayout.FILL,1f));
            params.width=0;
            params.height=-2;
            tools.addView(tile,params);
            setControlEnabled(tile,false);
        }
        ui.add(panel,tools,MobileUi.SPACE_2);
    }

    private LinearLayout tool(View glyph,String label,String description,Runnable action){
        LinearLayout tile=new LinearLayout(this){
            @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
        };
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setMinimumHeight(ui.dp(56));
        ui.pad(tile,2,6,2,6);
        tile.setBackground(ui.ripple(Color.TRANSPARENT,18,0));
        glyph.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(glyph);
        TextView text=ui.text(label,12,ui.MUTED,false);
        text.setGravity(Gravity.CENTER);
        text.setMaxLines(2);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        ui.add(tile,text,4);
        tile.setContentDescription(description);
        tile.setFocusable(true);
        tile.setOnClickListener(v->action.run());
        return tile;
    }

    private LinearLayout createChapters(){
        LinearLayout page=ui.column();
        ui.contentInsets(page,8,16);
        Button back=ui.plainBackAction(tr(R.string.l10n_android_player_back_player),()->showChapters(false));
        page.addView(back,new LinearLayout.LayoutParams(-2,-2));
        ui.add(page,ui.sectionTitle(tr(R.string.l10n_web_copy_chapters)),16);
        chapterBook=ui.text("",15,ui.INK,true);
        chapterBook.setMaxLines(2);
        chapterBook.setEllipsize(TextUtils.TruncateAt.END);
        ui.add(page,chapterBook,8);
        chapterSummary=ui.text("",14,ui.MUTED,false);
        ui.add(page,chapterSummary,4);
        chapterList=new ListView(this);
        chapterList.setDivider(new ColorDrawable(ui.LINE));
        chapterList.setDividerHeight(ui.dp(1));
        chapterList.setPadding(0,0,0,ui.dp(8));
        chapterList.setClipToPadding(false);
        chapterAdapter=new ChapterAdapter();
        chapterList.setAdapter(chapterAdapter);
        chapterList.setOnItemClickListener((parent,view,position,id)->{
            if(!ready)return;
            openChapter(position);
            showChapters(false);
        });
        LinearLayout.LayoutParams listParams=new LinearLayout.LayoutParams(-1,0,1);
        listParams.topMargin=ui.dp(16);
        page.addView(chapterList,listParams);
        LinearLayout empty=ui.emptyState("list",tr(R.string.l10n_android_player_empty_queue),"");
        ui.add(empty,asTextAction(ui.button(tr(R.string.l10n_android_player_view_catalogue),false,()->openBook(activeBook))),8);
        page.addView(empty,new LinearLayout.LayoutParams(-1,-2));
        chapterList.setEmptyView(empty);
        return page;
    }

    private final class ChapterAdapter extends BaseAdapter {
        @Override public int getCount(){return queue.size();}
        @Override public JSONObject getItem(int index){return queue.get(index);}
        @Override public long getItemId(int index){return index;}
        @Override public boolean areAllItemsEnabled(){return false;}
        @Override public boolean isEnabled(int index){return ready;}
        @Override public View getView(int index,View view,ViewGroup parent){
            ChapterRow row=view instanceof ChapterRow?(ChapterRow)view:new ChapterRow();
            row.bind(getItem(index),index==currentChapter);
            return row;
        }
    }

    private final class ChapterRow extends LinearLayout {
        private final TextView number,name,current;
        ChapterRow(){
            super(PlayerActivity.this);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(ui.dp(60));
            ui.pad(this,4,9,12,9);
            number=ui.text("",14,ui.MUTED,true);
            number.setGravity(Gravity.CENTER);
            addView(number,new LinearLayout.LayoutParams(ui.dp(32),-2));
            LinearLayout detail=ui.column();
            ui.pad(detail,8,0,0,0);
            name=ui.text("",15,ui.INK,true);
            detail.addView(name);
            current=ui.text(tr(R.string.l10n_web_copy_in_progress),12,ui.ACCENT,true);
            ui.add(detail,current,3);
            addView(detail,new LinearLayout.LayoutParams(0,-2,1));
        }
        void bind(JSONObject entry,boolean selected){
            String index=entry.optString("number");
            String label=entry.optString("title",tr(R.string.l10n_web_copy_chapter_number,"number",index));
            number.setText(index);
            number.setTextColor(selected?ui.ACCENT:ui.MUTED);
            name.setText(label);
            current.setVisibility(selected?View.VISIBLE:View.GONE);
            setBackground(ui.ripple(selected?ui.SOFT:Color.TRANSPARENT,10,0));
            setSelected(selected);
            setContentDescription(selected?tr(R.string.l10n_android_player_current_title,"title",label):tr(R.string.l10n_android_player_listen_title,"title",label));
        }
    }

    private void showChapters(boolean visible){
        if(visible&&!DownloadStore.valid(activeBook))return;
        chaptersVisible=visible;
        playerPage.setVisibility(visible?View.GONE:View.VISIBLE);
        chaptersPage.setVisibility(visible?View.VISIBLE:View.GONE);
        if(visible&&currentChapter>=0)chapterList.setSelection(Math.max(0,currentChapter-1));
    }

    private void update(Intent intent){
        String state=intent.getStringExtra("state");
        boolean stopped=state==null||"Stopped".equals(state);
        boolean loading="Loading".equals(state),playing="Playing".equals(state);
        offlineOnly=!stopped&&intent.getBooleanExtra("offline_only",false);
        boolean wasReady=ready;
        duration=stopped?0:Math.max(0,intent.getIntExtra("duration",0));
        ready=!loading&&duration>0;
        String source=intent.getStringExtra("source");
        if(source==null||stopped)source="";
        boolean online=source.startsWith("https:");
        activeBook=stopped?"":intent.getStringExtra("book_id");
        if(activeBook==null)activeBook="";
        String full=intent.getStringExtra("title");
        String[] parts=full==null?new String[]{""}:full.split(" · ",2);
        titleText=stopped?"":parts[0];
        String chapterTitle=stopped||parts.length<2?"":parts[1];
        title.setText(titleText.isEmpty()?tr(R.string.l10n_android_player_no_audio):titleText);
        chapter.setText(chapterTitle);
        chapter.setVisibility(chapterTitle.isEmpty()?View.GONE:View.VISIBLE);
        updatePlaybackStatus(state,online,intent.getStringExtra("error"));
        if(!dragging){
            int position=intent.getIntExtra("position",0);
            seek.setProgress(duration>0?(int)Math.min(1000,1000L*position/duration):0);
            updateTime(position);
        }
        setControlEnabled(seek,ready);
        setControlEnabled(stop,!stopped);
        setControlEnabled(play,ready);
        play.setContentDescription(playing?tr(R.string.l10n_android_player_pause):tr(R.string.l10n_web_library_read));
        MobileUi.playbackIcon(play,playing,ui.DARK);
        setControlEnabled(rewind,ready);
        setControlEnabled(forward,ready);
        setControlEnabled(speedTile,ready);
        setControlEnabled(timerTile,ready);
        String speedText=new java.text.DecimalFormat("0.##").format(intent.getFloatExtra("speed",1f))+"×";
        speed.setText(speedText);
        speedTile.setContentDescription(tr(R.string.l10n_android_components_speed_value,"speed",speedText));
        long sleep=intent.getLongExtra("sleep_remaining",0);
        String minutes=((sleep+59999)/60000)+" min";
        timer.setText(sleep>0?minutes:tr(R.string.l10n_android_player_timer));
        timer.setTextColor(sleep>0?ui.ACCENT:ui.MUTED);
        timerTile.setSelected(sleep>0);
        timerTile.setContentDescription(sleep>0?tr(R.string.l10n_android_player_timer_value,"time",minutes):tr(R.string.l10n_android_player_timer));

        favoriteKey=DownloadStore.valid(activeBook)?"book:"+activeBook
            :source.startsWith("content:")?ReadingState.key(Uri.parse(source)):"";
        setControlEnabled(favorite,!favoriteKey.isEmpty());
        paintFavorite(!favoriteKey.isEmpty()&&reading.favorite(favoriteKey));
        setControlEnabled(download,DownloadStore.valid(activeBook));
        String cover=intent.getStringExtra("cover_url");
        if(cover==null||stopped)cover="";
        String coverKey=activeBook+"|"+cover+"|"+online;
        if(!coverKey.equals(lastArt)){
            lastArt=coverKey;
            CoverArt.bindPlayback(this,art,activeBook,cover,online);
        }
        updateQueue(source,intent.getStringExtra("chapter_number"),wasReady!=ready);
    }

    private void updatePlaybackStatus(String state,boolean online,String error){
        if(error!=null&&!error.isEmpty()){
            String localized=AudioService.displayError(this,error);if(!TextUtils.equals(status.getText(),localized))status.setText(localized);
            return;
        }
        String message;
        switch(state==null?"Stopped":state){
            case "Stopped":
                message=tr(R.string.l10n_android_player_choose_audio);
                break;
            case "Loading":
                message=tr(R.string.l10n_common_loading);
                break;
            case "Playing":
            case "Paused":
                message=("Playing".equals(state)?tr(R.string.l10n_web_copy_in_progress):tr(R.string.l10n_web_player_paused))+" · "+(online?tr(R.string.l10n_android_player_online):offlineOnly?tr(R.string.l10n_web_copy_offline):tr(R.string.l10n_android_player_on_device));
                break;
            case "Audio focus unavailable":
                message=tr(R.string.l10n_android_player_audio_output_error);
                break;
            default:
                message=tr(R.string.l10n_android_player_play_failed);
                break;
        }
        if(!TextUtils.equals(status.getText(),message))status.setText(message);
    }

    private void paintFavorite(boolean on){
        if(favorite.isSelected()!=on){
            favorite.setSelected(on);
            favorite.removeViewAt(0);
            favorite.addView(ui.icon("heart",on?ui.ACCENT:ui.INK,24),0);
            ((TextView)favorite.getChildAt(1)).setTextColor(on?ui.ACCENT:ui.MUTED);
            favorite.setContentDescription(on?tr(R.string.l10n_web_library_unfavorite):tr(R.string.l10n_web_library_favorite));
        }
    }

    private void updateQueue(String source,String activeNumber,boolean readinessChanged){
        boolean hasBook=DownloadStore.valid(activeBook);
        String signature=activeBook+"|"+source+"|"+activeNumber+"|"+offlineOnly;
        if(!signature.equals(lastQueue)){
            lastQueue=signature;
            queue.clear();
            currentChapter=-1;
            if(hasBook){
                DownloadStore store=new DownloadStore(this);
                List<LibriVox.Chapter> online=offlineOnly?java.util.Collections.emptyList():ChapterQueue.forBook(activeBook);
                localQueue=online.isEmpty();
                if(localQueue){
                    for(JSONObject item:store.list())if(activeBook.equals(item.optString("book")))queue.add(item);
                }else{
                    for(LibriVox.Chapter item:online)try{queue.add(item.json());}catch(org.json.JSONException ignored){}
                }
                queue.removeIf(entry->!DownloadStore.valid(entry.optString("number")));
                for(int index=0;index<queue.size();index++){
                    String number=queue.get(index).optString("number");
                    if(number.equals(activeNumber)||store.uri(activeBook,number).toString().equals(source)){
                        currentChapter=index;
                        break;
                    }
                }
            }
            chapterAdapter.notifyDataSetChanged();
        }else if(readinessChanged)chapterAdapter.notifyDataSetChanged();
        setControlEnabled(chapterPrev,ready&&currentChapter>0);
        setControlEnabled(chapterNext,ready&&currentChapter>=0&&currentChapter+1<queue.size());
        chapterControls.setVisibility(hasBook?View.VISIBLE:View.GONE);
        chaptersButton.setText(queue.isEmpty()?tr(R.string.l10n_web_copy_chapters):tr(R.string.l10n_android_player_chapter_count,"count",queue.size()));
        chapterBook.setText(titleText);
        chapterBook.setVisibility(titleText.isEmpty()?View.GONE:View.VISIBLE);
        String summary="";
        if(currentChapter>=0){
            summary=tr(R.string.l10n_android_player_chapter_progress,"current",currentChapter+1,"total",queue.size());
        }else if(localQueue&&!queue.isEmpty()){
            summary=tr(R.string.l10n_android_home_downloaded);
        }
        chapterSummary.setText(summary);
        chapterSummary.setVisibility(summary.isEmpty()?View.GONE:View.VISIBLE);
        if(!hasBook&&chaptersVisible)showChapters(false);
        if(restoreChapters){
            restoreChapters=false;
            if(hasBook)showChapters(true);
        }
    }

    private void openChapter(int index){
        if(index<0||index>=queue.size()||!DownloadStore.valid(activeBook))return;
        JSONObject item=queue.get(index);
        String number=item.optString("number");
        if(!offlineOnly&&ChapterQueue.find(activeBook,number)!=null){
            send(new Intent(this,AudioService.class).setAction(AudioService.CHAPTER)
                .putExtra("book_id",activeBook).putExtra("chapter_number",number));
            return;
        }
        Intent open=new Intent(this,AudioService.class).setAction(AudioService.OPEN)
            .setData(new DownloadStore(this).uri(activeBook,number))
            .putExtra("title",item.optString("bookTitle")+" · "+item.optString("title"))
            .putExtra("book_id",activeBook).putExtra("cover_url",item.optString("cover"))
            .putExtra("offline_only",offlineOnly);
        try{startForegroundService(open);}catch(Exception error){status.setText(tr(R.string.l10n_android_discover_playback_unavailable));}
    }

    private void openBook(String id){
        if(DownloadStore.valid(id))startActivity(new Intent(this,DiscoverActivity.class).putExtra("book_id",id));
    }
    private static void setControlEnabled(View view,boolean enabled){
        view.setEnabled(enabled);
        view.setAlpha(enabled?1f:.38f);
    }
    private void speedDialog(){
        if(!ready)return;
        float[] values={.75f,1f,1.25f,1.5f,1.75f,2f};
        String[] labels={"0,75×","1×","1,25×","1,5×","1,75×","2×"};
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_web_copy_speed))
            .setItems(labels,(dialog,index)->send(new Intent(this,AudioService.class).setAction(AudioService.SPEED)
                .putExtra("speed",values[index])))
            .setNegativeButton(tr(R.string.l10n_common_cancel),null).show();
    }
    private void timerDialog(){
        if(!ready)return;
        int[] values={0,15,30,45,60};
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_android_player_stop_after))
            .setItems(new String[]{tr(R.string.l10n_android_player_off),"15 minutes","30 minutes","45 minutes","60 minutes"},
                (dialog,index)->send(new Intent(this,AudioService.class).setAction(AudioService.TIMER)
                    .putExtra("minutes",values[index])))
            .setNegativeButton(tr(R.string.l10n_common_cancel),null).show();
    }
    private int sliderPosition(int progress){return (int)(duration*(long)progress/1000);}
    private void updateTime(int position){
        String start=MobileUi.clock(Math.max(0,position));
        String end=MobileUi.clock(Math.max(0,duration-position));
        elapsed.setText(start);
        elapsed.setContentDescription(tr(R.string.l10n_android_player_elapsed,"time",start));
        remaining.setText(duration==0?"—":"−"+end);
        remaining.setContentDescription(duration==0?tr(R.string.l10n_android_player_unknown_duration):tr(R.string.l10n_android_player_remaining,"time",end));
    }
    private void seekTo(int position){
        send(new Intent(this,AudioService.class).setAction(AudioService.SEEK).putExtra("position",position));
    }
    private void send(String action){send(new Intent(this,AudioService.class).setAction(action));}
    private void send(Intent intent){
        try{startService(intent);}catch(Exception error){status.setText(tr(R.string.l10n_android_discover_playback_unavailable));}
    }
    @Override public void onBackPressed(){
        if(chaptersVisible)showChapters(false);
        else super.onBackPressed();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putBoolean("chaptersVisible",chaptersVisible);
        super.onSaveInstanceState(out);
    }
    @Override protected void onStart(){
        super.onStart();
        IntentFilter filter=new IntentFilter(AudioService.STATE);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,filter,AudioService.STATE_PERMISSION,null,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(receiver,filter,AudioService.STATE_PERMISSION,null);
        lastQueue=null;
        AudioService.requestState(this);
    }
    @Override protected void onStop(){unregisterReceiver(receiver);super.onStop();}
}
