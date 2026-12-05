package org.lisbook.mobile;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.*;

/** App-owned modal surfaces. System file pickers and permission dialogs remain OS-owned. */
final class LisbookDialog {
    static final class Builder {
        private final Context context;private String title="",message="",positive="",negative="";private String[] items;private View custom;
        private DialogInterface.OnClickListener itemAction,yes,no;
        Builder(Context c){context=c;}
        Builder setTitle(CharSequence s){title=s==null?"":s.toString();return this;}
        Builder setMessage(CharSequence s){message=s==null?"":s.toString();return this;}
        Builder setView(View v){custom=v;return this;}
        Builder setItems(CharSequence[] list,DialogInterface.OnClickListener action){items=new String[list.length];for(int i=0;i<list.length;i++)items[i]=String.valueOf(list[i]);itemAction=action;return this;}
        Builder setPositiveButton(CharSequence label,DialogInterface.OnClickListener action){positive=String.valueOf(label);yes=action;return this;}
        Builder setNegativeButton(CharSequence label,DialogInterface.OnClickListener action){negative=String.valueOf(label);no=action;return this;}
        Dialog show(){
            MobileUi ui=new MobileUi(context);Dialog dialog=new Dialog(context);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            LinearLayout surface=ui.column();surface.setBackground(ui.shape(MobileUi.SURFACE,22,MobileUi.LINE));ui.pad(surface,20,16,20,16);
            LinearLayout header=ui.row();TextView heading=ui.heading(title,20);heading.setMaxLines(3);header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));FrameLayout close=ui.iconAction("close","Fermer",false,dialog::dismiss);ui.action(header,close,6);surface.addView(header);
            ScrollView scroll=new ScrollView(context);scroll.setFillViewport(false);LinearLayout body=ui.column();scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
            if(!message.isEmpty())ui.add(body,ui.text(message,14,MobileUi.MUTED,false),8);
            if(custom!=null){if(custom instanceof EditText){EditText input=(EditText)custom;input.setTextColor(MobileUi.INK);input.setHintTextColor(MobileUi.MUTED);input.setBackground(ui.shape(MobileUi.ELEVATED,12,MobileUi.LINE));ui.pad(input,12,10,12,10);}ui.add(body,custom,12);}
            if(items!=null)for(int i=0;i<items.length;i++){final int index=i;TextView item=ui.text(items[i],15,MobileUi.INK,false);item.setGravity(Gravity.CENTER_VERTICAL);item.setMinimumHeight(ui.dp(52));ui.pad(item,12,10,12,10);item.setBackground(ui.ripple(MobileUi.SURFACE,10,0));item.setFocusable(true);item.setOnClickListener(v->{dialog.dismiss();if(itemAction!=null)itemAction.onClick(dialog,index);});ui.add(body,item,4);}
            int height=context.getResources().getConfiguration().screenHeightDp;surface.addView(scroll,new LinearLayout.LayoutParams(-1,items!=null&&items.length>5?ui.dp(Math.max(120,Math.min(420,height-200))):-2));
            if(!positive.isEmpty()||!negative.isEmpty()){LinearLayout actions=ui.row();if(!negative.isEmpty())ui.weight(actions,ui.button(negative,false,()->{dialog.dismiss();if(no!=null)no.onClick(dialog,DialogInterface.BUTTON_NEGATIVE);}),0);if(!positive.isEmpty())ui.weight(actions,ui.button(positive,true,()->{dialog.dismiss();if(yes!=null)yes.onClick(dialog,DialogInterface.BUTTON_POSITIVE);}),actions.getChildCount()>0?8:0);ui.add(surface,actions,16);}
            dialog.setContentView(surface);dialog.setCanceledOnTouchOutside(true);dialog.show();Window window=dialog.getWindow();if(window!=null){window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);window.setDimAmount(.55f);int width=context.getResources().getConfiguration().screenWidthDp;window.setLayout(ui.dp(Math.min(480,Math.max(260,width-32))),-2);window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}
            return dialog;
        }
    }
    static void menu(Context c,View anchor,String[] names,java.util.function.IntConsumer action){
        MobileUi ui=new MobileUi(c);LinearLayout surface=ui.column();surface.setBackground(ui.shape(MobileUi.SURFACE,16,MobileUi.LINE));ui.pad(surface,6,6,6,6);int width=ui.dp(Math.min(280,Math.max(180,c.getResources().getConfiguration().screenWidthDp-32)));
        PopupWindow popup=new PopupWindow(surface,width,-2,true);popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));popup.setOutsideTouchable(true);popup.setElevation(ui.dp(12));
        for(int i=0;i<names.length;i++){final int index=i;TextView label=ui.text(names[i],14,MobileUi.INK,false);label.setGravity(Gravity.CENTER_VERTICAL);label.setMinimumHeight(ui.dp(48));ui.pad(label,12,8,12,8);label.setBackground(ui.ripple(MobileUi.SURFACE,10,0));label.setFocusable(true);label.setOnClickListener(v->{popup.dismiss();action.accept(index);});surface.addView(label,new LinearLayout.LayoutParams(-1,-2));}
        popup.showAsDropDown(anchor,0,ui.dp(6),Gravity.END);
    }
}
