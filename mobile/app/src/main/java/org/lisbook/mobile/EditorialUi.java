package org.lisbook.mobile;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.text.TextUtils;
import java.util.*;

/** Responsive translation of the approved Lisbook visual concepts, with live content only. */
final class EditorialUi {
    final Context c;final MobileUi ui;
    EditorialUi(Context c,MobileUi ui){this.c=c;this.ui=ui;}
    GradientDrawable gradient(){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TR_BL,new int[]{0xff24461b,MobileUi.SOFT,MobileUi.BG});g.setCornerRadius(ui.dp(MobileUi.PANEL_RADIUS));return g;}
    LinearLayout brand(){LinearLayout bar=ui.row();bar.addView(ui.icon("brand",MobileUi.ACCENT,30));TextView logo=ui.heading("lisbook.",25);ui.pad(logo,8,0,0,0);bar.addView(logo,new LinearLayout.LayoutParams(0,-2,1));return bar;}
    TextView label(String text,int sp){TextView t=ui.heading(text,sp);t.setMaxLines(2);t.setEllipsize(TextUtils.TruncateAt.END);return t;}
    FrameLayout cover(String title,String kind,String bookId,String url,boolean network){
        FrameLayout box=new FrameLayout(c);box.setBackground(ui.shape(MobileUi.SOFT,MobileUi.CONTROL_RADIUS,0));box.setClipToOutline(true);
        // A neutral typographic fallback is visible only when provider artwork is unavailable.
        LinearLayout fallback=ui.column();fallback.setGravity(Gravity.CENTER);ui.pad(fallback,8,8,8,8);fallback.addView(ui.icon(kind.equals("audio")?"audio":kind.equals("pdf")?"pdf":"book",MobileUi.ACCENT,26));TextView word=label(title,13);word.setGravity(Gravity.CENTER);ui.add(fallback,word,8);box.addView(fallback,new FrameLayout.LayoutParams(-1,-1));
        if(DownloadStore.valid(bookId)){ImageView image=new ImageView(c);image.setScaleType(ImageView.ScaleType.FIT_CENTER);box.addView(image,new FrameLayout.LayoutParams(-1,-1));CoverArt.bind(c,image,bookId,url==null?"":url,network);}
        box.setContentDescription(title+" — couverture");return box;
    }
    FrameLayout documentCover(String title,String kind,String item,String key,boolean network){FrameLayout box=cover(title,kind,"","",false);ImageView image=new ImageView(c);image.setScaleType(ImageView.ScaleType.FIT_CENTER);box.addView(image,new FrameLayout.LayoutParams(-1,-1));EbookArt.bind(c,image,item,key,network);return box;}
    LinearLayout shortcut(String icon,String caption,Runnable click){
        LinearLayout item=new LinearLayout(c){
            @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
        };
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        ui.pad(item,MobileUi.SPACE_1,MobileUi.SPACE_3,MobileUi.SPACE_1,MobileUi.SPACE_3);
        item.setMinimumHeight(ui.dp(72));
        item.setBackground(ui.ripple(Color.TRANSPARENT,MobileUi.CONTROL_RADIUS,0));
        item.addView(ui.icon(icon,MobileUi.ACCENT,24));
        TextView text=ui.text(caption,12,MobileUi.INK,true);
        text.setGravity(Gravity.CENTER);
        text.setMaxLines(2);
        text.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        ui.add(item,text,MobileUi.SPACE_1);
        item.setFocusable(true);
        item.setContentDescription(caption);
        item.setOnClickListener(v->click.run());
        return item;
    }
    void progress(LinearLayout target,int percent){if(percent<0)return;LinearLayout line=ui.row();ProgressBar bar=new ProgressBar(c,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress(Math.min(100,percent));bar.setProgressTintList(android.content.res.ColorStateList.valueOf(MobileUi.ACCENT));bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(MobileUi.LINE));line.addView(bar,new LinearLayout.LayoutParams(0,ui.dp(5),1));TextView value=ui.text(percent+"%",10,MobileUi.MUTED,false);ui.pad(value,5,0,0,0);line.addView(value);ui.add(target,line,6);}
    int percent(String uri){android.content.SharedPreferences p=c.getSharedPreferences("audio-progress",Context.MODE_PRIVATE);int pos=p.getInt(uri,0),dur=p.getInt("duration:"+uri,0);return dur>0?(int)Math.min(100,100L*pos/dur):-1;}
    void menu(View anchor,String[] names,java.util.function.IntConsumer action){LisbookDialog.menu(c,anchor,names,action);}
}
