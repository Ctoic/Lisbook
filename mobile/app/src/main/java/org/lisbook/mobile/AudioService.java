package org.lisbook.mobile;

import android.app.*;
import android.content.*;
import android.media.*;
import android.media.session.*;
import android.net.Uri;
import android.os.*;

public final class AudioService extends Service {
    static final String OPEN="org.lisbook.mobile.OPEN",TOGGLE="org.lisbook.mobile.TOGGLE",BACK="org.lisbook.mobile.BACK",FORWARD="org.lisbook.mobile.FORWARD",STOP="org.lisbook.mobile.STOP",STATE="org.lisbook.mobile.STATE";
    static final String CHAPTER="org.lisbook.mobile.CHAPTER";
    static final String SEEK="org.lisbook.mobile.SEEK",SPEED="org.lisbook.mobile.SPEED",TIMER="org.lisbook.mobile.TIMER";
    static final String STATE_PERMISSION="org.lisbook.mobile.permission.PLAYBACK_STATE";
    private static final String CHANNEL="lisbook-playback";
    private static final int ID=42;
    // All service lifecycle callbacks and UI state requests run on the main looper.
    // A read-only state request must never create/start a service: Android may
    // coalesce pending starts while a previous foreground instance is stopping.
    private static AudioService live;
    private static String lastError="";
    static void requestState(Context context){
        Context app=context.getApplicationContext();
        Runnable reply=()->{if(live!=null)live.publish(false);else app.sendBroadcast(new Intent(STATE).setPackage(app.getPackageName()).putExtra("title","Lisbook").putExtra("state","Stopped").putExtra("error",lastError),STATE_PERMISSION);};
        if(Looper.myLooper()==Looper.getMainLooper())reply.run();else new Handler(Looper.getMainLooper()).post(reply);
    }
    static void refreshLanguage(){
        Runnable refresh=()->{if(live!=null){
            NotificationManager manager=live.getSystemService(NotificationManager.class);
            NotificationChannel channel=manager.getNotificationChannel(CHANNEL);
            if(channel!=null){channel.setName(AppLanguage.text(live,R.string.l10n_android_service_channel));manager.createNotificationChannel(channel);}
            if(live.foreground)manager.notify(ID,live.notification());
        }};
        if(Looper.myLooper()==Looper.getMainLooper())refresh.run();else new Handler(Looper.getMainLooper()).post(refresh);
    }
    private MediaPlayer player;
    private MediaSession session;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private Uri source;private String chapterNumber="";private long selectionGeneration;private final java.util.concurrent.ExecutorService chapterWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private String title="Lisbook",bookId="",coverUrl="";private float speed=1f;private long sleepDeadline=0;private final Runnable sleep=()->{sleepDeadline=0;pause(false);publish(true);};
    private boolean ready=false,foreground=false,focusHeld=false,resumeOnGain=false,offlineOnly=false;
    // Translate the notification, not the internal playback protocol.
    private static String displayState(Context context,String state){switch(state){case "Loading":return AppLanguage.text(context,R.string.l10n_common_loading);case "Playing":return AppLanguage.text(context,R.string.l10n_android_components_playing);case "Paused":return AppLanguage.text(context,R.string.l10n_web_player_paused);case "Stopped":return AppLanguage.text(context,R.string.l10n_android_service_stopped);case "Unable to play this file":return AppLanguage.text(context,R.string.l10n_android_service_file_error);case "Unable to open audio":return AppLanguage.text(context,R.string.l10n_android_service_open_error);case "Audio focus unavailable":return AppLanguage.text(context,R.string.l10n_android_service_focus_error);case "Playback unavailable":return AppLanguage.text(context,R.string.l10n_android_discover_playback_unavailable);default:return AppLanguage.text(context,R.string.l10n_android_service_player);}}
    static String displayError(Context context,String error){
        if("Impossible de lire ce fichier".equals(error))return displayState(context,"Unable to play this file");
        if("Impossible d’ouvrir l’audio".equals(error))return displayState(context,"Unable to open audio");
        return error;
    }
    private String state="Stopped";
    private final Runnable tick=new Runnable(){public void run(){if(sleepDeadline>0&&SystemClock.elapsedRealtime()>=sleepDeadline){handler.removeCallbacks(sleep);sleep.run();}if(ready){save();publish(false);}handler.postDelayed(this,2000);}};
    private final BroadcastReceiver noisy=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){pause(false);}};
    @Override public void onCreate(){
        super.onCreate();speed=getSharedPreferences("audio-settings",MODE_PRIVATE).getFloat("speed",1f);if(!validSpeed(speed))speed=1f;
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,AppLanguage.text(this,R.string.l10n_android_service_channel),NotificationManager.IMPORTANCE_LOW));
        session=new MediaSession(this,"Lisbook");
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS|MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setCallback(new MediaSession.Callback(){
            @Override public void onPlay(){play();}
            @Override public void onPause(){pause(false);}
            @Override public void onStop(){stop();}
            @Override public void onSeekTo(long pos){seek(pos);}
            @Override public void onSkipToPrevious(){jump(-15000);}
            @Override public void onSkipToNext(){jump(30000);}
            @Override public void onRewind(){jump(-15000);}
            @Override public void onFastForward(){jump(30000);}
        });
        audio=getSystemService(AudioManager.class);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
          .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
          .setWillPauseWhenDucked(true)
          .setOnAudioFocusChangeListener(change->{
              if(change==AudioManager.AUDIOFOCUS_GAIN){if(resumeOnGain){resumeOnGain=false;play();}}
              else if(change==AudioManager.AUDIOFOCUS_LOSS){resumeOnGain=false;pause(false);}
              else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT||change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK){resumeOnGain=playing();pause(true);}
          },handler).build();
        IntentFilter filter=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(noisy,filter,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(noisy,filter);
        live=this;handler.postDelayed(tick,2000);
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null){stop();return START_NOT_STICKY;}
        String action=intent.getAction();
        if(OPEN.equals(action)){
            // Fulfil the foreground-start contract before storage/queue work,
            // even when the requested source is invalid or subsequently fails.
            if(!foreground){state="Loading";startForeground(ID,notification());foreground=true;}
            Uri uri=intent.getData();
            if(uri==null||(!"content".equals(uri.getScheme())&&!"https".equals(uri.getScheme()))){stop("Impossible d’ouvrir l’audio");return START_NOT_STICKY;}
            lastError="";
            boolean sameSource=uri.equals(source);
            String nextBook=intent.getStringExtra("book_id"),nextChapter=intent.getStringExtra("chapter_number");
            if(!DownloadStore.valid(nextBook))nextBook=sameSource?bookId:"";
            if(!DownloadStore.valid(nextChapter))nextChapter=sameSource?chapterNumber:"";
            String requestedCover=intent.getStringExtra("cover_url");
            boolean downloaded=DownloadStore.AUTHORITY.equals(uri.getAuthority())&&uri.getPathSegments().size()==2;
            boolean nextOffline=downloaded&&intent.getBooleanExtra("offline_only",sameSource&&offlineOnly);
            if(downloaded){
                nextBook=uri.getPathSegments().get(0);
                nextChapter=uri.getPathSegments().get(1);
                requestedCover=downloadedCover(nextBook,nextChapter,requestedCover);
            }
            String nextCover=CoverArt.choose(requestedCover,nextBook.equals(bookId)&&(!nextBook.isEmpty()||sameSource)?coverUrl:"");
            selectionGeneration++;
            if(ready&&sameSource&&nextBook.equals(bookId)&&nextChapter.equals(chapterNumber)){
                coverUrl=nextCover;
                offlineOnly=nextOffline;
                if(playing())publish(true);else play();
                return START_NOT_STICKY;
            }
            save();releasePlayer();source=uri;bookId=nextBook;chapterNumber=nextChapter;coverUrl=nextCover;offlineOnly=nextOffline;
            ChapterQueue.activate(this,bookId);
            title=intent.getStringExtra("title");if(title==null||title.isEmpty())title="Livre audio";
            state="Loading";session.setActive(true);publish(true);
            try{
                MediaPlayer p=new MediaPlayer();player=p;
                p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                p.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);
                if("https".equals(uri.getScheme()))p.setDataSource(this,Uri.parse(LibriVox.audioUrl(uri.toString()).toString()),java.util.Collections.singletonMap("android-allow-cross-domain-redirect","0"));else p.setDataSource(this,uri);
                p.setOnPreparedListener(mp->{if(player!=mp)return;ready=true;new ReadingState(this).opened(source,title,bookId,coverUrl,chapterNumber);int pos=getSharedPreferences("audio-progress",MODE_PRIVATE).getInt(source.toString(),0);if(pos>0&&pos<mp.getDuration())mp.seekTo(pos);play();});
                p.setOnCompletionListener(mp->{if(player!=mp)return;getSharedPreferences("audio-progress",MODE_PRIVATE).edit().remove(source.toString()).apply();ready=false;
                    String next=followingChapter();
                    if(next.isEmpty()||(sleepDeadline>0&&SystemClock.elapsedRealtime()>=sleepDeadline)){stop();return;}
                    state="Loading";publish(true);selectChapter(bookId,next,true);
                });
                p.setOnErrorListener((mp,a,b)->{if(player==mp)stop("Impossible de lire ce fichier");return true;});
                p.prepareAsync();
            }catch(Exception e){stop("Impossible d’ouvrir l’audio");}
        }else if(CHAPTER.equals(action)){selectChapter(intent.getStringExtra("book_id"),intent.getStringExtra("chapter_number"),false);}
        else if(TOGGLE.equals(action)){if(playing())pause(false);else if(!ready&&"Loading".equals(state))stop();else play();}
        else if(BACK.equals(action))jump(-15000);
        else if(FORWARD.equals(action))jump(30000);
        else if(SEEK.equals(action))seek(intent.getIntExtra("position",0));
        else if(SPEED.equals(action)){float v=intent.getFloatExtra("speed",1f);if(validSpeed(v)){float old=speed;try{if(playing())player.setPlaybackParams(player.getPlaybackParams().setSpeed(v).setPitch(1f));speed=v;getSharedPreferences("audio-settings",MODE_PRIVATE).edit().putFloat("speed",speed).apply();}catch(Exception e){speed=old;}publish(true);}}
        else if(TIMER.equals(action)){int minutes=intent.getIntExtra("minutes",0);if(minutes==0||minutes==15||minutes==30||minutes==45||minutes==60){handler.removeCallbacks(sleep);sleepDeadline=0;if(minutes>0&&player!=null){sleepDeadline=SystemClock.elapsedRealtime()+minutes*60000L;handler.postDelayed(sleep,minutes*60000L);}publish(true);}}
        else if(STOP.equals(action))stop();
        else if(STATE.equals(action))publish(false);
        if(player==null&&!foreground)stopSelf();
        return START_NOT_STICKY;
    }
    private String downloadedCover(String book,String chapter,String requested){
        String bookCover="";
        for(org.json.JSONObject item:new DownloadStore(this).list()){
            if(!book.equals(item.optString("book")))continue;
            String cover=CoverArt.choose(item.optString("cover"),"");
            if(cover.isEmpty())continue;
            if(chapter.equals(item.optString("number")))return cover;
            if(bookCover.isEmpty())bookCover=cover;
        }
        return CoverArt.choose(requested,bookCover);
    }
    private String followingChapter(){
        if(!offlineOnly&&!ChapterQueue.forBook(bookId).isEmpty())return ChapterQueue.following(bookId,chapterNumber);
        if(!DownloadStore.valid(chapterNumber)||source==null||!DownloadStore.AUTHORITY.equals(source.getAuthority()))return "";
        long current=Long.parseLong(chapterNumber),closest=Long.MAX_VALUE;
        String next="";
        for(org.json.JSONObject item:new DownloadStore(this).list()){
            if(!bookId.equals(item.optString("book")))continue;
            String number=item.optString("number");
            if(!DownloadStore.valid(number))continue;
            long candidate=Long.parseLong(number);
            if(candidate>current&&candidate<closest){closest=candidate;next=number;}
        }
        return next;
    }
    private void selectChapter(String book,String number,boolean automatic){
        if((!ready&&!automatic)||!bookId.equals(book)||!DownloadStore.valid(number)||number.equals(chapterNumber))return;
        LibriVox.Chapter chapter=offlineOnly?null:ChapterQueue.find(book,number);
        boolean keepOffline=offlineOnly;
        final long request=++selectionGeneration;
        chapterWorker.execute(()->{
            try{
                DownloadStore store=new DownloadStore(this);
                Uri uri;
                String chapterTitle,art;
                if(store.saved(book,number)){
                    org.json.JSONObject metadata=store.list().stream().filter(item->book.equals(item.optString("book"))&&number.equals(item.optString("number"))).findFirst().orElseThrow(IllegalStateException::new);
                    uri=store.uri(book,number);
                    chapterTitle=metadata.optString("bookTitle")+" · "+metadata.optString("title");
                    art=metadata.optString("cover");
                }else if(chapter!=null){
                    uri=Uri.parse(LibriVox.resolveStream(chapter.url));
                    chapterTitle=chapter.bookTitle+" · "+chapter.title;
                    art=chapter.cover;
                }else throw new IllegalStateException("Chapter unavailable");
                handler.post(()->{
                    if(request!=selectionGeneration||!bookId.equals(book)||(!ready&&!automatic))return;
                    if(sleepDeadline>0&&SystemClock.elapsedRealtime()>=sleepDeadline){if(automatic)stop();return;}
                    onStartCommand(new Intent(this,AudioService.class).setAction(OPEN).setData(uri).putExtra("title",chapterTitle)
                        .putExtra("book_id",book).putExtra("chapter_number",number).putExtra("cover_url",art).putExtra("offline_only",keepOffline),0,0);
                });
            }catch(Exception ex){handler.post(()->{if(request==selectionGeneration){android.widget.Toast.makeText(this,AppLanguage.text(this,R.string.l10n_android_service_chapter_unavailable),android.widget.Toast.LENGTH_SHORT).show();if(automatic)stop();else publish(false);}});}
        });
    }
    static boolean validSpeed(float v){return v==.75f||v==1f||v==1.25f||v==1.5f||v==1.75f||v==2f;}
    private boolean playing(){try{return ready&&player!=null&&player.isPlaying();}catch(Exception e){return false;}}
    private int position(){try{return ready?player.getCurrentPosition():0;}catch(Exception e){return 0;}}
    private int duration(){try{return ready?player.getDuration():0;}catch(Exception e){return 0;}}
    private void play(){
        if(!ready||player==null)return;
        try{
            if(!focusHeld){focusHeld=audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;}
            if(!focusHeld){state="Audio focus unavailable";publish(true);return;}
            player.start();try{player.setPlaybackParams(player.getPlaybackParams().setSpeed(speed).setPitch(1f));}catch(Exception e){speed=1f;}state="Playing";publish(true);
        }catch(Exception e){state="Playback unavailable";publish(true);}
    }
    private void pause(boolean transientLoss){
        selectionGeneration++;if(!ready&&"Loading".equals(state)){stop();return;}
        try{if(playing())player.pause();}catch(IllegalStateException ignored){}save();
        if(!transientLoss){resumeOnGain=false;abandon();}
        if(ready){state="Paused";publish(true);}
    }
    private void abandon(){if(focusHeld){audio.abandonAudioFocusRequest(focus);focusHeld=false;}}
    private void seek(long target){if(ready&&player!=null){try{player.seekTo((int)Math.max(0,Math.min((long)duration(),target)));publish(true);}catch(IllegalStateException ignored){}}}
    private void jump(int offset){seek((long)position()+offset);}
    private void save(){if(ready&&source!=null)getSharedPreferences("audio-progress",MODE_PRIVATE).edit().putInt(source.toString(),position()).putInt("duration:"+source,duration()).apply();}
    private void releasePlayer(){ready=false;if(player!=null){player.release();player=null;}abandon();resumeOnGain=false;}
    private void stop(){stop("");}
    private void stop(String error){selectionGeneration++;ChapterQueue.clear();chapterNumber="";handler.removeCallbacks(sleep);sleepDeadline=0;save();releasePlayer();lastError=error;state="Stopped";session.setActive(false);publish(false);if(foreground){stopForeground(STOP_FOREGROUND_REMOVE);foreground=false;}stopSelf();}
    private PendingIntent action(String action,int request){return PendingIntent.getService(this,request,new Intent(this,AudioService.class).setAction(action),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    private Notification notification(){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,PlayerActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(title).setContentText(displayState(this,state)).setContentIntent(open).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(playing())
          .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_rew,"−15s",action(BACK,1)).build())
          .addAction(new Notification.Action.Builder(playing()?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,AppLanguage.text(this,playing()?R.string.l10n_audio_pause:R.string.l10n_audio_play),action(TOGGLE,2)).build())
          .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_ff,"+30s",action(FORWARD,3)).build())
          .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,AppLanguage.text(this,R.string.l10n_web_copy_stop),action(STOP,4)).build())
          .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2)).build();
    }
    private void publish(boolean notify){
        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,title).putLong(MediaMetadata.METADATA_KEY_DURATION,duration()).build());
        int playback=playing()?PlaybackState.STATE_PLAYING:ready?PlaybackState.STATE_PAUSED:state.equals("Loading")?PlaybackState.STATE_BUFFERING:PlaybackState.STATE_STOPPED;
        session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_STOP|PlaybackState.ACTION_SEEK_TO|PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_REWIND|PlaybackState.ACTION_FAST_FORWARD).setState(playback,position(),playing()?speed:0f).build());
        sendBroadcast(new Intent(STATE).setPackage(getPackageName()).putExtra("title",title).putExtra("state",state).putExtra("error",lastError).putExtra("position",position()).putExtra("duration",duration()).putExtra("speed",speed).putExtra("sleep_remaining",Math.max(0L,sleepDeadline-SystemClock.elapsedRealtime())).putExtra("source",source==null?"":source.toString()).putExtra("book_id",bookId).putExtra("chapter_number",chapterNumber).putExtra("cover_url",coverUrl).putExtra("offline_only",offlineOnly),STATE_PERMISSION);
        if(notify&&foreground)getSystemService(NotificationManager.class).notify(ID,notification());
    }
    @Override public void onDestroy(){if(live==this)live=null;selectionGeneration++;chapterWorker.shutdownNow();ChapterQueue.clear();handler.removeCallbacksAndMessages(null);save();releasePlayer();unregisterReceiver(noisy);session.release();super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}
}
