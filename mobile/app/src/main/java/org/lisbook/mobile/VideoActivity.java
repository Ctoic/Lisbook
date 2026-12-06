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
    private TextView status, times;
    private View play, pause, subtitles, headerView, titleView, external;
    private android.widget.Button speed, fullscreen;
    private boolean expanded;
    private int originalFlags;
    private float rate=1f;
    private SeekBar seek;
    private boolean dragging, failed, rendered;
    private long position;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){refresh();if(player!=null)handler.postDelayed(this,250);}};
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
        position=state==null?0:Math.max(0,state.getLong("position"));
        if(state!=null)rate=state.getFloat("rate",1f);
        ui=new MobileUi(this);
        LinearLayout root=ui.mountPage(this);
        ui.contentInsets(root,MobileUi.SPACE_2,MobileUi.SPACE_2);
        LinearLayout header=ui.screenHeader(tr(R.string.l10n_web_copy_video));
        header.addView(ui.plainBackAction(tr(R.string.l10n_common_back),this::finish),0);
        ui.add(root,header,0);headerView=header;
        String name=getIntent().getStringExtra("title");
        TextView title=ui.heading(name==null?tr(R.string.l10n_web_copy_video):name,17);
        title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        ui.add(root,title,MobileUi.SPACE_1);titleView=title;

        surface=new PlayerView(this);
        surface.setUseController(false);
        surface.setShutterBackgroundColor(Color.BLACK);
        surface.setBackgroundColor(Color.BLACK);
        LinearLayout.LayoutParams videoSize=new LinearLayout.LayoutParams(-1,0,1);
        videoSize.topMargin=ui.dp(MobileUi.SPACE_2);
        root.addView(surface,videoSize);

        status=ui.text(tr(R.string.l10n_common_loading),13,ui.MUTED,false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(root,status,MobileUi.SPACE_2);
        seek=new SeekBar(this);seek.setMax(1000);
        seek.setContentDescription(tr(R.string.l10n_web_copy_playback_position));
        seek.setProgressTintList(ColorStateList.valueOf(ui.ACCENT));
        seek.setThumbTintList(ColorStateList.valueOf(ui.ACCENT));
        seek.setMinimumHeight(ui.dp(MobileUi.TARGET));
        ui.add(root,seek,0);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar bar){dragging=true;}
            public void onProgressChanged(SeekBar bar,int value,boolean user){
                if(user&&duration()>0){
                    long target=duration()*value/1000;
                    times.setText(clock(target)+" / "+clock(duration()));
                    if(!dragging&&player!=null)player.seekTo(target);
                }
            }
            public void onStopTrackingTouch(SeekBar bar){dragging=false;if(player!=null&&duration()>0)player.seekTo(duration()*bar.getProgress()/1000);}
        });
        LinearLayout controls=ui.row();
        play=ui.iconAction("play",tr(R.string.l10n_video_play),true,()->{
            if(player!=null&&!failed){if(player.getPlaybackState()==Player.STATE_ENDED)player.seekTo(0);player.play();}
        });
        pause=ui.plainIconAction("pause",tr(R.string.l10n_audio_pause),false,()->{if(player!=null)player.pause();});
        ui.action(controls,play,0);ui.action(controls,pause,MobileUi.SPACE_1);
        times=ui.text("0:00 / 0:00",13,ui.INK,false);
        times.setGravity(android.view.Gravity.END|android.view.Gravity.CENTER_VERTICAL);
        controls.addView(times,new LinearLayout.LayoutParams(0,-2,1));
        ui.add(root,controls,0);
        LinearLayout options=ui.row();
        speed=ui.button(rate+"×",false,this::chooseSpeed);
        speed.setContentDescription(tr(R.string.l10n_web_copy_speed));
        subtitles=ui.button(tr(R.string.l10n_video_subtitles),false,this::chooseSubtitles);
        ui.weight(options,speed,0);ui.weight(options,subtitles,MobileUi.SPACE_2);
        ui.add(root,options,0);
        fullscreen=ui.button(tr(R.string.l10n_video_fullscreen),false,()->setFullscreen(!expanded));
        ui.add(root,fullscreen,MobileUi.SPACE_1);
        external=ui.button(tr(R.string.l10n_web_copy_external_app),false,this::confirmExternal);
        ui.add(root,external,MobileUi.SPACE_1);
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
        player.addListener(new Player.Listener(){
            @Override public void onRenderedFirstFrame(){rendered=true;}
            @Override public void onPlaybackStateChanged(int state){
                if(!failed){
                    if(state==Player.STATE_READY)status.setText(tr(R.string.l10n_web_storage_ready));
                    else if(state==Player.STATE_BUFFERING)status.setText(tr(R.string.l10n_web_player_buffering));
                    else if(state==Player.STATE_ENDED){position=0;status.setText(tr(R.string.l10n_web_player_ended));}
                }refresh();
            }
            @Override public void onIsPlayingChanged(boolean playing){
                if(playing){getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);status.setText(tr(R.string.l10n_web_player_playing));}
                else {getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(!failed&&player!=null&&player.getPlaybackState()==Player.STATE_READY)status.setText(tr(R.string.l10n_web_player_paused));}
                refresh();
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
    private void refresh(){
        if(seek==null)return;
        long d=duration(),p=player==null?position:Math.max(0,player.getCurrentPosition());
        boolean ready=player!=null&&!failed&&(player.getPlaybackState()==Player.STATE_READY||player.getPlaybackState()==Player.STATE_ENDED);
        play.setEnabled(ready&&!player.getPlayWhenReady()||ready&&player.getPlaybackState()==Player.STATE_ENDED);
        pause.setEnabled(ready&&player.getPlayWhenReady()&&player.getPlaybackState()!=Player.STATE_ENDED);
        seek.setEnabled(ready&&d>0&&player.isCurrentMediaItemSeekable());
        speed.setEnabled(ready);subtitles.setEnabled(ready);
        if(!dragging){seek.setProgress(d>0?(int)Math.min(1000,p*1000/d):0);times.setText(clock(p)+" / "+clock(d));}
    }
    private void chooseSpeed(){
        if(player==null)return;
        final float[] rates={.5f,.75f,1f,1.25f,1.5f,2f};
        final String[] labels={"0.5×","0.75×","1×","1.25×","1.5×","2×"};
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_web_copy_speed))
            .setItems(labels,(dialog,index)->{if(player!=null){rate=rates[index];player.setPlaybackSpeed(rate);speed.setText(labels[index]);}})
            .setNegativeButton(tr(R.string.l10n_common_cancel),null).show();
    }
    private void chooseSubtitles(){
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
    @SuppressWarnings("deprecation")
    private void setFullscreen(boolean value){
        if(expanded==value)return;
        expanded=value;
        View decor=getWindow().getDecorView();
        if(value){originalFlags=decor.getSystemUiVisibility();decor.setSystemUiVisibility(originalFlags|
            View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);}
        else decor.setSystemUiVisibility(originalFlags);
        headerView.setVisibility(value?View.GONE:View.VISIBLE);
        titleView.setVisibility(value?View.GONE:View.VISIBLE);
        external.setVisibility(value?View.GONE:View.VISIBLE);
        fullscreen.setText(tr(value?R.string.l10n_video_exit_fullscreen:R.string.l10n_video_fullscreen));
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
    @Override protected void onPause(){if(player!=null)player.pause();super.onPause();}
    @Override protected void onSaveInstanceState(Bundle out){out.putLong("position",savedPosition());out.putFloat("rate",rate);super.onSaveInstanceState(out);}
    private long savedPosition(){return player==null?position:player.getPlaybackState()==Player.STATE_ENDED?0:Math.max(0,player.getCurrentPosition());}
    @Override protected void onStop(){
        handler.removeCallbacks(tick);getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(player!=null){position=savedPosition();surface.setPlayer(null);player.release();player=null;}
        super.onStop();
    }
    // Package-private read-only observations for real decoder instrumentation.
    boolean renderedFrame(){return rendered;}
    long playbackPosition(){return player==null?position:player.getCurrentPosition();}
    boolean playing(){return player!=null&&player.isPlaying();}
}
