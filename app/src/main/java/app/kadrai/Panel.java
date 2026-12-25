// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.app.*;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;

abstract class Panel extends BaseActivity {
    final ExecutorService io=Executors.newSingleThreadExecutor();
    Config c;
    LinearLayout page;
    ScrollView scroll;
    int dp(int x) { return Math.round(x*getResources().getDisplayMetrics().density); }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        c=new Config(this);
        scroll=new ScrollView(this);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                         i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        page=column();
        scroll.addView(page);
        scroll.addOnLayoutChangeListener((v,l,t,r,bt,ol,ot,or,ob)->{
            int pad=Math.max(dp(16),(r-l-dp(640))/2);
            page.setPadding(pad,dp(14),pad,dp(36));
        });
        setContentView(scroll);
    }
    @Override protected void onDestroy() { io.shutdownNow(); super.onDestroy(); }
    void title(String name) {
        page.removeAllViews();
        heading(page,name,v->finish());
    }
    LinearLayout column() {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    <T extends View> T add(LinearLayout parent,T child,int margin) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(margin);
        parent.addView(child,lp);
        return child;
    }
    LinearLayout card(String name) {
        LinearLayout box=add(page,column(),14);
        box.setPadding(dp(16),dp(10),dp(16),dp(18));
        box.setBackground(surface(WHITE,20,LINE));
        TextView h=text(box,name,18,INK);h.setTypeface(Typeface.DEFAULT_BOLD);h.setAccessibilityHeading(true);
        return box;
    }
    TextView text(LinearLayout box,String s,int size,int color) {
        TextView t=add(box,new TextView(this),8);
        t.setText(s); t.setTextSize(size); t.setTextColor(color); t.setLineSpacing(dp(2),1);
        return t;
    }
    TextView hint(LinearLayout box,String s) { return text(box,s,14,GREY); }
    Button button(String name,View.OnClickListener click) { return button(page,name,click); }
    Button button(LinearLayout box,String name,View.OnClickListener click) {
        Button b=add(box,new Button(this),8);
        styleButton(b);
        b.setText(name); b.setAllCaps(false); b.setTextColor(GREEN); b.setOnClickListener(click);
        b.setMinimumHeight(dp(48));
        if(name.startsWith(Words.save())||name.equals(Words.apply())||name.startsWith(Words.send())||name.startsWith(Words.signIn())||name.startsWith(Words.create())||name.equals(Words.showCode()))primaryButton(b);
        else if(name.startsWith(Words.delete())||name.startsWith(Words.disable())){b.setTextColor(ALERT);b.setBackground(touch(WHITE,14,LINE));}
        return b;
    }
    EditText field(LinearLayout box,String name,String value,boolean lines) {
        TextView caption=hint(box,name);
        EditText e=add(box,new EditText(this),6);input(e,caption);
        e.setSingleLine(!lines); e.setText(value); e.setTextSize(16);
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        if (lines) e.setMinLines(2);
        return e;
    }
    Spinner choice(LinearLayout box,String[] values,int index) {
        Spinner spin=add(box,new ChoiceSheet.Field(this),6);
        ArrayAdapter<String> a=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,values){
            @Override public View getView(int i,View old,ViewGroup parent){
                TextView v=(TextView)super.getView(i,old,parent);v.setSingleLine(false);v.setTextColor(INK);v.setTextSize(16);
                v.setPadding(dp(8),dp(10),dp(4),dp(10));return v;
            }
        };
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spin.setAdapter(a);
        spin.setSelection(Math.max(0,index));
        spin.setMinimumHeight(dp(48));
        return spin;
    }
    Switch toggle(LinearLayout box,String label,boolean checked) {
        Switch s=add(box,new Switch(this),8);
        s.setMinimumHeight(dp(48));s.setTextColor(INK);s.setTextSize(16);s.setSwitchPadding(dp(12)); s.setText(label); s.setChecked(checked);
        return s;
    }
    void toast(String msg) { Toast.makeText(this,msg,Toast.LENGTH_LONG).show(); }
    void confirm(String msg,Runnable yes) {
        new ActionPanel.Builder(this).setMessage(msg).setNegativeButton(Words.cancel(),null)
            .setPositiveButton(Words.confirm(),(d,w)->{if (idle()) yes.run();}).show();
    }
    ActionPanel form(String name,LinearLayout content,java.util.function.BooleanSupplier save) {
        return form(name,content,save,true);
    }
    ActionPanel form(String name,LinearLayout content,java.util.function.BooleanSupplier save,boolean requireIdle) {
        content.setPadding(dp(22),dp(10),dp(22),dp(16));
        ScrollView parent=new ScrollView(this);
        parent.addView(content);
        ActionPanel d=new ActionPanel.Builder(this).setTitle(name).setView(parent)
                .setPositiveButton(Words.save(),null).setNegativeButton(Words.cancel(),null).show();
        d.getButton(-1).setOnClickListener(v->{ if ((!requireIdle||idle()) && save.getAsBoolean()) d.dismiss(); });
        return d;
    }
    void post(Runnable action) { runOnUiThread(()->{if (!isFinishing() && !isDestroyed()) action.run();}); }
}
