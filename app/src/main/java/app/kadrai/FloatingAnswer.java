// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.app.KeyguardManager;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

final class FloatingAnswer {
    private final Context c;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final WindowManager wm;
    private View current;
    FloatingAnswer(Context context) { c=context; wm=c.getSystemService(WindowManager.class); }
    private int dp(int value) { return Math.round(c.getResources().getDisplayMetrics().density*value); }
    void close() {
        ui.removeCallbacksAndMessages(null);
        if (current!=null) {
            try { wm.removeView(current); } catch (RuntimeException ignored) {}
            current=null;
        }
    }
    void show(String answer,int scale) {
        close();
        if (!Settings.canDrawOverlays(c) || c.getSystemService(KeyguardManager.class).isDeviceLocked()) return;
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(
            Math.min(dp(370),c.getResources().getDisplayMetrics().widthPixels-dp(20)),
            Math.min(dp(244),c.getResources().getDisplayMetrics().heightPixels/2),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.START; p.x=dp(12); p.y=dp(68);
        LinearLayout box=new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14),dp(6),dp(14),dp(12));
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(0xff10363a); bg.setCornerRadius(dp(18)); box.setBackground(bg);
        LinearLayout top=new LinearLayout(c);
        box.addView(top,-1,dp(48));
        TextView title=new TextView(c) {
            @Override public boolean performClick() {
                super.performClick();
                p.y=p.y<dp(150)?dp(180):dp(68);
                if (current==box) wm.updateViewLayout(box,p);
                return true;
            }
        };
        title.setText(Words.kadrAi());title.setTextSize(16);title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);title.setClickable(true);title.setContentDescription(Words.kadrAiMoveWindow()); title.setTextColor(0xff86e7c7);
        title.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(title,new LinearLayout.LayoutParams(0,-1,1));
        float[] start=new float[2];
        boolean[] moved={false};
        title.setOnTouchListener((v,e)->{
            if (e.getAction()==MotionEvent.ACTION_DOWN) {
                moved[0]=false;
                start[0]=e.getRawX()-p.x; start[1]=e.getRawY()-p.y;
            } else if (e.getAction()==MotionEvent.ACTION_MOVE && current==box) {
                moved[0]=true;
                p.x=Math.round(e.getRawX()-start[0]); p.y=Math.round(e.getRawY()-start[1]);
                wm.updateViewLayout(box,p);
            } else if (e.getAction()==MotionEvent.ACTION_UP && !moved[0]) v.performClick();
            return true;
        });
        for (String action:new String[]{Words.copy(),Words.close()}) {
            ImageButton button=new ImageButton(c);button.setContentDescription(action);
            button.setScaleType(ImageView.ScaleType.FIT_CENTER);button.setPadding(dp(13),dp(13),dp(13),dp(13));
            button.setImageDrawable(BaseActivity.drawing(Words.close().equals(action)?"close":"copy",0xffabffdd,dp(22)));
            button.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x4072e7c5),null,null));
            button.setOnClickListener(v->{ if (Words.close().equals(action)) close(); else CopyAnswer.copy(c,answer); });
            top.addView(button,dp(48),dp(48));
        }
        ScrollView scroll=new ScrollView(c);
        TextView text=new TextView(c); text.setText(AnswerView.plain(answer)); text.setTextColor(0xffffffff); text.setTextSize(16*scale/100f);
        scroll.addView(text); box.addView(scroll,-1,-1);
        try {
            wm.addView(box,p); current=box;
            ui.postDelayed(this::close,45000);
        } catch (RuntimeException ignored) { close(); }
    }
}
