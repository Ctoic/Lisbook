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

/** Shared Android layout, component and appearance rules for Lisbook. */
final class MobileUi {
    final int BG,SURFACE,ELEVATED,INK,MUTED,ACCENT,SOFT,LINE,DARK,CONTROL_BORDER;
    final boolean light;
    static final int SPACE_1=DesignTokens.SPACE_1, SPACE_2=DesignTokens.SPACE_2, SPACE_3=DesignTokens.SPACE_3, SPACE_4=DesignTokens.SPACE_4, SPACE_5=DesignTokens.SPACE_6;
    static final int TARGET=DesignTokens.CONTROL_SIZE, CONTROL_RADIUS=DesignTokens.RADIUS_CONTROL, PANEL_RADIUS=DesignTokens.RADIUS_PANEL;
    private final Context c;
    private LinearLayout mountedRoot,mountedBody,outerShell;
    static boolean railFor(int width,int height){return width>=720&&height>=400&&width>height;}
    boolean rail(){android.content.res.Configuration cfg=c.getResources().getConfiguration();return mountedRoot!=null&&railFor(cfg.screenWidthDp,cfg.screenHeightDp);}
    static int railWidthFor(int width){return width>=1100?172:width>=900?148:88;}
    private int railWidth(){return railWidthFor(c.getResources().getConfiguration().screenWidthDp);}
    static boolean contextPaneFor(int width){return width>=640;}
    void mountShell(android.app.Activity activity,LinearLayout body){
        mountedBody=body;outerShell=column();outerShell.setBackgroundColor(BG);mountedRoot=row();mountedRoot.setGravity(Gravity.TOP);
        outerShell.addView(mountedRoot,new LinearLayout.LayoutParams(-1,0,1));mountedRoot.addView(body,new LinearLayout.LayoutParams(0,-1,1));activity.setContentView(outerShell);
    }
    LinearLayout mountPage(android.app.Activity activity){
        LinearLayout page=column();
        page.setBackgroundColor(BG);
        mountShell(activity,page);
        systemInsets(page);
        return page;
    }
    void placeNav(LinearLayout body,LinearLayout previous,LinearLayout next){
        if(previous!=null&&previous.getParent() instanceof ViewGroup)((ViewGroup)previous.getParent()).removeView(previous);
        boolean side=rail();
        // In landscape the audio dock spans the rail and main content. In
        // portrait it returns above the bottom tabs; the same view retains state.
        if(outerShell!=null){
            LinearLayout from=side?body:outerShell,to=side?outerShell:body;
            for(int i=0;i<from.getChildCount();i++){View child=from.getChildAt(i);if(child instanceof MiniPlayer){from.removeViewAt(i);to.addView(child,new LinearLayout.LayoutParams(-1,-2));break;}}
        }
        if(side&&mountedRoot!=null)mountedRoot.addView(next,0,new LinearLayout.LayoutParams(dp(railWidth()),-1));else body.addView(next,new LinearLayout.LayoutParams(-1,-2));
    }
    MobileUi(Context context){
        c=context;light=AppAppearance.isLight(context);
        BG=light?DesignTokens.LIGHT_CANVAS:DesignTokens.DARK_CANVAS;
        SURFACE=light?DesignTokens.LIGHT_SURFACE:DesignTokens.DARK_SURFACE;
        ELEVATED=light?DesignTokens.LIGHT_ELEVATED:DesignTokens.DARK_ELEVATED;
        INK=light?DesignTokens.LIGHT_TEXT:DesignTokens.DARK_TEXT;
        MUTED=light?DesignTokens.LIGHT_MUTED:DesignTokens.DARK_MUTED;
        ACCENT=light?DesignTokens.LIGHT_ACCENT:DesignTokens.DARK_ACCENT;
        SOFT=light?DesignTokens.LIGHT_ACCENT_SOFT:DesignTokens.DARK_ACCENT_SOFT;
        LINE=light?DesignTokens.LIGHT_BORDER:DesignTokens.DARK_BORDER;
        DARK=light?DesignTokens.LIGHT_INK:DesignTokens.DARK_INK;
        CONTROL_BORDER=light?DesignTokens.LIGHT_CONTROL_LINE:DesignTokens.DARK_CONTROL_LINE;
    }
    String tr(int id,Object... args){return AppLanguage.text(c,id,args);}
    static int contentWidth(int widthDp){return Math.min(widthDp,1280);}
    static int contentLimit(int width,int height){return railFor(width,height)?1280:720;}
    private int contentLimit(){android.content.res.Configuration cfg=c.getResources().getConfiguration();return contentLimit(cfg.screenWidthDp,cfg.screenHeightDp);}
    int contentWidth(){android.content.res.Configuration config=c.getResources().getConfiguration();return Math.min(contentLimit(),Math.max(0,Math.min(config.screenWidthDp,Math.round(c.getResources().getDisplayMetrics().widthPixels/c.getResources().getDisplayMetrics().density))-(rail()?railWidth():0)));}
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
    void contentInsets(View view,int top,int bottom){
        int horizontal=rail()?SPACE_5:SPACE_4;
        pad(view,horizontal,top,horizontal,bottom);
    }
    void auxiliaryNav(android.app.Activity activity,LinearLayout body,String active){
        placeNav(body,null,nav(active,tab->{
            Intent intent=new Intent(activity,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("tab",tab);
            activity.startActivity(intent);activity.finish();
        }));
    }
    final class AuxiliaryAudio{
        private final MiniPlayer dock;
        private boolean registered;
        private final android.content.BroadcastReceiver receiver=new android.content.BroadcastReceiver(){public void onReceive(Context context,Intent i){dock.update(i);}};
        AuxiliaryAudio(LinearLayout body){dock=new MiniPlayer(this::send);body.addView(dock,new LinearLayout.LayoutParams(-1,-2));}
        private void send(String action){try{c.startService(new Intent(c,AudioService.class).setAction(action));}catch(Exception ignored){}}
        void start(){if(registered)return;android.content.IntentFilter filter=new android.content.IntentFilter(AudioService.STATE);if(android.os.Build.VERSION.SDK_INT>=33)c.registerReceiver(receiver,filter,AudioService.STATE_PERMISSION,null,Context.RECEIVER_NOT_EXPORTED);else c.registerReceiver(receiver,filter,AudioService.STATE_PERMISSION,null);registered=true;AudioService.requestState(c);}
        void stop(){if(registered){c.unregisterReceiver(receiver);registered=false;}}
    }
    /** Keep a compact toolbar outside the scroll viewport, inside system insets. */
    void pinHeader(ScrollView scroll,View header){
        if(!(scroll.getParent() instanceof LinearLayout))throw new IllegalArgumentException("Header needs a vertical scroll host");
        LinearLayout parent=(LinearLayout)scroll.getParent();
        if(parent.getOrientation()!=LinearLayout.VERTICAL)throw new IllegalArgumentException("Header needs a vertical host");
        FrameLayout frame=new FrameLayout(c){
            @Override protected void onMeasure(int w,int h){
                FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)header.getLayoutParams();
                lp.width=MeasureSpec.getMode(w)==MeasureSpec.UNSPECIFIED?-1:boundedWidth(Math.max(0,MeasureSpec.getSize(w)-getPaddingLeft()-getPaddingRight()),dp(contentLimit()));
                super.onMeasure(w,h);
            }
        };
        frame.setBackgroundColor(BG);contentInsets(frame,6,6);
        frame.addView(header,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER_HORIZONTAL));
        parent.addView(frame,parent.indexOfChild(scroll),new LinearLayout.LayoutParams(-1,-2));
    }
    void action(LinearLayout row,View child,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(TARGET),dp(TARGET));lp.setMarginStart(dp(gap));row.addView(child,lp);}

    void boundedAction(LinearLayout parent,View view,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(wide()?dp(300):-1,-2);lp.topMargin=dp(top);lp.gravity=parent.getGravity()&Gravity.HORIZONTAL_GRAVITY_MASK;parent.addView(view,lp);}
    int dp(float n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    LinearLayout column(){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView text(String value,float sp,int color,boolean bold){TextView t=new TextView(c);t.setText(value);t.setTextSize(sp);t.setTextColor(color);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));t.setIncludeFontPadding(false);return t;}
    TextView heading(String value,float sp){TextView t=text(value,sp,INK,true);t.setLetterSpacing(-.025f);return t;}
    TextView sectionTitle(String title){return accessibleHeading(title,20);}
    private TextView accessibleHeading(String title,float size){
        TextView text=heading(title,size);
        if(android.os.Build.VERSION.SDK_INT>=28)text.setAccessibilityHeading(true);
        return text;
    }
    TextView statusText(String message){
        TextView status=text(message,13,MUTED,false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        return status;
    }
    LinearLayout screenHeader(String title){
        LinearLayout header=row();
        TextView heading=accessibleHeading(title,25);
        heading.setMaxLines(2);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        pad(heading,0,SPACE_1,SPACE_2,SPACE_1);
        header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        return header;
    }
    GradientDrawable shape(int color,int radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    Drawable ripple(int color,int radius,int stroke){return new RippleDrawable(ColorStateList.valueOf(0x258fd14f),shape(color,radius,stroke),shape(Color.WHITE,radius,0));}
    void pad(View v,int l,int t,int r,int b){v.setPadding(dp(l),dp(t),dp(r),dp(b));}
    void gap(LinearLayout parent,int size){View v=new View(c);parent.addView(v,new LinearLayout.LayoutParams(1,dp(size)));}
    void add(LinearLayout parent,View v,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);parent.addView(v,lp);}
    void weight(LinearLayout row,View child,int margin){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(margin);row.addView(child,lp);}
    Button button(String value,boolean primary,Runnable click){
        Button b=new Button(c);b.setAllCaps(false);b.setText(value);b.setTextSize(14);b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{MUTED,primary?DARK:INK}));b.setBackground(ripple(primary?ACCENT:ELEVATED,CONTROL_RADIUS,0));b.setMinHeight(dp(TARGET));b.setMinimumHeight(dp(TARGET));b.setMinWidth(0);b.setMinimumWidth(0);pad(b,SPACE_3,10,SPACE_3,10);b.setOnClickListener(v->click.run());return b;
    }
    Button iconLabelButton(String label,int resource,boolean primary,Runnable click){
        Button button=button(label,primary,click);
        Drawable icon=c.getDrawable(resource).mutate();
        icon.setBounds(0,0,dp(18),dp(18));
        icon.setTintList(button.getTextColors());
        button.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        button.setCompoundDrawablesRelative(icon,null,null,null);
        button.setCompoundDrawablePadding(dp(SPACE_2));
        return button;
    }
    void styleInput(EditText input){
        input.setMinimumHeight(dp(TARGET));
        input.setTextSize(14);
        input.setTextColor(INK);
        input.setHintTextColor(MUTED);
        input.setBackground(ripple(ELEVATED,CONTROL_RADIUS,CONTROL_BORDER));
        pad(input,SPACE_3,SPACE_2,SPACE_3,SPACE_2);
    }
    Button backAction(String label,Runnable click){
        Button button=button(tr(R.string.l10n_common_back),false,click);
        Drawable chevron=c.getDrawable(R.drawable.lucide_chevron_left).mutate();
        chevron.setTint(INK);
        chevron.setBounds(0,0,dp(18),dp(18));
        button.setCompoundDrawablesRelative(chevron,null,null,null);
        button.setCompoundDrawablePadding(dp(5));
        button.setContentDescription(label);
        return button;
    }
    Button plainBackAction(String label,Runnable click){
        Button button=backAction(label,click);
        button.setBackground(ripple(Color.TRANSPARENT,12,0));
        button.setMinimumWidth(dp(TARGET));
        pad(button,4,8,8,8);
        return button;
    }
    FrameLayout iconAction(String name,String label,boolean active,Runnable click){
        return iconAction(name,label,active,true,click);
    }
    FrameLayout plainIconAction(String name,String label,boolean active,Runnable click){
        return iconAction(name,label,active,false,click);
    }
    ImageButton playbackButton(int diameter,String idleLabel,Runnable click){
        ImageButton button=new ImageButton(c);
        int inset=diameter/4;
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(diameter),dp(diameter)));
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        pad(button,inset,inset,inset,inset);
        button.setBackground(ripple(ACCENT,diameter/2,0));
        playbackIcon(button,false,DARK);
        button.setContentDescription(idleLabel);
        button.setFocusable(true);
        button.setOnClickListener(v->click.run());
        return button;
    }
    private FrameLayout iconAction(String name,String label,boolean active,boolean outlined,Runnable click){
        FrameLayout button=new FrameLayout(c){
            @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
        };
        button.setBackground(outlined?ripple(active?SOFT:ELEVATED,12,LINE):ripple(Color.TRANSPARENT,24,0));
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(TARGET),dp(TARGET)));
        FrameLayout.LayoutParams glyph=new FrameLayout.LayoutParams(dp(23),dp(23),Gravity.CENTER);
        View icon=new Icon(c,name,active?ACCENT:INK);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        button.addView(icon,glyph);
        button.setContentDescription(label);
        button.setTooltipText(label);
        button.setFocusable(true);
        button.setOnClickListener(v->click.run());
        return button;
    }
    View icon(String name,int color,int size){Icon v=new Icon(c,name,color);v.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return v;}
    View tileIcon(String name,int tint,int size){FrameLayout wrap=new FrameLayout(c);wrap.setBackground(shape(SOFT,14,0));FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(dp(size-16),dp(size-16),Gravity.CENTER);wrap.addView(new Icon(c,name,tint),p);wrap.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));wrap.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return wrap;}
    View divider(){
        View divider=new View(c);
        divider.setBackgroundColor(LINE);
        divider.setMinimumHeight(dp(1));
        divider.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(1)));
        divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return divider;
    }
    LinearLayout panel(){
        LinearLayout panel=column();
        panel.setBackground(shape(SURFACE,PANEL_RADIUS,0));
        panel.setClipToOutline(true);
        return panel;
    }
    LinearLayout emptyState(String symbol,String title,String message){
        LinearLayout state=panel();
        state.setGravity(Gravity.CENTER_HORIZONTAL);
        pad(state,SPACE_4,SPACE_5,SPACE_4,SPACE_5);
        state.addView(tileIcon(symbol,ACCENT,TARGET));
        TextView label=sectionTitle(title);
        label.setGravity(Gravity.CENTER);
        add(state,label,SPACE_3);
        if(!message.isEmpty()){
            TextView detail=text(message,14,MUTED,false);
            detail.setGravity(Gravity.CENTER);
            add(state,detail,SPACE_2);
        }
        return state;
    }
    LinearLayout actionRow(String symbol,String title,String description,Runnable action){
        LinearLayout row=new LinearLayout(c){
            @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
        };
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(ripple(Color.TRANSPARENT,CONTROL_RADIUS,0));
        row.setMinimumHeight(dp(TARGET));
        pad(row,SPACE_3,SPACE_3,SPACE_3,SPACE_3);
        row.addView(icon(symbol,ACCENT,22));

        LinearLayout labels=column();
        pad(labels,SPACE_3,0,SPACE_2,0);
        labels.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        labels.addView(text(title,15,INK,true));
        if(!description.isEmpty())add(labels,text(description,13,MUTED,false),SPACE_1);
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(icon("chevron",MUTED,18));
        row.setContentDescription(description.isEmpty()?title:title+". "+description);
        row.setFocusable(true);
        row.setOnClickListener(v->action.run());
        return row;
    }
    TextView menuOption(String label,Runnable click){
        TextView option=new TextView(c){
            @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
        };
        option.setText(label);
        option.setTextSize(14);
        option.setTextColor(INK);
        option.setGravity(Gravity.CENTER_VERTICAL);
        option.setMinimumHeight(dp(TARGET));
        pad(option,SPACE_3,SPACE_2,SPACE_3,SPACE_2);
        option.setBackground(ripple(Color.TRANSPARENT,CONTROL_RADIUS,0));
        option.setFocusable(true);
        option.setOnClickListener(v->click.run());
        return option;
    }
    LinearLayout card(String title,String description,String icon,Runnable click){
        LinearLayout box=column();pad(box,12,12,12,12);box.setBackground(ripple(SURFACE,16,LINE));box.setMinimumHeight(dp(100));box.addView(tileIcon(icon,ACCENT,40));
        TextView label=heading(title,17);add(box,label,8);TextView sub=text(description,13,MUTED,false);sub.setLineSpacing(dp(2),1f);add(box,sub,6);
        box.setFocusable(true);box.setContentDescription(title+". "+description);box.setOnClickListener(v->click.run());return box;
    }
    LinearLayout nav(String active,Consumer<String> select){return nav(active,select,rail());}
    // Settings is a destination, not a hidden overflow-menu action.
    // Keep it reachable even from the embedded reader.
    LinearLayout nav(String active,Consumer<String> select,boolean side){
        LinearLayout bar=side?column():row();
        boolean labelled=side&&railWidth()>=148;
        if(side){
            bar.setBackgroundColor(SURFACE);
            pad(bar,4,6,4,4);
        }else{
            LayerDrawable surface=new LayerDrawable(new Drawable[]{new ColorDrawable(LINE),new ColorDrawable(SURFACE)});
            surface.setLayerInset(1,0,dp(1),0,0);
            bar.setBackground(surface);
            bar.setBaselineAligned(false);
            bar.setGravity(Gravity.TOP);
            pad(bar,4,4,4,4);
        }
        String[] labels={"Home","Library","Discover","Read","Settings"};
        String[] captions={tr(R.string.l10n_navigation_home),tr(R.string.l10n_navigation_library),tr(R.string.l10n_navigation_discover),tr(R.string.l10n_android_components_reading),side?tr(R.string.l10n_navigation_settings):tr(R.string.l10n_web_copy_settings_short)};
        String[] icons={"home","library","discover","book","settings"};
        if(labelled){LinearLayout brand=row();pad(brand,8,8,4,10);brand.addView(icon("brand",ACCENT,24));TextView word=heading("Lisbook",17);pad(word,8,0,0,0);brand.addView(word);bar.addView(brand,new LinearLayout.LayoutParams(-1,dp(48)));}
        for(int i=0;i<labels.length;i++){
            String label=labels[i];
            boolean settings=label.equals("Settings"),selected=label.equals(active);
            if(side&&settings){View spacer=new View(c);bar.addView(spacer,new LinearLayout.LayoutParams(1,0,1));}
            LinearLayout tab=new LinearLayout(c){
                @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
            };
            tab.setOrientation(labelled?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
            tab.setGravity(labelled?Gravity.CENTER_VERTICAL:side?Gravity.CENTER:Gravity.TOP|Gravity.CENTER_HORIZONTAL);
            pad(tab,labelled?8:1,side?3:5,1,side?3:6);
            tab.setMinimumHeight(dp(labelled?48:side?60:56));
            tab.setBackground(ripple(labelled&&selected?SOFT:Color.TRANSPARENT,14,0));

            FrameLayout holder=new FrameLayout(c);
            holder.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            if(selected&&!labelled)holder.setBackground(shape(SOFT,18,0));
            FrameLayout.LayoutParams glyph=new FrameLayout.LayoutParams(dp(23),dp(23),Gravity.CENTER);
            holder.addView(new Icon(c,icons[i],selected?ACCENT:MUTED),glyph);
            tab.addView(holder,new LinearLayout.LayoutParams(dp(labelled?30:side?48:44),dp(29)));

            TextView caption=text(captions[i],labelled?12:side?11:10.5f,selected?ACCENT:MUTED,selected);
            caption.setMaxLines(2);
            caption.setEllipsize(TextUtils.TruncateAt.END);
            caption.setGravity(labelled?Gravity.CENTER_VERTICAL:Gravity.CENTER);
            caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams captionLayout=labelled?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2);
            if(labelled)captionLayout.leftMargin=dp(5);
            else captionLayout.topMargin=dp(4);
            tab.addView(caption,captionLayout);

            tab.setContentDescription(captions[i]);
            tab.setSelected(selected);
            tab.setFocusable(true);
            tab.setOnClickListener(v->{
                if(settings){if(!selected)c.startActivity(new Intent(c,SettingsActivity.class));}
                else select.accept(label);
            });
            if(side){
                LinearLayout.LayoutParams placement=new LinearLayout.LayoutParams(-1,-2);
                placement.bottomMargin=dp(settings?0:4);
                bar.addView(tab,placement);
            }else bar.addView(tab,new LinearLayout.LayoutParams(0,-1,1));
        }
        return bar;
    }
    /** Lisbook-owned dropdown: no Spinner popup or platform AlertDialog. */
    final class Choice extends TextView {
        private final String title;private final String[] options;private int selected;private Runnable changed;
        Choice(String title,String[] options){super(c);this.title=title;this.options=options.clone();setTextSize(14);setTextColor(INK);setGravity(Gravity.CENTER_VERTICAL);setMinimumHeight(dp(TARGET));pad(this,SPACE_3,SPACE_2,SPACE_3,SPACE_2);setBackground(ripple(ELEVATED,CONTROL_RADIUS,CONTROL_BORDER));setFocusable(true);setMaxLines(2);setEllipsize(TextUtils.TruncateAt.END);refresh();setOnClickListener(v->new LisbookDialog.Builder(c).setTitle(title).setItems(this.options,(d,i)->{selected=i;refresh();if(changed!=null)changed.run();}).setNegativeButton(tr(R.string.l10n_common_close),null).show());}
        @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
        private void refresh(){setText(options[selected]+"  ▾");setContentDescription(title+" : "+options[selected]);}
        int getSelectedItemPosition(){return selected;}
        void onChange(Runnable action){changed=action;}
        @Override public void setEnabled(boolean enabled){super.setEnabled(enabled);setAlpha(enabled?1f:.5f);}
    }
    void systemInsets(View root){
        if(root==mountedBody&&outerShell!=null)root=outerShell;
        root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        root.requestApplyInsets();
    }
    static String clock(int ms){int s=Math.max(0,ms/1000);return String.format(Locale.ROOT,"%d:%02d",s/60,s%60);}
    // Actual dock width, after the navigation rail and system insets.
    static boolean expandedDockFor(int width,int height){return width>=600&&height>=400&&width>height-88;}
    final class MiniPlayer extends LinearLayout {
        final TextView title,subtitle,speedLabel,elapsed,total;
        final ProgressBar progress;final SeekBar seek;final ImageButton toggle;final ImageView art;
        final FrameLayout previous,next,back,forward,timer,queueButton;
        final LinearLayout secondary,seekRow,identity,transportRow;final Consumer<String> control;
        private final LinearLayout compactProgress;
        private final TextView compactTime;
        private int duration;private boolean dragging,ready,expanded,suppressed,active;
        private String artKey="",activeSource="",activeBook="",activeNumber="";
        private String queueSignature="";private int currentChapter=-1;
        private final java.util.ArrayList<org.json.JSONObject> chapters=new java.util.ArrayList<>();
        MiniPlayer(Consumer<String> action){
            super(c);control=action;setOrientation(VERTICAL);pad(this,SPACE_4,SPACE_1,SPACE_4,SPACE_2);setVisibility(GONE);
            LinearLayout panel=column();panel.setBackground(shape(ELEVATED,PANEL_RADIUS,0));pad(panel,SPACE_2,SPACE_2,SPACE_2,SPACE_1);addView(panel,new LinearLayout.LayoutParams(-1,-2));
            LinearLayout top=row();identity=row();transportRow=row();transportRow.setGravity(Gravity.CENTER);
            identity.setMinimumHeight(dp(48));
            identity.setBackground(ripple(Color.TRANSPARENT,10,0));
            identity.setFocusable(true);
            identity.setOnClickListener(v->openPlayer());
            identity.setAccessibilityDelegate(new View.AccessibilityDelegate(){
                @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                    super.onInitializeAccessibilityNodeInfo(host,info);
                    info.setClassName(Button.class.getName());
                }
            });
            FrameLayout cover=new FrameLayout(c);cover.setBackground(shape(SOFT,8,0));cover.setClipToOutline(true);cover.addView(new Icon(c,"audio",ACCENT),new FrameLayout.LayoutParams(dp(24),dp(24),Gravity.CENTER));
            art=new ImageView(c);art.setScaleType(ImageView.ScaleType.FIT_CENTER);cover.addView(art,new FrameLayout.LayoutParams(-1,-1));cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);identity.addView(cover,new LinearLayout.LayoutParams(dp(48),dp(48)));
            LinearLayout labels=column();pad(labels,10,0,5,0);labels.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            title=text(tr(R.string.l10n_android_components_playing),14,INK,true);title.setMaxLines(1);title.setEllipsize(TextUtils.TruncateAt.END);labels.addView(title);
            subtitle=text("",12,MUTED,false);subtitle.setMaxLines(2);subtitle.setEllipsize(TextUtils.TruncateAt.END);add(labels,subtitle,2);identity.addView(labels,new LinearLayout.LayoutParams(0,-2,1));top.addView(identity,new LinearLayout.LayoutParams(0,-2,1));
            previous=plainIconAction("previous",tr(R.string.l10n_web_copy_prev_chapter),false,()->openChapter(currentChapter-1));transportRow.addView(previous);
            back=transport("rewind","15",tr(R.string.l10n_web_copy_rewind),()->control.accept(AudioService.BACK));transportRow.addView(back);
            toggle=playbackButton(TARGET,tr(R.string.l10n_audio_play),()->control.accept(AudioService.TOGGLE));transportRow.addView(toggle);
            forward=transport("forward","30",tr(R.string.l10n_web_copy_forward),()->control.accept(AudioService.FORWARD));transportRow.addView(forward);
            next=plainIconAction("next",tr(R.string.l10n_web_copy_next_chapter),false,()->openChapter(currentChapter+1));transportRow.addView(next);
            secondary=row();speedLabel=text("1×",14,INK,true);speedLabel.setGravity(Gravity.CENTER);speedLabel.setBackground(ripple(Color.TRANSPARENT,24,0));speedLabel.setContentDescription(tr(R.string.l10n_android_components_speed_one));speedLabel.setFocusable(true);speedLabel.setOnClickListener(v->chooseSpeed());secondary.addView(speedLabel,new LinearLayout.LayoutParams(dp(56),dp(48)));
            timer=plainIconAction("moon",tr(R.string.l10n_android_components_timer),false,()->chooseTimer());secondary.addView(timer);
            queueButton=plainIconAction("list",tr(R.string.l10n_android_components_queue),false,()->openPlayer());secondary.addView(queueButton);secondary.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams transportLayout=new LinearLayout.LayoutParams(-2,-2);transportLayout.setMarginStart(dp(SPACE_1));top.addView(transportRow,transportLayout);
            LinearLayout.LayoutParams secondaryLayout=new LinearLayout.LayoutParams(-2,-2);secondaryLayout.setMarginStart(dp(SPACE_2));top.addView(secondary,secondaryLayout);
            panel.addView(top);
            compactProgress=row();
            progress=new ProgressBar(c,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(1000);progress.setProgressTintList(ColorStateList.valueOf(ACCENT));progress.setProgressBackgroundTintList(ColorStateList.valueOf(CONTROL_BORDER));progress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            compactProgress.addView(progress,new LinearLayout.LayoutParams(0,dp(3),1));
            compactTime=text("",11,MUTED,false);
            pad(compactTime,8,0,0,0);
            compactProgress.addView(compactTime,new LinearLayout.LayoutParams(-2,-2));
            add(panel,compactProgress,SPACE_1);
            seekRow=row();elapsed=text("0:00",11,MUTED,false);total=text("0:00",11,MUTED,false);seekRow.addView(elapsed);
            seek=new SeekBar(c);seek.setMax(1000);seek.setProgressTintList(ColorStateList.valueOf(ACCENT));seek.setProgressBackgroundTintList(ColorStateList.valueOf(CONTROL_BORDER));seek.setThumbTintList(ColorStateList.valueOf(ACCENT));seek.setContentDescription(tr(R.string.l10n_web_copy_playback_position));seekRow.addView(seek,new LinearLayout.LayoutParams(0,dp(TARGET),1));seekRow.addView(total);panel.addView(seekRow);
            seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){dragging=true;}public void onProgressChanged(SeekBar b,int p,boolean user){if(user)elapsed.setText(clock((int)(duration*(long)p/1000)));}public void onStopTrackingTouch(SeekBar b){dragging=false;if(ready)send(new Intent(c,AudioService.class).setAction(AudioService.SEEK).putExtra("position",(int)(duration*(long)b.getProgress()/1000)));}});
            applyExpanded(false);
        }
        private FrameLayout transport(String glyph,String number,String label,Runnable click){
            FrameLayout button=plainIconAction(glyph,label,false,click);
            TextView count=text(number,9,INK,true);count.setGravity(Gravity.CENTER);count.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            button.addView(count,new FrameLayout.LayoutParams(dp(18),dp(16),Gravity.CENTER));return button;
        }
        private void openPlayer(){c.startActivity(new Intent(c,PlayerActivity.class));}
        private void send(Intent intent){try{c.startService(intent);}catch(Exception e){Toast.makeText(c,tr(R.string.l10n_android_components_audio_unavailable),Toast.LENGTH_SHORT).show();}}
        private void chooseSpeed(){if(!ready)return;float[] values={.75f,1f,1.25f,1.5f,1.75f,2f};new LisbookDialog.Builder(c).setTitle(tr(R.string.l10n_web_copy_speed)).setItems(new String[]{"0.75×","1×","1.25×","1.5×","1.75×","2×"},(d,n)->send(new Intent(c,AudioService.class).setAction(AudioService.SPEED).putExtra("speed",values[n]))).setNegativeButton(tr(R.string.l10n_common_cancel),null).show();}
        private void chooseTimer(){if(!ready)return;int[] minutes={0,15,30,45,60};new LisbookDialog.Builder(c).setTitle(tr(R.string.l10n_android_components_timer)).setItems(new String[]{tr(R.string.l10n_android_components_disabled),"15 minutes","30 minutes","45 minutes","60 minutes"},(d,n)->send(new Intent(c,AudioService.class).setAction(AudioService.TIMER).putExtra("minutes",minutes[n]))).setNegativeButton(tr(R.string.l10n_common_cancel),null).show();}
        private void applyExpanded(boolean value){expanded=value;for(View v:new View[]{previous,back,forward,next,secondary,seekRow})v.setVisibility(value?VISIBLE:GONE);compactProgress.setVisibility(value?GONE:VISIBLE);}
        @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);post(()->{android.content.res.Configuration cfg=c.getResources().getConfiguration();boolean value=railFor(cfg.screenWidthDp,cfg.screenHeightDp)&&expandedDockFor(Math.round(getWidth()/c.getResources().getDisplayMetrics().density),cfg.screenHeightDp);if(value!=expanded)applyExpanded(value);});}
        private void enabled(View v,boolean on){v.setEnabled(on);v.setAlpha(on?1f:.35f);}
        private void updateQueue(String id,String source){
            String signature=id+"|"+source+"|"+activeNumber;if(signature.equals(queueSignature))return;queueSignature=signature;chapters.clear();currentChapter=-1;
            if(!DownloadStore.valid(id))return;DownloadStore store=new DownloadStore(c);
            java.util.List<LibriVox.Chapter> online=ChapterQueue.forBook(id);
            if(!online.isEmpty()){for(LibriVox.Chapter chapter:online)try{if(chapter.number.equals(activeNumber))currentChapter=chapters.size();chapters.add(chapter.json());}catch(org.json.JSONException ignored){}return;}
            for(org.json.JSONObject o:store.list())if(id.equals(o.optString("book"))&&DownloadStore.valid(o.optString("number"))){if(store.uri(id,o.optString("number")).toString().equals(source))currentChapter=chapters.size();chapters.add(o);}
        }
        private void openChapter(int i){if(i<0||i>=chapters.size()||!DownloadStore.valid(activeBook))return;org.json.JSONObject item=chapters.get(i);String number=item.optString("number");if(!DownloadStore.valid(number))return;if(ChapterQueue.find(activeBook,number)!=null){send(new Intent(c,AudioService.class).setAction(AudioService.CHAPTER).putExtra("book_id",activeBook).putExtra("chapter_number",number));return;}DownloadStore store=new DownloadStore(c);if(!store.saved(activeBook,number))return;send(new Intent(c,AudioService.class).setAction(AudioService.OPEN).setData(store.uri(activeBook,number)).putExtra("title",item.optString("bookTitle")+" · "+item.optString("title")).putExtra("book_id",activeBook).putExtra("cover_url",item.optString("cover")));}
        void suppress(boolean value){suppressed=value;setVisibility(active&&!suppressed?VISIBLE:GONE);}
        void update(Intent i){
            String state=i.getStringExtra("state");boolean stopped=state==null||state.equals("Stopped");active=!stopped;setVisibility(active&&!suppressed?VISIBLE:GONE);
            String name=i.getStringExtra("title");
            String nowPlaying=name==null?"Lisbook":name;
            String[] parts=nowPlaying.split(" · ",2);
            title.setText(parts[0]);
            subtitle.setText(parts.length>1?parts[1]:"");
            subtitle.setVisibility(parts.length>1?VISIBLE:GONE);
            String openLabel=tr(R.string.l10n_android_components_open_audio,"title",nowPlaying);
            if(!TextUtils.equals(identity.getContentDescription(),openLabel))identity.setContentDescription(openLabel);
            int pos=i.getIntExtra("position",0);duration=i.getIntExtra("duration",0);ready=!stopped&&duration>0;
            String elapsedTime=clock(pos),totalTime=clock(duration);
            if(ready){
                compactTime.setText(elapsedTime+" / "+totalTime);
                compactTime.setContentDescription(tr(R.string.l10n_android_components_elapsed_duration,"elapsed",elapsedTime,"total",totalTime));
            }else{
                compactTime.setText("Loading".equals(state)?tr(R.string.l10n_common_loading):"");
                compactTime.setContentDescription(null);
            }
            activeBook=i.getStringExtra("book_id");if(activeBook==null)activeBook="";activeNumber=i.getStringExtra("chapter_number");if(activeNumber==null)activeNumber="";activeSource=i.getStringExtra("source");if(activeSource==null)activeSource="";
            String url=i.getStringExtra("cover_url");
            boolean stream=activeSource.startsWith("https:");
            String key=stopped?"":activeBook+"|"+url+"|"+stream;
            if(!key.equals(artKey)){
                artKey=key;
                CoverArt.bindPlayback(c,art,stopped?"":activeBook,url,stream);
            }
            updateQueue(activeBook,activeSource);
            enabled(previous,ready&&currentChapter>0);enabled(next,ready&&currentChapter>=0&&currentChapter+1<chapters.size());for(View v:new View[]{back,forward,toggle,speedLabel,timer,seek})enabled(v,ready);
            int percent=duration>0?(int)Math.min(1000,1000L*pos/duration):0;progress.setProgress(percent);if(!dragging){seek.setProgress(percent);elapsed.setText(elapsedTime);}total.setText(totalTime);
            boolean playing="Playing".equals(state);playbackIcon(toggle,playing,DARK);toggle.setContentDescription(playing?tr(R.string.l10n_audio_pause):tr(R.string.l10n_audio_play));
            String speed=new java.text.DecimalFormat("0.##").format(i.getFloatExtra("speed",1f))+"×";speedLabel.setText(speed);speedLabel.setContentDescription(tr(R.string.l10n_android_components_speed_value,"speed",speed));long remain=i.getLongExtra("sleep_remaining",0);timer.setContentDescription(remain>0?tr(R.string.l10n_android_components_timer_remaining,"minutes",(remain+59999)/60000):tr(R.string.l10n_android_components_timer));timer.setBackground(ripple(remain>0?SOFT:Color.TRANSPARENT,24,0));
        }
    }
    static android.graphics.drawable.Drawable lucide(Context c,String name,int color){String resource;switch(name){case "brand": resource="lisbook_brand_symbol";break;case "home": resource="lucide_house";break;case "library": resource="lucide_library_big";break;case "audio": resource="lucide_headphones";break;case "book": resource="lucide_book_open";break;case "discover": resource="lucide_compass";break;case "folder": resource="lucide_folder";break;case "pdf": resource="lucide_file_text";break;case "play": resource="lucide_play";break;case "pause": resource="lucide_pause";break;case "download": resource="lucide_download";break;case "heart": resource="lucide_heart";break;case "search": resource="lucide_search";break;case "settings": resource="lucide_settings";break;case "more": resource="lucide_ellipsis_vertical";break;case "previous": resource="lucide_skip_back";break;case "next": resource="lucide_skip_forward";break;case "rewind": resource="lucide_rotate_ccw";break;case "forward": resource="lucide_rotate_cw";break;case "close": resource="lucide_x";break;case "chevron": resource="lucide_chevron_right";break;default:return null;}int id=c.getResources().getIdentifier(resource,"drawable",c.getPackageName());if(id==0)return null;android.graphics.drawable.Drawable d=c.getDrawable(id).mutate();d.setTint(color);return d;}
    static void playbackIcon(ImageView image,boolean playing,int color){image.setImageDrawable(lucide(image.getContext(),playing?"pause":"play",color));}
    private static final class Icon extends View{
        final String name;final android.graphics.drawable.Drawable shared;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(Context c,String name,int color){super(c);this.name=name;shared=lucide(c,name,color);p.setColor(color);p.setStrokeWidth(1.8f);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
        void line(Canvas c,float x,float y,float x2,float y2){c.drawLine(x,y,x2,y2,p);}
        void path(Canvas c,float... a){Path q=new Path();q.moveTo(a[0],a[1]);for(int i=2;i<a.length;i+=2)q.lineTo(a[i],a[i+1]);c.drawPath(q,p);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);if(shared!=null){int size=Math.min(getWidth(),getHeight());shared.setBounds((getWidth()-size)/2,(getHeight()-size)/2,(getWidth()+size)/2,(getHeight()+size)/2);shared.draw(c);return;}c.save();float s=Math.min(getWidth(),getHeight())/24f;c.translate((getWidth()-24*s)/2,(getHeight()-24*s)/2);c.scale(s,s);
            switch(name){
                case "brand":break; // shared brand VectorDrawable
                case "home":path(c,3,11,12,3,21,11,21,21,15,21,15,14,9,14,9,21,3,21,3,11);break;
                case "library":c.drawRoundRect(3,4,8,21,1,1,p);c.drawRoundRect(10,3,15,21,1,1,p);path(c,17,5,20,4,23,20,19,21,17,5);break;
                case "audio":c.drawArc(3,3,21,21,180,180,false,p);c.drawRoundRect(3,11,7,20,2,2,p);c.drawRoundRect(17,11,21,20,2,2,p);break;
                case "book":path(c,12,6,8,4,3,4,3,20,8,20,12,22,16,20,21,20,21,4,16,4,12,6,12,22);break;
                case "discover":c.drawCircle(12,12,9,p);path(c,16,8,13,13,8,16,11,11,16,8);break;
                case "folder":path(c,3,7,10,7,12,10,21,10,21,20,3,20,3,7);break;
                case "video":c.drawRoundRect(3,5,21,19,3,3,p);path(c,10,9,15,12,10,15,10,9);break;
                case "pdf":path(c,6,3,15,3,20,8,20,21,6,21,6,3,15,3,15,8,20,8);line(c,9,12,17,12);line(c,9,16,17,16);break;
                case "play":path(c,8,4,20,12,8,20,8,4);break;
                case "stop":c.drawRoundRect(5,5,19,19,2,2,p);break;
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
                case "volume":path(c,3,9,7,9,12,5,12,19,7,15,3,15,3,9);c.drawArc(11,6,23,18,-55,110,false,p);c.drawArc(12,9,18,15,-55,110,false,p);break;
                case "volume-x":path(c,3,9,7,9,12,5,12,19,7,15,3,15,3,9);line(c,16,9,21,15);line(c,21,9,16,15);break;
                case "repeat":path(c,3,10,3,6,20,6,17,3);path(c,20,6,17,9);path(c,21,14,21,18,4,18,7,15);path(c,4,18,7,21);break;
                case "captions":c.drawRoundRect(2,5,22,19,2,2,p);line(c,6,11,10,11);line(c,14,11,18,11);line(c,6,15,12,15);line(c,16,15,18,15);break;
                case "maximize":path(c,3,8,3,3,8,3);path(c,16,3,21,3,21,8);path(c,21,16,21,21,16,21);path(c,8,21,3,21,3,16);break;
                case "minimize":path(c,3,8,8,8,8,3);path(c,16,3,16,8,21,8);path(c,21,16,16,16,16,21);path(c,8,21,8,16,3,16);break;
                case "external":path(c,14,3,21,3,21,10);line(c,21,3,11,13);path(c,11,5,4,5,4,20,19,20,19,13);break;
                case "close":line(c,6,6,18,18);line(c,18,6,6,18);break;
                case "down":path(c,5,9,12,16,19,9);break;
                case "chevron":path(c,9,6,15,12,9,18);break;
                default:c.drawCircle(12,12,7,p);break;
            }c.restore();
        }
    }
}
