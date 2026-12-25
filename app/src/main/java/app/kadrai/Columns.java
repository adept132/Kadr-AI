// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.graphics.Bitmap;
import java.util.*;

final class Columns {
    // Look for repeated solid bars or cells with stable edges across several scan lines.
    static boolean present(Bitmap source) {
        int w=320,h=240;
        Bitmap small=Bitmap.createScaledBitmap(source,w,h,false);
        try {
            int[] pixels=new int[w*h];
            small.getPixels(pixels,0,w,0,0,w,h);
            return repeated(pixels,w,h);
        } finally { if(small!=source) small.recycle(); }
    }

    static boolean repeated(int[] pixels,int w,int h) {
        Map<Long,Integer> last=new HashMap<>();
        for(int y=0;y<h;y++) {
            Map<Long,Integer> next=new HashMap<>();
            Map<Integer,List<Integer>> widths=new HashMap<>();
            for(int x=0;x<w;) {
                int start=x, color=pixels[y*w+x++];
                while(x<w && pixels[y*w+x]==color) x++;
                int width=x-start;
                if(start==0 || x==w || width<w/25 || width>w/3) continue;
                long key=((long)color<<32) | (start<<16) | x;
                int height=last.getOrDefault(key,0)+1;
                next.put(key,height);
                if(height<Math.max(4,h/24)) continue;
                List<Integer> group=widths.computeIfAbsent(color,k->new ArrayList<>());
                group.add(width);
                int same=0;
                for(int n:group) if(Math.abs(n-width)<=Math.max(2,width/8)) same++;
                if(same>=3) return true;
            }
            last=next;
        }
        return false;
    }
}
