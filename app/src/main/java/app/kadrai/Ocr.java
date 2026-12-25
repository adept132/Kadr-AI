// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.content.Context;
import android.graphics.*;
import com.googlecode.tesseract.android.TessBaseAPI;
import java.io.*;

final class Ocr implements AutoCloseable {
    private TessBaseAPI engine;
    java.util.Map<String,int[]> regions=java.util.Collections.emptyMap();
    boolean locate;
    private static synchronized File ensure(Context context) throws IOException {
        File root = new File(context.getNoBackupFilesDir(),"ocr-v1");
        File dir = new File(root,"tessdata");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException();
        for (String lang : new String[]{"rus","eng"}) {
            File dest = new File(dir,lang+".traineddata");
            if (dest.isFile()) continue;
            File temp = new File(dir,lang+".tmp");
            try (InputStream in = context.getAssets().open("tessdata/"+dest.getName());
                    OutputStream out = new FileOutputStream(temp)) {
                byte[] buf = new byte[32768];
                for (int n; (n=in.read(buf))!=-1;) out.write(buf,0,n);
            }
            if (!temp.renameTo(dest)) throw new IOException();
        }
        return root;
    }

    synchronized String read(Context context, Bitmap bitmap) throws Vision.Problem {
        try {
            if (engine == null) {
                File root = ensure(context);
                engine = new TessBaseAPI();
                if (!engine.init(root.getAbsolutePath(),"rus+eng")) throw new IOException();
                engine.setVariable("classify_enable_learning","0");
            }
            engine.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);
            engine.setImage(bitmap);
            String text = engine.getUTF8Text();
            if(locate)try{regions=java.util.Collections.emptyMap();
                com.googlecode.tesseract.android.ResultIterator it=engine.getResultIterator();
                if(it!=null)try{
                    java.util.List<String> lines=new java.util.ArrayList<>();
                    java.util.List<int[]> boxes=new java.util.ArrayList<>();
                    int lineLevel=2;
                    it.begin();
                    do{
                        String line=it.getUTF8Text(lineLevel);
                        if(line!=null){
                            lines.add(line);boxes.add(it.getBoundingBox(lineLevel));
                        }
                    }while(it.next(lineLevel));
                    regions=Regions.ranges(lines,boxes,bitmap.getWidth(),bitmap.getHeight());
                }finally{it.delete();}}
            catch(RuntimeException ignored){regions=java.util.Collections.emptyMap();}
            engine.clear();
            String first=text==null?"":StudyRoute.repairNumbering(text.trim());
            if(TaskDetector.retryOcr(first)&&Protection.risk(first).isEmpty()&&!TaskDetector.listScreen(first)){
                // Retry only locally. Re-segment a tight crop as a single text block.
                try{
                    engine.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK);
                    Bitmap enhanced=Prepared.contrast(bitmap);
                    String second;
                    try{engine.setImage(enhanced);second=engine.getUTF8Text();}
                    finally{enhanced.recycle();}
                    if(second!=null&&TaskDetector.preferRetry(first,second)){
                        regions=java.util.Collections.emptyMap();
                        return StudyRoute.repairNumbering(second.trim());
                    }
                }catch(RuntimeException ignored){ /* Preserve the first pass. */ }
                finally{engine.clear();}
            }
            return first;
        } catch (IOException | RuntimeException | LinkageError ex) {
            throw new Vision.Problem(Words.couldNotStartLocalTextRecognition());
        }
    }
    public synchronized void close() {
        if (engine != null) engine.recycle();
        engine = null;
    }
}
