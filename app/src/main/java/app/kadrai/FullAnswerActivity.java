// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.content.Intent;
import android.os.*;
import android.view.*;
import android.webkit.WebView;
import android.widget.*;
import java.util.LinkedHashMap;

public class FullAnswerActivity extends BaseActivity {
    // Unsaved replies never enter an Intent or a persistent store. Main thread only.
    private static final LinkedHashMap<Integer,String> temporary=new LinkedHashMap<>();
    static void remember(int notice,String text){
        if(temporary.size()>=8)temporary.remove(temporary.keySet().iterator().next());
        temporary.put(notice,text);
        new Handler(Looper.getMainLooper()).postDelayed(()->temporary.remove(notice),60000);
    }
    WebView web;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setFinishOnTouchOutside(true);
        setContentView(new ProgressBar(this));
        long id=getIntent().getLongExtra("id",0);
        if(id<=0)display(temporary.get(getIntent().getIntExtra("temporary",0)));
        else new Thread(()->{
            try{
                String answer=History.get(this).read(id).get(0).getString("answer");
                runOnUiThread(()->display(answer));
            }catch(Exception missing){runOnUiThread(()->display(null));}
        }).start();
    }
    void display(String raw){
        if(isFinishing()||isDestroyed())return;
        if(raw==null||raw.isEmpty()){
            Toast.makeText(this,Words.entryUnavailable(),Toast.LENGTH_SHORT).show();
            finish();return;
        }
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(surface(WHITE,22,LINE));
        panel.setPadding(units(12),units(10),units(12),units(12));
        LinearLayout header=new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=new TextView(this);
        title.setText(Words.kadrAiAnswer());title.setTextSize(18);title.setTextColor(INK);
        title.setPadding(units(8),0,0,0);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        header.addView(action(Words.close(),this::finish));
        panel.addView(header);
        ScrollView scroll=new ScrollView(this);
        FrameLayout body=new FrameLayout(this);
        TextView fallback=new TextView(this);
        fallback.setTextColor(INK);fallback.setTextSize(17);fallback.setTextIsSelectable(true);
        fallback.setPadding(units(10),units(12),units(10),units(12));
        String answer=new AnswerSections(raw).display();
        fallback.setText(AnswerView.plain(answer));body.addView(fallback,-1,-2);
        try{web=AnswerView.make(this,answer,fallback);body.addView(web,-1,-2);}
        catch(RuntimeException unavailable){fallback.setVisibility(View.VISIBLE);}
        scroll.addView(body,-1,-2);
        panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=new LinearLayout(this);
        actions.setGravity(Gravity.END);
        actions.addView(action(Words.copy(),()->CopyAnswer.copy(this,raw)));
        if(getIntent().getBooleanExtra("discuss",false)){
            Button chat=action(Words.ask(),()->{
                startActivity(new Intent(this,MainActivity.class).setAction("app.kadrai.DISCUSS")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra("id",getIntent().getLongExtra("id",0)));
                finish();
            });
            primaryButton(chat);
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-2,-2);
            params.leftMargin=units(8);actions.addView(chat,params);
        }
        panel.addView(actions);
        setContentView(panel);
        android.util.DisplayMetrics metrics=getResources().getDisplayMetrics();
        getWindow().setLayout(Math.min(units(590),metrics.widthPixels-units(24)),
            Math.min(units(720),Math.round(metrics.heightPixels*.82f)));
    }
    private Button action(String label,Runnable callback){
        Button b=new Button(this);styleButton(b);b.setText(label);
        b.setOnClickListener(v->callback.run());return b;
    }
    @Override protected void onDestroy(){
        if(web!=null){
            if(web.getParent() instanceof ViewGroup)((ViewGroup)web.getParent()).removeView(web);
            web.destroy();
        }
        super.onDestroy();
    }
}
