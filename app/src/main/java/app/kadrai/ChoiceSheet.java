// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Searchable, themed choice list. Keeps adapter positions stable through filtering. */
final class ChoiceSheet {
    private final BaseActivity a;
    private final String title;
    private int current=-1;
    private String[] options;
    private DialogInterface.OnClickListener action;
    ChoiceSheet(BaseActivity host,String name){a=host;title=name;}
    ChoiceSheet items(String[] values,DialogInterface.OnClickListener chosen){options=values;action=chosen;return this;}
    ChoiceSheet select(String[] values,int position,DialogInterface.OnClickListener chosen){current=position;return items(values,chosen);}
    void show(){
        Dialog sheet=new Dialog(a);
        sheet.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(a.units(16),a.units(16),a.units(16),a.units(16));
        body.setBackground(a.surface(a.WHITE,22,a.LINE));
        LinearLayout head=new LinearLayout(a);head.setGravity(Gravity.CENTER_VERTICAL);body.addView(head,-1,-2);
        TextView caption=new TextView(a);caption.setText(title);caption.setTextColor(a.INK);caption.setTextSize(19);
        caption.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);caption.setAccessibilityHeading(true);
        head.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
        ImageButton close=new ImageButton(a);close.setImageDrawable(a.icon("close",a.INK,20));close.setContentDescription(Words.close());
        close.setScaleType(ImageView.ScaleType.FIT_CENTER);close.setPadding(a.units(14),a.units(14),a.units(14),a.units(14));
        close.setBackground(a.touch(a.SOFT,16,0));close.setOnClickListener(v->sheet.dismiss());head.addView(close,a.units(48),a.units(48));
        List<Integer> filtered=new ArrayList<>();for(int i=0;i<options.length;i++)filtered.add(i);
        ListView list=new ListView(a);list.setDivider(null);list.setDividerHeight(a.units(4));list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setPadding(0,a.units(8),0,0);list.setClipToPadding(false);
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return filtered.size();}
            public String getItem(int i){return options[filtered.get(i)];}
            public long getItemId(int i){return filtered.get(i);}
            public View getView(int i,View prior,ViewGroup parent){
                boolean selected=filtered.get(i)==current;TextView label=prior instanceof TextView?(TextView)prior:new TextView(a);
                label.setText(getItem(i));label.setTextSize(16);label.setTextColor(selected?a.GREEN:a.INK);
                label.setMinHeight(a.units(54));label.setGravity(Gravity.CENTER_VERTICAL);
                label.setBackground(a.touch(selected?a.TINT:a.SOFT,14,0));
                label.setPadding(a.units(14),a.units(12),a.units(14),a.units(12));label.setCompoundDrawablePadding(a.units(10));
                label.setCompoundDrawables(null,null,selected?a.icon("check",a.GREEN,22):null,null);
                label.setContentDescription(getItem(i)+(selected?Words.selected():""));return label;
            }
        };
        list.setAdapter(adapter);list.setOnItemClickListener((parent,view,i,id)->{sheet.dismiss();action.onClick(sheet,(int)id);});
        if(options.length>7){
            EditText search=new EditText(a);search.setHint(Words.search());search.setTextSize(16);search.setSingleLine();
            search.setMinimumHeight(a.units(48));search.setTextColor(a.INK);search.setHintTextColor(a.GREY);search.setBackground(a.surface(a.SOFT,12,a.LINE));
            search.setPadding(a.units(12),0,a.units(12),0);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=a.units(10);body.addView(search,lp);
            TextView empty=new TextView(a);empty.setText(Words.noMatches());empty.setTextColor(a.GREY);empty.setPadding(0,a.units(16),0,a.units(16));body.addView(empty);list.setEmptyView(empty);
            search.addTextChangedListener(new android.text.TextWatcher(){
                public void beforeTextChanged(CharSequence q,int x,int y,int z){}
                public void onTextChanged(CharSequence q,int x,int y,int z){
                    String match=q.toString().toLowerCase(Locale.ROOT).trim();filtered.clear();
                    for(int j=0;j<options.length;j++)if(options[j].toLowerCase(Locale.ROOT).contains(match))filtered.add(j);
                    adapter.notifyDataSetChanged();list.setSelection(0);
                }
                public void afterTextChanged(android.text.Editable e){}
            });
        }
        body.addView(list,new LinearLayout.LayoutParams(-1,-2,1));
        body.setFocusableInTouchMode(true);body.requestFocus();sheet.setContentView(body);
        Window w=sheet.getWindow();w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setDimAmount(.48f);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        sheet.setCanceledOnTouchOutside(true);sheet.show();
        int width=Math.min(a.getResources().getDisplayMetrics().widthPixels-a.units(24),a.units(520));
        w.setGravity(a.getResources().getConfiguration().screenWidthDp<600?Gravity.BOTTOM:Gravity.CENTER);
        WindowManager.LayoutParams params=w.getAttributes();params.width=width;params.y=a.units(12);w.setAttributes(params);
        if(current>0)list.setSelection(Math.max(0,current-1));
    }
    static final class Field extends Spinner {
        final BaseActivity host;
        Field(BaseActivity a){
            super(a,Spinner.MODE_DIALOG);host=a;setBackground(a.touch(a.SOFT,14,a.LINE));setMinimumHeight(a.units(50));
            setPadding(a.units(6),0,a.units(6),0);
        }
        @Override public boolean performClick(){
            if(!isEnabled()||getAdapter()==null)return false;
            String[] values=new String[getCount()];for(int i=0;i<values.length;i++)values[i]=String.valueOf(getItemAtPosition(i));
            new ChoiceSheet(host,getPrompt()==null?Words.selectAnOption():getPrompt().toString()).select(values,getSelectedItemPosition(),(d,i)->setSelection(i)).show();
            return true;
        }
        @Override public void setAdapter(SpinnerAdapter adapter){
            if(host==null||adapter==null){super.setAdapter(adapter);return;}
            super.setAdapter(new BaseAdapter(){
                public int getCount(){return adapter.getCount();}
                public Object getItem(int i){return adapter.getItem(i);}
                public long getItemId(int i){return adapter.getItemId(i);}
                public View getView(int i,View old,ViewGroup parent){
                    TextView v=(TextView)adapter.getView(i,old,parent);v.setSingleLine(false);v.setTextColor(host.INK);v.setTextSize(16);
                    v.setPadding(host.units(8),host.units(12),host.units(8),host.units(12));v.setCompoundDrawablePadding(host.units(8));
                    v.setCompoundDrawables(null,null,host.icon("down",host.GREEN,20),null);
                    v.setBackgroundColor(Color.TRANSPARENT);return v;
                }
            });
        }
    }
}
