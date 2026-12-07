package org.lisbook.mobile;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.Tracks;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Format;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.ContentDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.ui.PlayerView;

/** Local-only video POC. The native decoder is independent of the Lisbook design system. */
@UnstableApi
public final class VideoActivity extends AppearanceActivity {
    private MobileUi ui;
    private Uri source;
    private String mime;
    private PlayerView surface;
    private ExoPlayer player;
    private TextView status, times, fileMeta;
    private String originalFileName="",fileFormat="",fileSize="";
    private View play, pause, rewind, forward, subtitles, headerView, titleView, external, controlPane;
    private boolean wide;
    private LinearLayout root,stage,commandPanel,transportRow;
    private android.widget.FrameLayout videoFrame;
    private View fullscreenTitle,more;
    private LinearLayout.LayoutParams normalVideoSize,normalControlSize;
    private final Runnable hideControls=this::hideControlsNow;
    private void hideControlsNow(){if(expanded&&player!=null&&player.isPlaying()&&!dragging&&hasWindowFocus()){android.view.accessibility.AccessibilityManager a=(android.view.accessibility.AccessibilityManager)getSystemService(ACCESSIBILITY_SERVICE);if(a!=null&&a.isTouchExplorationEnabled())return;controlPane.setVisibility(View.GONE);transportRow.setVisibility(View.GONE);fullscreenTitle.setVisibility(View.GONE);}}
    private android.widget.FrameLayout mute, loop, volumeControl, fullscreen;
    private float volume=1f;
    private String historyKey;
    private long lastHistoryWrite;
    private boolean muted, looping;
    private android.widget.Button speed;
    private boolean expanded;
    private int originalFlags;
    private float rate=1f;
    private SeekBar seek;
    private boolean dragging, failed, rendered;
    private long position;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){refresh();if(player!=null){saveHistory(false);handler.postDelayed(this,250);}}};
    private String tr(int id,Object... args){return AppLanguage.text(this,id,args);}

    static void open(android.app.Activity from,Uri uri,String name,String mime){
        if(uri==null||!"content".equals(uri.getScheme()))return;
        from.startActivity(new Intent(from,VideoActivity.class).setData(uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).putExtra("title",name).putExtra("mime",mime));
    }

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        source=getIntent().getData();
        if(source==null||!"content".equals(source.getScheme())){finish();return;}
        mime=getIntent().getStringExtra("mime");
        if(mime==null||!mime.startsWith("video/"))mime="video/*";
        historyKey=historyKey(source);
        position=state==null?readHistory():Math.max(0,state.getLong("position"));
        if(state!=null)rate=state.getFloat("rate",1f);
        ui=new MobileUi(this);
        root=ui.mountPage(this);
        ui.contentInsets(root,MobileUi.SPACE_2,MobileUi.SPACE_2);
        LinearLayout header=ui.screenHeader(tr(R.string.l10n_web_copy_video));
        header.addView(ui.plainBackAction(tr(R.string.l10n_common_back),this::finish),0);
        ui.add(root,header,0);headerView=header;
        String name=getIntent().getStringExtra("title");
        originalFileName=name==null?tr(R.string.l10n_web_copy_video):name;
        fileFormat=mime.substring(mime.indexOf('/')+1).toUpperCase(java.util.Locale.ROOT);
        int dot=originalFileName.lastIndexOf('.');if(dot>=0&&dot<originalFileName.length()-1&&originalFileName.length()-dot<=6)fileFormat=originalFileName.substring(dot+1).toUpperCase(java.util.Locale.ROOT);
        try(android.database.Cursor c=getContentResolver().query(source,new String[]{android.provider.OpenableColumns.SIZE},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0)&&c.getLong(0)>0)fileSize=android.text.format.Formatter.formatShortFileSize(this,c.getLong(0));
        }catch(Exception ignored){}
        LinearLayout titleBlock=ui.column(),titleRow=ui.row();
        TextView title=ui.heading(LinkedDocuments.title(originalFileName),17);
        title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setTooltipText(originalFileName);
        titleRow.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        ui.action(titleRow,ui.plainIconAction("more",tr(R.string.l10n_web_reader_file_details),false,()->new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_web_reader_file_details)).setMessage(originalFileName+"\n\n"+fileMetadata()).setPositiveButton(tr(R.string.l10n_common_close),null).show()),0);
        titleBlock.addView(titleRow);fileMeta=ui.text(fileMetadata(),12,ui.MUTED,false);fileMeta.setMaxLines(1);fileMeta.setEllipsize(android.text.TextUtils.TruncateAt.END);titleBlock.addView(fileMeta);
        ui.add(root,titleBlock,MobileUi.SPACE_1);titleView=titleBlock;

        android.content.res.Configuration cfg=getResources().getConfiguration();
        wide=cfg.screenWidthDp>cfg.screenHeightDp&&cfg.screenWidthDp>=840;
        stage=wide?ui.row():ui.column();
        root.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        surface=new PlayerView(this);
        surface.setUseController(false);
        surface.setShutterBackgroundColor(Color.BLACK);
        surface.setBackgroundColor(Color.BLACK);
        LinearLayout.LayoutParams videoSize=wide?new LinearLayout.LayoutParams(0,-1,3):new LinearLayout.LayoutParams(-1,0,1);
        videoSize.topMargin=ui.dp(MobileUi.SPACE_2);
        videoFrame=new android.widget.FrameLayout(this);videoFrame.setBackgroundColor(Color.BLACK);videoFrame.addView(surface,new android.widget.FrameLayout.LayoutParams(-1,-1));
        stage.addView(videoFrame,videoSize);normalVideoSize=new LinearLayout.LayoutParams(videoSize);
        commandPanel=ui.column();
        if(wide){
            android.widget.ScrollView scroll=new android.widget.ScrollView(this);
            scroll.setFillViewport(false);scroll.addView(commandPanel,new android.widget.ScrollView.LayoutParams(-1,-2));
            LinearLayout.LayoutParams side=new LinearLayout.LayoutParams(0,-1,2);side.setMarginStart(ui.dp(MobileUi.SPACE_3));stage.addView(scroll,side);controlPane=scroll;
        }else{
            // On compact portrait phones allow controls to scroll rather than shrinking the video to zero.
            android.widget.ScrollView scroll=new android.widget.ScrollView(this);
            scroll.addView(commandPanel,new android.widget.ScrollView.LayoutParams(-1,-2));
            int height=cfg.screenHeightDp<650?Math.max(144,cfg.screenHeightDp/3):Math.min(220,cfg.screenHeightDp/3);
            stage.addView(scroll,new LinearLayout.LayoutParams(-1,ui.dp(height)));controlPane=scroll;
        }
        normalControlSize=new LinearLayout.LayoutParams((LinearLayout.LayoutParams)controlPane.getLayoutParams());
        TextView overlayTitle=ui.heading(LinkedDocuments.title(originalFileName),15);overlayTitle.setTextColor(Color.WHITE);overlayTitle.setMaxLines(1);overlayTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);ui.pad(overlayTitle,16,12,16,12);overlayTitle.setBackgroundColor(0xB0000000);fullscreenTitle=overlayTitle;fullscreenTitle.setVisibility(View.GONE);videoFrame.addView(fullscreenTitle,new android.widget.FrameLayout.LayoutParams(-1,-2,android.view.Gravity.TOP));
        surface.setOnClickListener(v->{if(expanded){if(controlPane.getVisibility()!=View.VISIBLE)showControls();else if(player!=null&&player.isPlaying()){handler.removeCallbacks(hideControls);hideControls.run();}}else if(player!=null){if(player.isPlaying())player.pause();else player.play();}});

        status=ui.text(tr(R.string.l10n_common_loading),13,ui.MUTED,false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(commandPanel,status,MobileUi.SPACE_2);
        seek=new SeekBar(this);seek.setMax(1000);
        seek.setContentDescription(tr(R.string.l10n_web_copy_playback_position));
        seek.setProgressTintList(ColorStateList.valueOf(ui.ACCENT));
        seek.setThumbTintList(ColorStateList.valueOf(ui.ACCENT));
        seek.setMinimumHeight(ui.dp(MobileUi.TARGET));
        ui.add(commandPanel,seek,0);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar bar){dragging=true;showControls();}
            public void onProgressChanged(SeekBar bar,int value,boolean user){
                if(user&&duration()>0){
                    long target=duration()*value/1000;
                    times.setText(clock(target)+" / "+clock(duration()));
                    if(!dragging&&player!=null)player.seekTo(target);
                }
            }
            public void onStopTrackingTouch(SeekBar bar){dragging=false;if(player!=null&&duration()>0)player.seekTo(duration()*bar.getProgress()/1000);showControls();}
        });
        LinearLayout controls=ui.row();transportRow=controls;controls.setGravity(android.view.Gravity.CENTER);
        play=ui.plainIconAction("play",tr(R.string.l10n_video_play),false,()->{showControls();
            if(player!=null&&!failed){if(player.getPlaybackState()==Player.STATE_ENDED)player.seekTo(0);player.play();}
        });
        pause=ui.plainIconAction("pause",tr(R.string.l10n_audio_pause),false,()->{if(player!=null)player.pause();showControls();});
        stylePrimary(play,"play");stylePrimary(pause,"pause");
        rewind=ui.plainIconAction("rewind",tr(R.string.l10n_video_rewind),false,()->jump(-10000));
        forward=ui.plainIconAction("forward",tr(R.string.l10n_video_forward),false,()->jump(10000));
        rewind.setOnClickListener(v->{jump(-10000);showControls();});forward.setOnClickListener(v->{jump(10000);showControls();});
        ui.action(controls,rewind,0);
        android.widget.FrameLayout toggle=new android.widget.FrameLayout(this);
        toggle.addView(play,new android.widget.FrameLayout.LayoutParams(-1,-1));
        toggle.addView(pause,new android.widget.FrameLayout.LayoutParams(-1,-1));
        controls.addView(toggle,new LinearLayout.LayoutParams(ui.dp(56),ui.dp(56)));ui.action(controls,forward,MobileUi.SPACE_1);
        times=ui.text("0:00 / 0:00",13,ui.INK,false);
        times.setGravity(android.view.Gravity.END|android.view.Gravity.CENTER_VERTICAL);
        times.setGravity(android.view.Gravity.CENTER);ui.add(commandPanel,times,0);
        ui.add(commandPanel,controls,0);
        LinearLayout options=ui.row();
        options.setGravity(android.view.Gravity.CENTER);
        mute=ui.plainIconAction("volume",tr(R.string.l10n_video_mute),false,()->{muted=!muted;if(!muted&&volume==0){volume=1f;updateVolumeIcon();}if(player!=null)player.setVolume(muted?0f:volume);refresh();});
        volumeControl=ui.plainIconAction("settings",tr(R.string.l10n_video_volume)+" · 100%",false,this::chooseVolume);
        loop=ui.plainIconAction("repeat",tr(R.string.l10n_video_loop),false,()->{looping=!looping;if(player!=null)player.setRepeatMode(looping?Player.REPEAT_MODE_ONE:Player.REPEAT_MODE_OFF);refresh();});
        subtitles=ui.plainIconAction("captions",tr(R.string.l10n_video_subtitles),false,this::chooseSubtitles);
        ui.action(options,mute,0);ui.action(options,loop,0);ui.action(options,subtitles,0);
        speed=ui.button(rate+"×",false,this::chooseSpeed);speed.setContentDescription(tr(R.string.l10n_web_copy_speed));ui.pad(speed,2,0,2,0);options.addView(speed,new LinearLayout.LayoutParams(ui.dp(48),ui.dp(MobileUi.TARGET)));
        fullscreen=ui.plainIconAction("maximize",tr(R.string.l10n_video_fullscreen),false,()->setFullscreen(!expanded));
        external=ui.plainIconAction("external",tr(R.string.l10n_web_copy_external_app),false,this::confirmExternal);
        more=ui.plainIconAction("more",tr(R.string.l10n_web_copy_playback_options),false,this::chooseOptions);
        ui.action(options,fullscreen,0);ui.action(options,more,0);
        android.widget.HorizontalScrollView utilityScroll=new android.widget.HorizontalScrollView(this);utilityScroll.setFillViewport(true);utilityScroll.setHorizontalScrollBarEnabled(false);utilityScroll.addView(options,new android.widget.FrameLayout.LayoutParams(-2,-2));ui.add(commandPanel,utilityScroll,0);
        refresh();
    }
    @Override protected void onStart(){
        super.onStart();if(source==null||isFinishing())return;
        failed=false;rendered=false;
        player=new ExoPlayer.Builder(this).build();
        surface.setPlayer(player);
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),true);
        player.setHandleAudioBecomingNoisy(true);
        player.setPlaybackSpeed(rate);
        player.setVolume(muted?0f:volume);player.setRepeatMode(looping?Player.REPEAT_MODE_ONE:Player.REPEAT_MODE_OFF);
        player.addListener(new Player.Listener(){
            @Override public void onRenderedFirstFrame(){rendered=true;}
            @Override public void onPlaybackStateChanged(int state){
                if(!failed){
                    if(state==Player.STATE_READY)status.setText(tr(R.string.l10n_web_storage_ready));
                    else if(state==Player.STATE_BUFFERING)status.setText(tr(R.string.l10n_web_player_buffering));
                    else if(state==Player.STATE_ENDED){position=0;saveHistory(true);status.setText(tr(R.string.l10n_web_player_ended));}
                }refresh();
            }
            @Override public void onIsPlayingChanged(boolean playing){
                if(playing){getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);status.setText(tr(R.string.l10n_web_player_playing));}
                else {saveHistory(true);getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(!failed&&player!=null&&player.getPlaybackState()==Player.STATE_READY)status.setText(tr(R.string.l10n_web_player_paused));}
                refresh();showControls();
            }
            @Override public void onPlayerError(PlaybackException error){
                failed=true;status.setText(tr(R.string.l10n_web_storage_codec_error));refresh();
            }
        });
        // Do not allow network streams or playlist resolution: only the granted content URI.
        player.setMediaSource(new ProgressiveMediaSource.Factory(()->new ContentDataSource(this))
            .createMediaSource(MediaItem.fromUri(source)),position);
        player.prepare();handler.post(tick);
    }
    private long duration(){if(player==null)return 0;long d=player.getDuration();return d==C.TIME_UNSET?0:Math.max(0,d);}
    private static String clock(long ms){long s=Math.max(0,ms)/1000;return String.format(java.util.Locale.ROOT,"%d:%02d",s/60,s%60);}
    private String fileMetadata(){return fileFormat+(duration()>0?" · "+clock(duration()):"")+(fileSize.isEmpty()?"":" · "+fileSize);}
    private void refresh(){
        if(seek==null)return;
        if(fileMeta!=null&&!fileMetadata().contentEquals(fileMeta.getText()))fileMeta.setText(fileMetadata());
        long d=duration(),p=player==null?position:Math.max(0,player.getCurrentPosition());
        boolean ready=player!=null&&!failed&&(player.getPlaybackState()==Player.STATE_READY||player.getPlaybackState()==Player.STATE_ENDED);
        boolean wantsPlay=player!=null&&player.getPlayWhenReady()&&player.getPlaybackState()!=Player.STATE_ENDED;
        play.setVisibility(wantsPlay?View.GONE:View.VISIBLE);pause.setVisibility(wantsPlay?View.VISIBLE:View.GONE);
        play.setEnabled(ready&&!wantsPlay);pause.setEnabled(player!=null&&wantsPlay&&!failed);
        rewind.setEnabled(ready&&d>0&&player.isCurrentMediaItemSeekable());forward.setEnabled(rewind.isEnabled());
        mute.setEnabled(ready);loop.setEnabled(ready);volumeControl.setEnabled(ready);
        setVideoIcon(mute,muted?"volume-x":"volume",tr(muted?R.string.l10n_video_unmute:R.string.l10n_video_mute),muted);
        setVideoIcon(loop,"repeat",tr(R.string.l10n_video_loop),looping);
        seek.setEnabled(ready&&d>0&&player.isCurrentMediaItemSeekable());
        speed.setEnabled(ready);subtitles.setEnabled(ready);
        if(!dragging){seek.setProgress(d>0?(int)Math.min(1000,p*1000/d):0);times.setText(clock(p)+" / "+clock(d));}
    }
    private void jump(long delta){if(player!=null&&duration()>0&&player.isCurrentMediaItemSeekable())player.seekTo(Math.min(duration(),Math.max(0,player.getCurrentPosition()+delta)));}
    private static String historyKey(Uri uri){
        try{
            byte[] hash=java.security.MessageDigest.getInstance("SHA-256").digest(uri.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder out=new StringBuilder();for(byte b:hash)out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return out.toString();
        }catch(java.security.NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
    private long readHistory(){
        try{return Math.max(0,getSharedPreferences("video-progress",MODE_PRIVATE).getLong(historyKey,0));}
        catch(ClassCastException invalid){return 0;}
    }
    private void saveHistory(boolean force){
        if(player==null||failed||historyKey==null||duration()<=0||(!rendered&&player.getPlaybackState()!=Player.STATE_ENDED))return;
        long now=System.currentTimeMillis();if(!force&&now-lastHistoryWrite<2500)return;lastHistoryWrite=now;
        android.content.SharedPreferences prefs=getSharedPreferences("video-progress",MODE_PRIVATE);
        android.content.SharedPreferences.Editor edit=prefs.edit().putLong(historyKey,savedPosition()).putLong("time:"+historyKey,now);
        java.util.ArrayList<String> keys=new java.util.ArrayList<>();
        java.util.Map<String,?> all=prefs.getAll();
        for(String key:all.keySet())if(key.matches("[a-f0-9]{64}")&&!key.equals(historyKey))keys.add(key);
        keys.sort((a,b)->Long.compare(prefs.getLong("time:"+b,0),prefs.getLong("time:"+a,0)));
        for(int i=99;i<keys.size();i++){String key=keys.get(i);edit.remove(key).remove("time:"+key);}
        edit.apply();
    }
    private void setVideoIcon(android.widget.FrameLayout view,String glyph,String label,boolean active){
        if(label.contentEquals(view.getContentDescription())&&view.isSelected()==active)return;
        view.setContentDescription(label);view.setTooltipText(label);view.setSelected(active);
        view.removeAllViews();view.addView(ui.icon(glyph,active?ui.ACCENT:expanded?Color.WHITE:ui.INK,23),new android.widget.FrameLayout.LayoutParams(ui.dp(23),ui.dp(23),android.view.Gravity.CENTER));
    }
    private void updateVolumeIcon(){setVideoIcon(volumeControl,"settings",tr(R.string.l10n_video_volume)+" · "+Math.round(volume*100)+"%",false);}
    private void stylePrimary(View v,String glyph){android.widget.FrameLayout b=(android.widget.FrameLayout)v;b.removeAllViews();b.setBackground(ui.ripple(expanded?Color.WHITE:ui.ACCENT,28,0));b.addView(ui.icon(glyph,0xff10200c,26),new android.widget.FrameLayout.LayoutParams(ui.dp(26),ui.dp(26),android.view.Gravity.CENTER));}
    private void showControls(){handler.removeCallbacks(hideControls);if(!expanded||controlPane==null||transportRow==null||fullscreenTitle==null)return;controlPane.setVisibility(View.VISIBLE);transportRow.setVisibility(View.VISIBLE);fullscreenTitle.setVisibility(View.VISIBLE);if(player!=null&&player.isPlaying()&&!dragging&&hasWindowFocus())handler.postDelayed(hideControls,3000);}
    @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(hasFocus&&expanded)showControls();else handler.removeCallbacks(hideControls);}
    private void chooseOptions(){showControls();handler.removeCallbacks(hideControls);new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_web_copy_playback_options)).setItems(new String[]{tr(R.string.l10n_video_volume),tr(R.string.l10n_web_copy_external_app)},(d,i)->{if(i==0)chooseVolume();else confirmExternal();}).setNegativeButton(tr(R.string.l10n_common_close),null).show();}
    private void chooseVolume(){handler.removeCallbacks(hideControls);
        final String[] values={"0%","25%","50%","75%","100%"};
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_video_volume)).setItems(values,(d,i)->{
            volume=i/4f;muted=volume==0;if(player!=null)player.setVolume(muted?0f:volume);
            updateVolumeIcon();refresh();
        }).setNegativeButton(tr(R.string.l10n_common_cancel),null).show();
    }
    private void chooseSpeed(){handler.removeCallbacks(hideControls);
        if(player==null)return;
        final float[] rates={.5f,.75f,1f,1.25f,1.5f,2f};
        final String[] labels={"0.5×","0.75×","1×","1.25×","1.5×","2×"};
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_web_copy_speed))
            .setItems(labels,(dialog,index)->{if(player!=null){rate=rates[index];player.setPlaybackSpeed(rate);speed.setText(labels[index]);}})
            .setNegativeButton(tr(R.string.l10n_common_cancel),null).show();
    }
    private void chooseSubtitles(){handler.removeCallbacks(hideControls);
        if(player==null)return;
        java.util.ArrayList<String> labels=new java.util.ArrayList<>();
        java.util.ArrayList<TrackSelectionOverride> overrides=new java.util.ArrayList<>();
        labels.add(tr(R.string.l10n_video_subtitles_off));
        for(Tracks.Group group:player.getCurrentTracks().getGroups()){
            if(group.getType()!=C.TRACK_TYPE_TEXT)continue;
            for(int i=0;i<group.length;i++){
                if(!group.isTrackSupported(i))continue;
                Format format=group.getTrackFormat(i);
                String label=format.label!=null?format.label:format.language;
                labels.add(label==null||label.isEmpty()?tr(R.string.l10n_video_track,"number",labels.size()):label);
                overrides.add(new TrackSelectionOverride(group.getMediaTrackGroup(),i));
            }
        }
        if(overrides.isEmpty()){status.setText(tr(R.string.l10n_video_no_subtitles));return;}
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_video_subtitles))
            .setItems(labels.toArray(new String[0]),(dialog,index)->{
                if(player==null)return;
                androidx.media3.common.TrackSelectionParameters.Builder builder=player.getTrackSelectionParameters().buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT,index==0);
                if(index>0)builder.setOverrideForType(overrides.get(index-1));
                player.setTrackSelectionParameters(builder.build());
            }).setNegativeButton(tr(R.string.l10n_common_cancel),null).show();
    }
    private void tintControl(View v,boolean immersive){
        if(v instanceof TextView)((TextView)v).setTextColor(immersive?Color.WHITE:ui.INK);
        if(v instanceof android.widget.FrameLayout){
            android.widget.FrameLayout f=(android.widget.FrameLayout)v;
            if(f==mute||f==loop||f==fullscreen||f==more||f==subtitles||f==rewind||f==forward){
                String glyph=f==mute?(muted?"volume-x":"volume"):f==loop?"repeat":f==fullscreen?(expanded?"minimize":"maximize"):f==more?"more":f==subtitles?"captions":f==rewind?"rewind":"forward";
                f.removeAllViews();f.addView(ui.icon(glyph,f.isSelected()?ui.ACCENT:immersive?Color.WHITE:ui.INK,23),new android.widget.FrameLayout.LayoutParams(ui.dp(23),ui.dp(23),android.view.Gravity.CENTER));
                return;
            }
        }
        if(v instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++)tintControl(g.getChildAt(i),immersive);}
    }
    @SuppressWarnings("deprecation")
    private void setFullscreen(boolean value){
        if(expanded==value)return;
        handler.removeCallbacks(hideControls);expanded=value;
        View decor=getWindow().getDecorView();
        if(value){originalFlags=decor.getSystemUiVisibility();decor.setSystemUiVisibility(originalFlags|
            View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);}
        else decor.setSystemUiVisibility(originalFlags);
        headerView.setVisibility(value?View.GONE:View.VISIBLE);
        titleView.setVisibility(value?View.GONE:View.VISIBLE);
        root.setBackgroundColor(value?Color.BLACK:ui.BG);
        if(value){
            root.setPadding(0,0,0,0);
            stage.removeView(controlPane);videoFrame.setLayoutParams(new LinearLayout.LayoutParams(-1,-1));
            commandPanel.removeView(transportRow);
            videoFrame.addView(transportRow,new android.widget.FrameLayout.LayoutParams(-2,-2,android.view.Gravity.CENTER));
            transportRow.setBackground(ui.shape(0xB0000000,28,0));
            videoFrame.addView(controlPane,new android.widget.FrameLayout.LayoutParams(-1,-2,android.view.Gravity.BOTTOM));
            commandPanel.setBackgroundColor(0xC0000000);
        }else{
            videoFrame.removeView(transportRow);videoFrame.removeView(controlPane);
            commandPanel.addView(transportRow,3);transportRow.setBackgroundColor(Color.TRANSPARENT);
            commandPanel.setBackgroundColor(Color.TRANSPARENT);videoFrame.setLayoutParams(new LinearLayout.LayoutParams(normalVideoSize));stage.addView(controlPane,new LinearLayout.LayoutParams(normalControlSize));
            ui.contentInsets(root,MobileUi.SPACE_2,MobileUi.SPACE_2);
            fullscreenTitle.setVisibility(View.GONE);
        }
        controlPane.setVisibility(View.VISIBLE);transportRow.setVisibility(View.VISIBLE);
        setVideoIcon(fullscreen,value?"minimize":"maximize",tr(value?R.string.l10n_video_exit_fullscreen:R.string.l10n_video_fullscreen),value);
        tintControl(commandPanel,value);tintControl(transportRow,value);stylePrimary(play,"play");stylePrimary(pause,"pause");
        speed.setBackground(ui.ripple(value?0xff303030:ui.ELEVATED,MobileUi.CONTROL_RADIUS,0));speed.setTextColor(value?Color.WHITE:ui.INK);
        if(value)showControls();decor.requestApplyInsets();
    }
    @Override public void onBackPressed(){if(expanded)setFullscreen(false);else super.onBackPressed();}
    private void confirmExternal(){
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_android_library_open_external))
            .setMessage(tr(R.string.l10n_android_library_external_warning))
            .setNegativeButton(tr(R.string.l10n_common_cancel),null)
            .setPositiveButton(tr(R.string.l10n_android_library_choose_player),(d,w)->{
                if(player!=null)player.pause();
                try{startActivity(Intent.createChooser(new Intent(Intent.ACTION_VIEW).setDataAndType(source,mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),tr(R.string.l10n_android_library_open_file)));}
                catch(Exception e){status.setText(tr(R.string.l10n_android_library_no_player));}
            }).show();
    }
    @Override protected void onPause(){if(player!=null){player.pause();saveHistory(true);}super.onPause();}
    @Override protected void onSaveInstanceState(Bundle out){out.putLong("position",savedPosition());out.putFloat("rate",rate);super.onSaveInstanceState(out);}
    private long savedPosition(){return player==null?position:player.getPlaybackState()==Player.STATE_ENDED?0:Math.max(0,player.getCurrentPosition());}
    @Override protected void onStop(){
        handler.removeCallbacks(tick);handler.removeCallbacks(hideControls);getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(player!=null){saveHistory(true);position=savedPosition();surface.setPlayer(null);player.release();player=null;}
        super.onStop();
    }
    // Package-private read-only observations for real decoder instrumentation.
    boolean renderedFrame(){return rendered;}
    boolean immersiveOverlay(){return expanded&&controlPane.getParent()==videoFrame&&transportRow.getParent()==videoFrame&&videoFrame.getWidth()>=root.getWidth()-2&&videoFrame.getHeight()>=root.getHeight()-2;}
    boolean videoControlsVisible(){return controlPane.getVisibility()==View.VISIBLE&&transportRow.getVisibility()==View.VISIBLE;}
    boolean primaryControlStyled(){return play.getBackground()!=null&&pause.getBackground()!=null&&play.getParent()==pause.getParent();}
    long playbackPosition(){return player==null?position:player.getCurrentPosition();}
    boolean playing(){return player!=null&&player.isPlaying();}
}
