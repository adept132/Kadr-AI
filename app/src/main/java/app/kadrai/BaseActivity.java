// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.widget.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.content.res.ColorStateList;

abstract class BaseActivity extends Activity {
    int INK=0xff142e37, GREEN=0xff006a5c, GREY=0xff506473, WHITE=0xffffffff, SOFT=0xfff1f5f7, TINT=0xffdef5ed, LINE=0xffd9e3e7, ALERT=0xffa52e1d;
    private int style;
    private boolean english;
    boolean dark;
    private int style(Context context) {
        Config c=new Config(context);
        return c.number("theme",0)*1000+c.number("scale",100);
    }
    @Override protected void attachBaseContext(Context base) {
        style=style(base);
        Configuration conf=new Configuration(base.getResources().getConfiguration());
        english=Words.isEnglish();
        conf.setLocale(new java.util.Locale(Words.language()));
        conf.fontScale*= (style%1000)/100f;
        super.attachBaseContext(base.createConfigurationContext(conf));
    }
    @Override protected void onCreate(Bundle b) {
        dark=style/1000==2 || (style/1000==0 &&
            (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES);
        if (dark) {
            if(!(this instanceof FullAnswerActivity))setTheme(R.style.KadrDark);
            INK=0xffe7f4f3; GREEN=0xff72e7c5; GREY=0xffaabfc9; WHITE=0xff1b272e; SOFT=0xff10191e; TINT=0xff203e3c; LINE=0xff364950; ALERT=0xffffad9e;
        }
        super.onCreate(b);
    }
    @Override protected void onResume() {
        super.onResume();
        if (english!=Words.isEnglish() || style!=style(this)) recreate();
    }
    boolean idle() {
        if (!WatchService.running) return true;
        Toast.makeText(this,Words.stopMonitoringFirst(),Toast.LENGTH_SHORT).show();
        return false;
    }

    final int units(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    final boolean enlarged(){return getResources().getConfiguration().fontScale>1.25f;}
    final GradientDrawable surface(int fill,int radius,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(units(radius));
        if(stroke!=0)d.setStroke(Math.max(1,units(1)),stroke);
        return d;
    }
    final Drawable touch(int fill,int radius,int stroke){
        return new RippleDrawable(ColorStateList.valueOf(dark?0x4072e7c5:0x35006a5c),surface(fill,radius,stroke),surface(0xffffffff,radius,0));
    }
    final Drawable icon(String id,int color,int size){return drawing(id,color,units(size));}
    static Drawable drawing(String id,int color,int pixels){
        final int[][] paths=Glyphs.get(id);
        Drawable d=new Drawable(){
            final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
            {pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(1.85f);pen.setStrokeJoin(Paint.Join.ROUND);pen.setStrokeCap(Paint.Cap.ROUND);pen.setColor(color);}
            @Override public void draw(Canvas c){
                Rect box=getBounds();int n=c.save();c.translate(box.left,box.top);c.scale(box.width()/24f,box.height()/24f);
                for(int[] pts:paths){
                    if(pts.length==3)c.drawCircle(pts[0],pts[1],pts[2],pen);
                    else for(int i=2;i<pts.length;i+=2)c.drawLine(pts[i-2],pts[i-1],pts[i],pts[i+1],pen);
                }
                c.restoreToCount(n);
            }
            @Override public void setAlpha(int a){pen.setAlpha(a);}
            @Override public void setColorFilter(ColorFilter f){pen.setColorFilter(f);}
            @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        };
        d.setBounds(0,0,pixels,pixels);return d;
    }
    final void glyph(TextView v,String id,int color){
        v.setCompoundDrawablesRelative(icon(id,color,21),null,null,null);v.setCompoundDrawablePadding(units(12));
    }
    void styleButton(Button b){
        b.setAllCaps(false);b.setTextSize(15);b.setLetterSpacing(0);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        b.setBackground(touch(TINT,14,0));b.setTextColor(GREEN);
        b.setMinimumHeight(units(48));b.setMinWidth(units(48));
        b.setStateListAnimator(null);b.setElevation(0);
        b.setPadding(units(12),units(10),units(12),units(10));
    }
    final void primaryButton(Button b){
        b.setBackground(touch(dark?GREEN:0xff006e5e,14,0));b.setTextColor(dark?SOFT:0xffffffff);
    }
    final void input(EditText e,TextView caption){
        e.setId(View.generateViewId());caption.setLabelFor(e.getId());e.setTextColor(INK);e.setHintTextColor(GREY);
        StateListDrawable state=new StateListDrawable();
        state.addState(new int[]{android.R.attr.state_focused},surface(WHITE,12,GREEN));
        state.addState(new int[]{},surface(WHITE,12,GREY));e.setBackground(state);
        e.setMinimumHeight(units(50));e.setPadding(units(12),units(10),units(12),units(10));
    }
    final void heading(LinearLayout page,String name,View.OnClickListener back){
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageButton b=new ImageButton(this);b.setContentDescription(Words.back());b.setBackground(touch(WHITE,16,LINE));
        b.setImageDrawable(icon("back",INK,24));b.setScaleType(ImageView.ScaleType.FIT_CENTER);b.setPadding(units(12),units(12),units(12),units(12));
        b.setOnClickListener(back);bar.addView(b,units(48),units(48));
        TextView title=new TextView(this);title.setText(name);title.setTextSize(23);title.setTextColor(INK);
        title.setTypeface(Typeface.DEFAULT_BOLD);title.setAccessibilityHeading(true);title.setPadding(units(14),0,0,0);
        bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));page.addView(bar,-1,-2);
    }
}
