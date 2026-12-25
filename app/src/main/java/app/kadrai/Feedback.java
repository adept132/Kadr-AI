// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.util.*;
import org.json.*;

final class Feedback {
    static boolean preferMain(List<JSONObject> history,String main,String specialist,String category) {
        Map<String,int[]> counts=new HashMap<>();
        for(JSONObject row:history) {
            if(!category.equals(row.optString("category"))) continue;
            JSONArray runs=row.optJSONArray("runs");
            if(runs==null) continue;
            for(int i=0;i<runs.length();i++){
                JSONObject r=runs.optJSONObject(i);
                if(r==null || !r.optString("error").isEmpty() || r.optInt("rating")==0) continue;
                int[] stat=counts.computeIfAbsent(r.optString("model"),k->new int[2]);
                stat[0]++;
                if(r.optInt("rating")==1)stat[1]++;
            }
        }
        int[] a=counts.get(main),b=counts.get(specialist);
        return a!=null && b!=null && a[0]>=5 && b[0]>=5 && (a[1]+1.0)/(a[0]+2)>(b[1]+1.0)/(b[0]+2)+0.1;
    }

    static String sources(String selected,String answer) {
        if(selected.isEmpty()) return "";
        Set<String> allowed=new HashSet<>(Arrays.asList(selected.split("\n")));
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("\\[([^\\[\\]\\n]{1,250})\\]").matcher(answer);
        int matched=0;
        while(m.find()){
            if(allowed.contains(m.group(1))) matched++;
            else if(m.group(1).contains(" · ")) return Words.sourceOutsideTheSelectionCheckThe();
        }
        return matched==0?Words.noExactReferenceToTheSelection():Words.referencesInSelection()+matched+Words.labelsChecked();
    }
}
