package org.lisbook.mobile;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.Locale;
import java.util.function.Consumer;

/** Quiet Knowledge native design primitives, shared by both Android screens. */
final class MobileUi {
    static final int BG=0xff080f0b,SURFACE=0xff111c14,ELEVATED=0xff18231b,INK=0xfff3f5ee,MUTED=0xffb2beb5,ACCENT=0xff91df36,SOFT=0xff1b3318,LINE=0xff29382c,DARK=0xff10200c;
    private final Context c;
    private LinearLayout mountedRoot,mountedBody;
    static boolean railFor(int width,int height){return width>=720&&height>=400&&width>height;}
    boolean rail(){android.content.res.Configuration cfg=c.getResources().getConfiguration();return mountedRoot!=null&&railFor(cfg.screenWidthDp,cfg.screenHeightDp);}
    void mountShell(android.app.Activity activity,LinearLayout body){mountedBody=body;mountedRoot=row();mountedRoot.setGravity(Gravity.TOP);mountedRoot.setBackgroundColor(BG);mountedRoot.addView(body,new LinearLayout.LayoutParams(0,-1,1));activity.setContentView(mountedRoot);}
    void placeNav(LinearLayout body,LinearLayout previous,LinearLayout next){if(previous!=null&&previous.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)previous.getParent()).removeView(previous);if(rail()&&mountedRoot!=null){mountedRoot.addView(next,0,new LinearLayout.LayoutParams(dp(88),-1));}else body.addView(next,new LinearLayout.LayoutParams(-1,-2));}
    MobileUi(Context context){c=context;}
    static int contentWidth(int widthDp){return Math.min(widthDp,1280);}
    static int contentLimit(int width,int height){return railFor(width,height)?1280:720;}
    private int contentLimit(){android.content.res.Configuration cfg=c.getResources().getConfiguration();return contentLimit(cfg.screenWidthDp,cfg.screenHeightDp);}
    int contentWidth(){android.content.res.Configuration config=c.getResources().getConfiguration();return Math.min(contentLimit(),Math.max(0,Math.min(config.screenWidthDp,Math.round(c.getResources().getDisplayMetrics().widthPixels/c.getResources().getDisplayMetrics().density))-(rail()?88:0)));}
    boolean wide(){android.content.res.Configuration cfg=c.getResources().getConfiguration();return railFor(cfg.screenWidthDp,cfg.screenHeightDp)&&contentWidth()>=700;}
    static int boundedWidth(int available,int maximum){return Math.max(0,Math.min(available,maximum));}
    void content(ScrollView scroll,LinearLayout body){
        // ScrollView must never receive a fixed-width direct child. Use its actual measure spec.
        FrameLayout frame=new FrameLayout(c){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                int width=MeasureSpec.getSize(widthSpec);
                FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)body.getLayoutParams();
                lp.width=MeasureSpec.getMode(widthSpec)==MeasureSpec.UNSPECIFIED?LayoutParams.MATCH_PARENT:boundedWidth(width,dp(contentLimit()));
                super.onMeasure(widthSpec,heightSpec);
            }
        };
        frame.addView(body,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        scroll.addView(frame,new ScrollView.LayoutParams(-1,-2));
    }
    void action(LinearLayout row,View child,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(48),dp(48));lp.leftMargin=dp(gap);row.addView(child,lp);}

    void boundedAction(LinearLayout parent,View view,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(wide()?dp(300):-1,-2);lp.topMargin=dp(top);lp.gravity=parent.getGravity()&Gravity.HORIZONTAL_GRAVITY_MASK;parent.addView(view,lp);}
    int dp(float n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    LinearLayout column(){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView text(String value,float sp,int color,boolean bold){TextView t=new TextView(c);t.setText(value);t.setTextSize(sp);t.setTextColor(color);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));t.setIncludeFontPadding(false);return t;}
    TextView heading(String value,float sp){TextView t=text(value,sp,INK,true);t.setLetterSpacing(-.025f);return t;}
    GradientDrawable shape(int color,int radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    Drawable ripple(int color,int radius,int stroke){return new RippleDrawable(ColorStateList.valueOf(0x258fd14f),shape(color,radius,stroke),shape(Color.WHITE,radius,0));}
    void pad(View v,int l,int t,int r,int b){v.setPadding(dp(l),dp(t),dp(r),dp(b));}
    void gap(LinearLayout parent,int size){View v=new View(c);parent.addView(v,new LinearLayout.LayoutParams(1,dp(size)));}
    void add(LinearLayout parent,View v,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);parent.addView(v,lp);}
    void weight(LinearLayout row,View child,int margin){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(margin);row.addView(child,lp);}
    Button button(String value,boolean primary,Runnable click){
        Button b=new Button(c);b.setAllCaps(false);b.setText(value);b.setTextSize(14);b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{0xff829087,primary?DARK:INK}));b.setBackground(ripple(primary?ACCENT:ELEVATED,12,primary?0:LINE));b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setMinWidth(0);b.setMinimumWidth(0);pad(b,12,10,12,10);b.setOnClickListener(v->click.run());return b;
    }
    FrameLayout iconAction(String name,String label,boolean active,Runnable click){
        FrameLayout b=new FrameLayout(c);b.setBackground(ripple(active?SOFT:ELEVATED,12,LINE));b.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(48)));FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(dp(23),dp(23),Gravity.CENTER);b.addView(new Icon(c,name,active?ACCENT:INK),p);b.setContentDescription(label);b.setFocusable(true);b.setOnClickListener(v->click.run());return b;
    }
    View icon(String name,int color,int size){Icon v=new Icon(c,name,color);v.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return v;}
    View tileIcon(String name,int tint,int size){FrameLayout wrap=new FrameLayout(c);wrap.setBackground(shape(SOFT,14,0));FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(dp(size-16),dp(size-16),Gravity.CENTER);wrap.addView(new Icon(c,name,tint),p);wrap.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));wrap.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return wrap;}
    LinearLayout card(String title,String description,String icon,Runnable click){
        LinearLayout box=column();pad(box,12,12,12,12);box.setBackground(ripple(SURFACE,16,LINE));box.setMinimumHeight(dp(100));box.addView(tileIcon(icon,ACCENT,40));
        TextView label=heading(title,17);add(box,label,8);TextView sub=text(description,13,MUTED,false);sub.setLineSpacing(dp(2),1f);add(box,sub,6);
        box.setFocusable(true);box.setContentDescription(title+". "+description);box.setOnClickListener(v->click.run());return box;
    }
    LinearLayout nav(String active,Consumer<String> select){
        boolean side=rail();LinearLayout bar=side?column():row();bar.setBackgroundColor(SURFACE);pad(bar,side?4:10,side?20:7,side?4:10,6);
        String[] labels={"Home","Library","Discover","Read"},captions={"Accueil","Bibliothèque","Découvrir","Lecture"},icons={"home","library","discover","book"};
        for(int i=0;i<labels.length;i++){
            String label=labels[i];boolean selected=label.equals(active);
            LinearLayout tab=column();tab.setGravity(Gravity.CENTER);pad(tab,3,5,3,4);tab.setMinimumHeight(dp(56));
            FrameLayout holder=new FrameLayout(c);holder.setBackground(ripple(selected?SOFT:BG,18,0));FrameLayout.LayoutParams glyph=new FrameLayout.LayoutParams(dp(23),dp(23),Gravity.CENTER);holder.addView(new Icon(c,icons[i],selected?ACCENT:MUTED),glyph);tab.addView(holder,new LinearLayout.LayoutParams(dp(54),dp(32)));
            TextView caption=text(captions[i],11,selected?ACCENT:MUTED,selected);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,-2);cp.topMargin=dp(3);tab.addView(caption,cp);tab.setContentDescription(captions[i]+(selected?", sélectionné":""));tab.setSelected(selected);tab.setFocusable(true);tab.setOnClickListener(v->select.accept(label));if(side){tab.setMinimumHeight(dp(72));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);bar.addView(tab,lp);}else bar.addView(tab,new LinearLayout.LayoutParams(0,-2,1));
        }
        return bar;
    }
    /** Lisbook-owned dropdown: no Spinner popup or platform AlertDialog. */
    final class Choice extends TextView {
        private final String title;private final String[] options;private int selected;private Runnable changed;
        Choice(String title,String[] options){super(c);this.title=title;this.options=options.clone();setTextSize(14);setTextColor(INK);setGravity(Gravity.CENTER_VERTICAL);setMinimumHeight(dp(48));pad(this,12,8,12,8);setBackground(ripple(ELEVATED,12,LINE));setFocusable(true);setMaxLines(1);setEllipsize(TextUtils.TruncateAt.END);refresh();setOnClickListener(v->new LisbookDialog.Builder(c).setTitle(title).setItems(this.options,(d,i)->{selected=i;refresh();if(changed!=null)changed.run();}).setNegativeButton("Fermer",null).show());}
        private void refresh(){setText(options[selected]+"  ▾");setContentDescription(title+" : "+options[selected]);}
        int getSelectedItemPosition(){return selected;}
        void onChange(Runnable action){changed=action;}
        @Override public void setEnabled(boolean enabled){super.setEnabled(enabled);setAlpha(enabled?1f:.5f);}
    }
    void systemInsets(View root){
        if(root==mountedBody&&mountedRoot!=null)root=mountedRoot;
        root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        root.requestApplyInsets();
    }
    static String clock(int ms){int s=Math.max(0,ms/1000);return String.format(Locale.ROOT,"%d:%02d",s/60,s%60);}
    final class MiniPlayer extends LinearLayout {
        final TextView title,subtitle;final ProgressBar progress;final ImageView toggle;final Consumer<String> control;
        MiniPlayer(Consumer<String> action){
            super(c);control=action;setOrientation(VERTICAL);pad(this,12,7,12,5);setVisibility(GONE);
            LinearLayout panel=column();panel.setBackground(shape(ELEVATED,16,LINE));pad(panel,12,10,10,8);addView(panel,new LinearLayout.LayoutParams(-1,-2));
            LinearLayout top=row();top.addView(tileIcon("audio",ACCENT,40));LinearLayout labels=column();pad(labels,10,0,5,0);
            labels.setOnClickListener(v->c.startActivity(new Intent(c,PlayerActivity.class)));labels.setFocusable(true);labels.setContentDescription("Ouvrir le lecteur audio");
            title=text("En cours de lecture",14,INK,true);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);labels.addView(title);
            subtitle=text("",11,MUTED,false);subtitle.setMaxLines(1);add(labels,subtitle,4);top.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            toggle=new ImageView(c);toggle.setScaleType(ImageView.ScaleType.CENTER_INSIDE);playbackIcon(toggle,false,DARK);toggle.setBackground(ripple(ACCENT,22,0));toggle.setContentDescription("Lire ou mettre en pause");toggle.setFocusable(true);toggle.setOnClickListener(v->control.accept(AudioService.TOGGLE));top.addView(toggle,new LinearLayout.LayoutParams(dp(48),dp(48)));panel.addView(top);
            progress=new ProgressBar(c,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(1000);progress.setProgressTintList(ColorStateList.valueOf(ACCENT));progress.setProgressBackgroundTintList(ColorStateList.valueOf(LINE));progress.setContentDescription("Progression de lecture");panel.addView(progress,new LinearLayout.LayoutParams(-1,dp(5)));
            
        }
        void update(Intent i){
            String state=i.getStringExtra("state");setVisibility(state==null||state.equals("Stopped")?GONE:VISIBLE);
            String name=i.getStringExtra("title");String[] parts=(name==null?"Lisbook":name).split(" · ",2);title.setText(parts[0]);int pos=i.getIntExtra("position",0),duration=i.getIntExtra("duration",0);
            subtitle.setMaxLines(2);subtitle.setText((parts.length>1?parts[1]+" · ":"")+clock(pos)+" / "+clock(duration));progress.setProgress(duration>0?(int)Math.min(1000,1000L*pos/duration):0);
            boolean playing="Playing".equals(state);playbackIcon(toggle,playing,DARK);toggle.setContentDescription(playing?"Pause":"Écouter");
        }
    }
    static android.graphics.drawable.Drawable lucide(Context c,String name,int color){String resource;switch(name){case "home": resource="lucide_house";break;case "library": resource="lucide_library_big";break;case "audio": resource="lucide_headphones";break;case "book": resource="lucide_book_open";break;case "discover": resource="lucide_compass";break;case "folder": resource="lucide_folder";break;case "pdf": resource="lucide_file_text";break;case "play": resource="lucide_play";break;case "pause": resource="lucide_pause";break;case "download": resource="lucide_download";break;case "heart": resource="lucide_heart";break;case "search": resource="lucide_search";break;case "settings": resource="lucide_settings";break;case "more": resource="lucide_ellipsis_vertical";break;case "previous": resource="lucide_skip_back";break;case "next": resource="lucide_skip_forward";break;case "rewind": resource="lucide_rotate_ccw";break;case "forward": resource="lucide_rotate_cw";break;case "close": resource="lucide_x";break;case "chevron": resource="lucide_chevron_right";break;default:return null;}int id=c.getResources().getIdentifier(resource,"drawable",c.getPackageName());if(id==0)return null;android.graphics.drawable.Drawable d=c.getDrawable(id).mutate();d.setTint(color);return d;}
    static void playbackIcon(ImageView image,boolean playing,int color){image.setImageDrawable(lucide(image.getContext(),playing?"pause":"play",color));}
    private static final class Icon extends View{
        final String name;final android.graphics.drawable.Drawable shared;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(Context c,String name,int color){super(c);this.name=name;shared=lucide(c,name,color);p.setColor(color);p.setStrokeWidth(1.8f);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
        void line(Canvas c,float x,float y,float x2,float y2){c.drawLine(x,y,x2,y2,p);}
        void path(Canvas c,float... a){Path q=new Path();q.moveTo(a[0],a[1]);for(int i=2;i<a.length;i+=2)q.lineTo(a[i],a[i+1]);c.drawPath(q,p);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);if(shared!=null){int size=Math.min(getWidth(),getHeight());shared.setBounds((getWidth()-size)/2,(getHeight()-size)/2,(getWidth()+size)/2,(getHeight()+size)/2);shared.draw(c);return;}c.save();float s=Math.min(getWidth(),getHeight())/24f;c.translate((getWidth()-24*s)/2,(getHeight()-24*s)/2);c.scale(s,s);
            switch(name){
                case "brand":c.save();c.rotate(-12,12,12);Path brand=new Path();brand.moveTo(6,3);brand.lineTo(12,3);brand.quadTo(21,3,21,12);brand.lineTo(21,18);brand.quadTo(21,21,18,21);brand.lineTo(6,21);brand.quadTo(3,21,3,18);brand.lineTo(3,6);brand.quadTo(3,3,6,3);brand.close();c.drawPath(brand,p);c.restore();break;
                case "home":path(c,3,11,12,3,21,11,21,21,15,21,15,14,9,14,9,21,3,21,3,11);break;
                case "library":c.drawRoundRect(3,4,8,21,1,1,p);c.drawRoundRect(10,3,15,21,1,1,p);path(c,17,5,20,4,23,20,19,21,17,5);break;
                case "audio":c.drawArc(3,3,21,21,180,180,false,p);c.drawRoundRect(3,11,7,20,2,2,p);c.drawRoundRect(17,11,21,20,2,2,p);break;
                case "book":path(c,12,6,8,4,3,4,3,20,8,20,12,22,16,20,21,20,21,4,16,4,12,6,12,22);break;
                case "discover":c.drawCircle(12,12,9,p);path(c,16,8,13,13,8,16,11,11,16,8);break;
                case "folder":path(c,3,7,10,7,12,10,21,10,21,20,3,20,3,7);break;
                case "video":c.drawRoundRect(3,5,21,19,3,3,p);path(c,10,9,15,12,10,15,10,9);break;
                case "pdf":path(c,6,3,15,3,20,8,20,21,6,21,6,3,15,3,15,8,20,8);line(c,9,12,17,12);line(c,9,16,17,16);break;
                case "play":path(c,8,4,20,12,8,20,8,4);break;
                case "download":line(c,12,3,12,15);path(c,7,10,12,15,17,10);path(c,4,16,4,21,20,21,20,16);break;
                case "check":path(c,5,12,10,17,20,7);break;
                case "heart":{Path h=new Path();h.moveTo(12,21);h.cubicTo(2,14,1,9,5,5);h.cubicTo(8,2,11,5,12,7);h.cubicTo(14,3,18,2,20,6);h.cubicTo(24,11,19,16,12,21);c.drawPath(h,p);break;}
                case "trash":line(c,4,6,20,6);path(c,7,6,8,21,16,21,17,6);path(c,9,6,9,3,15,3,15,6);break;
                case "search":c.drawCircle(10,10,6,p);line(c,14.5f,14.5f,21,21);break;
                case "settings":c.drawCircle(12,12,4,p);c.drawCircle(12,12,9,p);for(int j=0;j<8;j++){double a=j*Math.PI/4;line(c,12+(float)Math.cos(a)*9,12+(float)Math.sin(a)*9,12+(float)Math.cos(a)*11,12+(float)Math.sin(a)*11);}break;
                case "more":c.drawCircle(12,5,1,p);c.drawCircle(12,12,1,p);c.drawCircle(12,19,1,p);break;
                case "grid":c.drawRoundRect(3,3,10,10,1,1,p);c.drawRoundRect(14,3,21,10,1,1,p);c.drawRoundRect(3,14,10,21,1,1,p);c.drawRoundRect(14,14,21,21,1,1,p);break;
                case "list":for(int j=5;j<=19;j+=7){c.drawCircle(4,j,1,p);line(c,8,j,21,j);}break;
                case "speed":c.drawCircle(12,12,9,p);path(c,7,15,12,12,17,7);break;
                case "moon":{Path m=new Path();m.moveTo(12,3);m.cubicTo(5,3,1,11,5,17);m.cubicTo(9,24,20,21,22,13);m.cubicTo(12,19,7,10,12,3);c.drawPath(m,p);break;}
                case "previous":line(c,5,4,5,20);path(c,19,4,7,12,19,20,19,4);break;
                case "next":line(c,19,4,19,20);path(c,5,4,17,12,5,20,5,4);break;
                case "rewind":c.drawArc(4,4,20,20,-90,-285,false,p);path(c,8,3,4,4,5,9);break;
                case "forward":c.drawArc(4,4,20,20,-90,285,false,p);path(c,16,3,20,4,19,9);break;
                case "close":line(c,6,6,18,18);line(c,18,6,6,18);break;
                case "down":path(c,5,9,12,16,19,9);break;
                case "chevron":path(c,9,6,15,12,9,18);break;
                default:c.drawCircle(12,12,7,p);break;
            }c.restore();
        }
    }
}
