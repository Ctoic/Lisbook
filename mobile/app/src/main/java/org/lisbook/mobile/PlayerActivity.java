package org.lisbook.mobile;
import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class PlayerActivity extends Activity {
    private MobileUi ui;private TextView title,status,times,play;private Button speed,timer;private SeekBar seek;private ImageView art;private String lastArt="";private boolean dragging=false;private int duration;private boolean ready=false;private String source="";
    private final BroadcastReceiver receiver=new BroadcastReceiver(){public void onReceive(Context c,Intent i){update(i);}};
    private void send(String action){send(new Intent(this,AudioService.class).setAction(action));}
    private void send(Intent i){try{startService(i);}catch(Exception e){status.setText("Playback unavailable");}}
    @Override public void onCreate(Bundle state){super.onCreate(state);ui=new MobileUi(this);LinearLayout root=ui.column();root.setBackgroundColor(MobileUi.BG);setContentView(root);ui.systemInsets(root);
        ScrollView scroll=new ScrollView(this);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));LinearLayout body=ui.column();ui.pad(body,22,16,22,24);scroll.addView(body);
        LinearLayout header=ui.row();header.addView(ui.iconAction("chevron","Close player",false,this::finish));TextView heading=ui.heading("Now playing",22);ui.pad(heading,14,0,0,0);header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));ui.add(body,header,0);
        art=new ImageView(this);art.setBackground(ui.shape(MobileUi.SOFT,20,0));art.setClipToOutline(true);art.setImageResource(android.R.drawable.ic_media_play);art.setScaleType(ImageView.ScaleType.CENTER);art.setContentDescription("Audiobook artwork");int size=Math.min(ui.dp(280),Math.max(ui.dp(100),getResources().getDisplayMetrics().widthPixels-ui.dp(52)));LinearLayout.LayoutParams artwork=new LinearLayout.LayoutParams(size,size);artwork.gravity=Gravity.CENTER_HORIZONTAL;artwork.topMargin=ui.dp(24);body.addView(art,artwork);
        title=ui.heading("No active audio",25);title.setGravity(Gravity.CENTER);title.setMaxLines(4);ui.add(body,title,22);status=ui.text("Choose an audiobook in Library or Discover",13,MobileUi.MUTED,false);status.setGravity(Gravity.CENTER);ui.add(body,status,8);
        seek=new SeekBar(this);seek.setMax(1000);seek.setProgressTintList(ColorStateList.valueOf(MobileUi.ACCENT));seek.setThumbTintList(ColorStateList.valueOf(MobileUi.ACCENT));seek.setContentDescription("Seek audio");ui.add(body,seek,22);
        times=ui.text("0:00 / 0:00",12,MobileUi.MUTED,false);times.setGravity(Gravity.CENTER);ui.add(body,times,4);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){dragging=true;}public void onProgressChanged(SeekBar b,int p,boolean user){if(user&&duration>0)times.setText(MobileUi.clock((int)(duration*(long)p/1000))+" / "+MobileUi.clock(duration));}public void onStopTrackingTouch(SeekBar b){dragging=false;if(ready)send(new Intent(PlayerActivity.this,AudioService.class).setAction(AudioService.SEEK).putExtra("position",(int)(duration*(long)b.getProgress()/1000)));}});
        LinearLayout controls=ui.row();controls.setGravity(Gravity.CENTER);controls.addView(ui.button("−15 s",false,()->send(AudioService.BACK)));play=ui.text("▶",32,MobileUi.DARK,true);play.setGravity(Gravity.CENTER);play.setBackground(ui.ripple(MobileUi.ACCENT,36,0));play.setContentDescription("Play");play.setFocusable(true);play.setOnClickListener(v->{if(ready)send(AudioService.TOGGLE);});LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(ui.dp(72),ui.dp(72));p.leftMargin=ui.dp(12);p.rightMargin=ui.dp(12);controls.addView(play,p);controls.addView(ui.button("+30 s",false,()->send(AudioService.FORWARD)));ui.add(body,controls,20);
        LinearLayout tools=ui.row();speed=ui.button("Speed · 1×",false,this::speedDialog);timer=ui.button("Sleep timer",false,this::timerDialog);ui.weight(tools,speed,0);ui.weight(tools,timer,8);ui.add(body,tools,20);
        ui.add(body,ui.button("Stop playback",false,()->send(AudioService.STOP)),10);seek.setEnabled(false);
    }
    private void speedDialog(){if(!ready)return;float[] values={.75f,1f,1.25f,1.5f,1.75f,2f};String[] labels={"0.75×","1×","1.25×","1.5×","1.75×","2×"};new AlertDialog.Builder(this).setTitle("Playback speed").setItems(labels,(d,n)->send(new Intent(this,AudioService.class).setAction(AudioService.SPEED).putExtra("speed",values[n]))).setNegativeButton("Cancel",null).show();}
    private void timerDialog(){if(!ready)return;int[] values={0,15,30,45,60};new AlertDialog.Builder(this).setTitle("Pause after").setItems(new String[]{"Off","15 minutes","30 minutes","45 minutes","60 minutes"},(d,n)->send(new Intent(this,AudioService.class).setAction(AudioService.TIMER).putExtra("minutes",values[n]))).setNegativeButton("Cancel",null).show();}
    private void update(Intent i){String state=i.getStringExtra("state");boolean stopped=state==null||state.equals("Stopped");ready=!stopped&&i.getIntExtra("duration",0)>0;duration=i.getIntExtra("duration",0);int pos=i.getIntExtra("position",0);source=i.getStringExtra("source");title.setText(stopped?"No active audio":i.getStringExtra("title"));status.setText(stopped?"Choose an audiobook in Library or Discover":state+(source!=null&&source.startsWith("https:")?" · Online":" · On device"));boolean playing="Playing".equals(state);play.setText(playing?"Ⅱ":"▶");play.setContentDescription(playing?"Pause":"Play");play.setEnabled(ready);seek.setEnabled(ready);speed.setEnabled(ready);timer.setEnabled(ready);if(!dragging){seek.setProgress(duration>0?(int)Math.min(1000,1000L*pos/duration):0);times.setText(MobileUi.clock(pos)+" / "+MobileUi.clock(duration));}speed.setText("Speed · "+i.getFloatExtra("speed",1f)+"×");long remaining=i.getLongExtra("sleep_remaining",0);timer.setText(remaining>0?"Sleep · "+((remaining+59999)/60000)+" min":"Sleep timer");
        String id=i.getStringExtra("book_id"),url=i.getStringExtra("cover_url");if(id==null)id="";if(url==null)url="";String key=stopped?"":id+"|"+url;if(!key.equals(lastArt)){lastArt=key;art.setTag(null);art.setImageResource(android.R.drawable.ic_media_play);art.setScaleType(ImageView.ScaleType.CENTER);if(!stopped&&DownloadStore.valid(id))CoverArt.bind(this,art,id,url,false);}
    }
    @Override protected void onStart(){super.onStart();IntentFilter f=new IntentFilter(AudioService.STATE);if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,f,AudioService.STATE_PERMISSION,null,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(receiver,f,AudioService.STATE_PERMISSION,null);send(AudioService.STATE);}
    @Override protected void onStop(){unregisterReceiver(receiver);super.onStop();}
}
