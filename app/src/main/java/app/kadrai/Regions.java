// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import java.util.*;
import java.util.regex.*;

final class Regions {
    private static final Pattern LABEL=Pattern.compile("^\\s*(?:№\\s*)?(\\d+(?:[-.]\\d+)?)[.)]\\s+(.+)$");
    static Map<String,int[]> ranges(List<String> lines,List<int[]> boxes,int width,int height){
        Map<String,int[]> out=new LinkedHashMap<>();
        String[] labels=StudyRoute.repairNumbering(String.join("\n",lines)).split("\n",-1);
        if(labels.length!=lines.size())return Collections.emptyMap();
        int[] last=null;
        for(int i=0;i<lines.size();i++){
            int x=boxes.get(i)[0],y=boxes.get(i)[1];
            if(x>width*.20)continue;
            String line=labels[i].trim();
            Matcher label=LABEL.matcher(line);
            if(!label.matches()||!TaskDetector.likely(label.group(2)))continue;
            if(out.containsKey(label.group(1))||y>=height||last!=null&&y-last[0]<36)return Collections.emptyMap();
            if(last!=null)last[1]=Math.max(last[0]+1,y-4);
            last=new int[]{Math.max(0,y-6),height};
            out.put(label.group(1),last);
        }
        return out.size()>1?out:Collections.emptyMap();
    }
}
