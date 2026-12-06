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
            LinearLayout surface=ui.panel();ui.pad(surface,20,MobileUi.SPACE_4,20,MobileUi.SPACE_4);
            LinearLayout header=ui.row();TextView heading=ui.sectionTitle(title);heading.setMaxLines(3);header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));FrameLayout close=ui.plainIconAction("close","Fermer",false,dialog::dismiss);ui.action(header,close,MobileUi.SPACE_2);surface.addView(header);
            ScrollView scroll=new ScrollView(context);scroll.setFillViewport(false);LinearLayout body=ui.column();scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
            if(!message.isEmpty())ui.add(body,ui.text(message,14,MobileUi.MUTED,false),8);
            if(custom!=null){if(custom instanceof EditText)ui.styleInput((EditText)custom);ui.add(body,custom,MobileUi.SPACE_3);}
            if(items!=null)for(int i=0;i<items.length;i++){
                final int index=i;
                if(i>0)body.addView(ui.divider());
                ui.add(body,ui.menuOption(items[i],()->{dialog.dismiss();if(itemAction!=null)itemAction.onClick(dialog,index);}),0);
            }
            int height=context.getResources().getConfiguration().screenHeightDp;surface.addView(scroll,new LinearLayout.LayoutParams(-1,items!=null&&items.length>5?ui.dp(Math.max(120,Math.min(420,height-200))):-2));
            if(!positive.isEmpty()||!negative.isEmpty()){LinearLayout actions=ui.row();if(!negative.isEmpty())ui.weight(actions,ui.button(negative,false,()->{dialog.dismiss();if(no!=null)no.onClick(dialog,DialogInterface.BUTTON_NEGATIVE);}),0);if(!positive.isEmpty())ui.weight(actions,ui.button(positive,true,()->{dialog.dismiss();if(yes!=null)yes.onClick(dialog,DialogInterface.BUTTON_POSITIVE);}),actions.getChildCount()>0?8:0);ui.add(surface,actions,16);}
            dialog.setContentView(surface);dialog.setCanceledOnTouchOutside(true);dialog.show();Window window=dialog.getWindow();if(window!=null){window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);window.setDimAmount(.55f);int width=context.getResources().getConfiguration().screenWidthDp;window.setLayout(ui.dp(Math.min(480,Math.max(1,width-2*MobileUi.SPACE_4))),-2);window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}
            return dialog;
        }
    }
    static void menu(Context c,View anchor,String[] names,java.util.function.IntConsumer action){
        MobileUi ui=new MobileUi(c);LinearLayout surface=ui.panel();ui.pad(surface,MobileUi.SPACE_1,MobileUi.SPACE_1,MobileUi.SPACE_1,MobileUi.SPACE_1);int width=ui.dp(Math.min(280,Math.max(1,c.getResources().getConfiguration().screenWidthDp-2*MobileUi.SPACE_4)));
        PopupWindow popup=new PopupWindow(surface,width,-2,true);popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));popup.setOutsideTouchable(true);popup.setElevation(ui.dp(12));
        for(int i=0;i<names.length;i++){
            final int index=i;
            ui.add(surface,ui.menuOption(names[i],()->{popup.dismiss();action.accept(index);}),0);
        }
        popup.showAsDropDown(anchor,0,ui.dp(6),Gravity.END);
    }
}
