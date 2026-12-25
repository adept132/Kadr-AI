// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.*;

/** Common form and confirmation surface. Validation can replace the default action. */
final class ActionPanel extends Dialog {
    private final BaseActivity host;
    private final Button[] buttons=new Button[3];
    private ActionPanel(BaseActivity a){
        super(a);host=a;requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w=getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setDimAmount(.48f);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        setCanceledOnTouchOutside(true);
    }
    Button getButton(int which){return buttons[-which-1];}
    @Override public void show(){
        super.show();
        Window w=getWindow();
        w.setGravity(host.getResources().getConfiguration().screenWidthDp<600?Gravity.BOTTOM:Gravity.CENTER);
        w.setLayout(Math.min(host.units(560),host.getResources().getDisplayMetrics().widthPixels-host.units(20)),-2);
        WindowManager.LayoutParams attrs=w.getAttributes();
        attrs.y=w.getAttributes().gravity==Gravity.BOTTOM?host.units(10):0;w.setAttributes(attrs);
    }
    static final class Builder {
        private final BaseActivity a;
        private final ActionPanel dialog;
        private CharSequence title,message;
        private View view;
        Builder(BaseActivity owner){a=owner;dialog=new ActionPanel(a);}
        Builder setTitle(CharSequence t){title=t;return this;}
        Builder setMessage(CharSequence m){message=m;return this;}
        Builder setView(View v){view=v;return this;}
        Builder setPositiveButton(String name,DialogInterface.OnClickListener fn){return button(BUTTON_POSITIVE,name,fn);}
        Builder setNegativeButton(String name,DialogInterface.OnClickListener fn){return button(BUTTON_NEGATIVE,name,fn);}
        Builder setNeutralButton(String name,DialogInterface.OnClickListener fn){return button(BUTTON_NEUTRAL,name,fn);}
        private Builder button(int which,String label,DialogInterface.OnClickListener task){
            Button b=new Button(a);a.styleButton(b);b.setText(label);
            if(which==BUTTON_POSITIVE){
                if(label.startsWith(Words.delete())){
                    b.setBackground(a.touch(a.ALERT,14,0));b.setTextColor(a.WHITE);
                }else a.primaryButton(b);
            }
            b.setOnClickListener(v->{if(task!=null)task.onClick(dialog,which);dialog.dismiss();});
            dialog.buttons[-which-1]=b;return this;
        }
        ActionPanel create(){
            LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);
            int p=a.units(16),gap=a.units(8);
            body.setPadding(p,p,p,p);body.setBackground(a.surface(a.WHITE,22,a.LINE));
            if(title!=null){
                TextView head=new TextView(a);head.setText(title);head.setTextSize(20);head.setTextColor(a.INK);
                head.setTypeface(Typeface.DEFAULT_BOLD);head.setAccessibilityHeading(true);head.setPadding(0,0,0,gap);
                body.addView(head,-1,-2);dialog.setTitle(title);
            }
            if(message!=null){
                ScrollView sc=new ScrollView(a);TextView text=new TextView(a);
                text.setText(message);text.setTextSize(16);text.setTextColor(a.INK);text.setTextIsSelectable(true);
                text.setPadding(0,gap,0,gap);sc.addView(text,-1,-2);view=sc;
            }
            if(view!=null)body.addView(view,new LinearLayout.LayoutParams(-1,-2,1));
            LinearLayout actions=new LinearLayout(a);
            boolean stack=a.enlarged()||dialog.buttons[2]!=null&&dialog.buttons[0]!=null;
            actions.setOrientation(stack?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
            actions.setGravity(Gravity.TOP);actions.setBaselineAligned(false);
            for(int which:new int[]{BUTTON_NEGATIVE,BUTTON_NEUTRAL,BUTTON_POSITIVE}){
                Button b=dialog.getButton(which);if(b==null)continue;
                LinearLayout.LayoutParams lp=stack?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1);
                lp.topMargin=gap;if(!stack&&actions.getChildCount()>0)lp.leftMargin=gap;
                actions.addView(b,lp);
            }
            body.addView(actions,-1,-2);
            dialog.setContentView(body);return dialog;
        }
        ActionPanel show(){create();dialog.show();return dialog;}
    }
}
