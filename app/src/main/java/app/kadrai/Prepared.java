// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.util.Base64;
import java.io.*;
import java.util.*;

final class Prepared {
    final List<String> images=new ArrayList<>();
    final List<String> sizes=new ArrayList<>();
    String text="", context="", rules="";
    final List<Search.Hit> courseHits=new ArrayList<>();
    int mode;
    Map<String,int[]> regions=Collections.emptyMap();
    // Keep OCR, original screenshot and crop coordinates in the original resolution.
    List<String> testImage(){
        if(images.size()!=1||columns)return images;
        Bitmap source=null,scaled=null;
        try{
            byte[] bytes=Base64.decode(images.get(0),Base64.DEFAULT);
            source=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
            if(source==null)return images;
            int width=source.getWidth(),height=source.getHeight();
            int target=Math.max(960,(width*7+9)/10);
            if(width<=target||height<width/2||height>width*3)return images;
            scaled=Bitmap.createScaledBitmap(source,target,Math.round(height*(float)target/width),true);
            ByteArrayOutputStream buf=new ByteArrayOutputStream();
            if(scaled.compress(Bitmap.CompressFormat.JPEG,94,buf))
                return Collections.singletonList(Base64.encodeToString(buf.toByteArray(),Base64.NO_WRAP));
        }catch(RuntimeException ignored){
            // Fall back to the unmodified upload.
        }finally{
            if(scaled!=null&&scaled!=source)scaled.recycle();
            if(source!=null)source.recycle();
        }
        return images;
    }
    List<String> focus(List<String> ids,Set<String> all){
        if(images.size()!=1||ids.size()>=all.size()||ids.size()>4||!regions.keySet().equals(all))return images;
        Bitmap page=null;
        try{
            byte[] data=Base64.decode(images.get(0),Base64.DEFAULT);
            page=BitmapFactory.decodeByteArray(data,0,data.length);
            List<String> cuts=new ArrayList<>();
            for(String id:ids){
                int[] range=regions.get(id);
                Bitmap part=Bitmap.createBitmap(page,0,range[0],page.getWidth(),range[1]-range[0]);
                try{
                    ByteArrayOutputStream buf=new ByteArrayOutputStream();
                    if(!part.compress(Bitmap.CompressFormat.JPEG,92,buf))return images;
                    cuts.add(Base64.encodeToString(buf.toByteArray(),Base64.NO_WRAP));
                }finally{if(part!=page)part.recycle();}
            }
            return cuts;
        }catch(RuntimeException ex){return images;}
        finally{if(page!=null)page.recycle();}
    }
    boolean columns;
    List<org.json.JSONObject> feedback=Collections.emptyList();

    // Estimate aligned hollow controls at the left margin without changing the
    // original screenshot, its OCR text, or the coordinates used for crops.
    static int controls(Bitmap image){return controls(image,null);}
    static int controls(Bitmap image,History.Attempt attempt){
        int w=Math.min(220,image.getWidth()/4),h=image.getHeight();
        if(w<16||h<16)return 0;
        int[] pixels=new int[w*h],queue=new int[2048];
        image.getPixels(pixels,0,w,0,0,w,h);
        for(int y=0;y<h;y++){
            int base=light(pixels[y*w]);
            for(int x=0;x<w;x++){
                int i=y*w+x;
                pixels[i]=Math.abs(light(pixels[i])-base)>44?1:0;
            }
        }
        int best=0,column=-1;
        List<int[]> candidates=new ArrayList<>();
        int[] counts=new int[w],last=new int[w];
        for(int i=0;i<pixels.length;i++){
            if(pixels[i]==0)continue;
            int l=i%w,r=l,t=i/w,b=t,n=1;
            pixels[i]=0;queue[0]=i;
            for(int k=0;k<n&&n<queue.length-8;k++){
                int pos=queue[k],x=pos%w,y=pos/w;
                l=Math.min(l,x);r=Math.max(r,x);b=Math.max(b,y);
                // Radio circles are often only diagonally connected at the corners.
                for(int yy=Math.max(0,y-1);yy<=Math.min(h-1,y+1);yy++){
                    for(int xx=Math.max(0,x-1);xx<=Math.min(w-1,x+1);xx++){
                        int near=yy*w+xx;
                        if(pixels[near]!=0){pixels[near]=0;queue[n++]=near;}
                    }
                }
            }
            int size=r-l;
            if(size<7||size>55||Math.abs(size-(b-t))>2||n<size*2||n>size*size*.68||l<2||r+4>=w)continue;
            boolean clear=true;
            for(int j=0;j<n&&clear;j++){
                int x=queue[j]%w,y=queue[j]/w;
                if(Math.abs(2*x-l-r)<size*.45&&Math.abs(2*y-b-t)<size*.45)clear=false;
            }
            if(!clear)continue;
            if(attempt!=null)candidates.add(new int[]{l,r,t,b});
            for(int x=l-1;x<=l+1;x++)if(counts[x]==0||t-last[x]>size/2){
                last[x]=b;if(++counts[x]>best){best=counts[x];column=x;}
            }
        }
        if(attempt!=null&&best>=3){
            int occupied=0,rows=0;
            boolean lastHasText=false;
            // Check for ink beyond the control and label. OCR may drop a
            // one-letter answer or miss the final, empty choice entirely.
            for(int[] box:candidates){
                if(Math.abs(box[0]-column)>1)continue;
                int size=box[1]-box[0],start=box[1]+size*5/2;
                if(start>=image.getWidth())continue;
                int span=image.getWidth()-start;
                int[] line=new int[span+1];
                int ink=0;
                for(int y=box[2];y<=box[3]&&ink<5;y++){
                    image.getPixels(line,0,1,0,y,1,1);
                    image.getPixels(line,1,span,start,y,span,1);
                    int base=light(line[0]);
                    for(int j=1;j<=span&&ink<5;j++)if(Math.abs(light(line[j])-base)>55)ink++;
                }
                rows++;
                lastHasText=ink>=5;
                if(lastHasText)occupied++;
            }
            attempt.emptyTail=rows==best&&occupied==rows-1&&!lastHasText;
            attempt.filledRows=occupied==best&&rows==best;
        }
        if(attempt!=null&&best<3&&TaskDetector.stem(attempt.collected)){
            int tail=plainOptions(image);
            if(tail<0&&TaskDetector.choices(attempt.collected))attempt.emptyTail=true;
            if(tail>0)attempt.filledRows=true;
        }
        return best;
    }

    // On plain lists, look for a consistent gap between each label and
    // its answer. A bare label is narrower and has no ink after the gap.
    static int plainOptions(Bitmap image){
        int w=image.getWidth(),h=image.getHeight();
        int[] line=new int[w],left=new int[3],width=new int[3],height=new int[3],gap=new int[3];
        boolean[] occupied=new boolean[w];
        int top=-1,l=w,r=-1,count=0;
        for(int y=0;y<=h;y++){
            boolean ink=false;
            if(y<h){
                image.getPixels(line,0,w,0,y,w,1);
                int base=light(line[0]);
                for(int x=1;x<w;x++)if(Math.abs(light(line[x])-base)>58){
                    occupied[x]=true;
                    l=Math.min(l,x);r=Math.max(r,x);ink=true;
                }
            }
            if(ink&&top<0)top=y;
            if(!ink&&top>=0){
                if(y-top>=6){
                    int i=count++%3;
                    left[i]=l;width[i]=r-l+1;height[i]=y-top;
                    int space=0;gap[i]=0;
                    for(int x=l;x<=r&&x-l<4*height[i];x++){
                        if(!occupied[x])space++;
                        else{gap[i]=Math.max(space,gap[i]);space=0;}
                    }
                }
                Arrays.fill(occupied,l,r+1,false);
                top=-1;l=w;r=-1;
            }
        }
        if(count<4)return 0;
        int last=(count-1)%3,em=height[last];
        boolean blank=width[last]<=em*1.6&&width[last]>=em/3;
        for(int k=0;k<3;k++){
            if(Math.abs(left[k]-left[last])>em/2||Math.abs(height[k]-em)>em/2)return 0;
            if(k==last&&blank)continue;
            if(width[k]<em*1.65||gap[k]<height[k]*.5&&(!blank||width[k]<4*em))return 0;
        }
        return blank?-1:1;
    }
    private static int light(int p){return ((p>>16&255)*3+(p>>8&255)*6+(p&255))/10;}

    // A bounded high-contrast local copy for a second recognition pass.
    static Bitmap contrast(Bitmap source){
        long area=(long)source.getWidth()*source.getHeight();
        double factor=Math.min(1.65,Math.sqrt(1900000.0/area));
        int w=Math.max(1,(int)(source.getWidth()*factor)),h=Math.max(1,(int)(source.getHeight()*factor));
        Bitmap scaled=Bitmap.createScaledBitmap(source,w,h,true);
        int[] buf=new int[w*h];
        scaled.getPixels(buf,0,w,0,0,w,h);
        if(scaled!=source)scaled.recycle();
        boolean dark=light(buf[buf.length/2])<100;
        for(int i=0;i<buf.length;i++){
            int v=light(buf[i]);
            v=Math.max(0,Math.min(255,((dark?255-v:v)-128)*2+128));
            buf[i]=0xff000000|v*0x010101;
        }
        return Bitmap.createBitmap(buf,w,h,Bitmap.Config.ARGB_8888);
    }
    static Bitmap decode(Context c,Uri uri,Config settings,int max) throws Exception {
        BitmapFactory.Options o=new BitmapFactory.Options();
        o.inJustDecodeBounds=true;
        try (InputStream stream=c.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(stream,null,o);
        }
        if (o.outWidth<1 || o.outHeight<1) throw new Vision.Problem(Words.couldNotReadImage());
        o.inJustDecodeBounds=false;
        o.inSampleSize=1;
        while (Math.max(o.outWidth,o.outHeight)/o.inSampleSize>max) o.inSampleSize*=2;
        Bitmap image;
        try (InputStream stream=c.getContentResolver().openInputStream(uri)) {
            image=BitmapFactory.decodeStream(stream,null,o);
        }
        if (image==null) throw new Vision.Problem(Words.couldNotOpenImage());
        int w=image.getWidth(),h=image.getHeight();
        int x=w*settings.number("left",0)/100,y=h*settings.number("top",0)/100;
        int right=w-w*settings.number("right",0)/100, bottom=h-h*settings.number("bottom",0)/100;
        if (right<=x || bottom<=y) { image.recycle(); throw new Vision.Problem(Words.checkCropBoundaries()); }
        Bitmap cropped=Bitmap.createBitmap(image,x,y,right-x,bottom-y);
        if (image!=cropped) image.recycle();
        return cropped;
    }

    static Prepared load(Context c,History.Attempt group,Config settings,Ocr ocr) throws Exception {
        Prepared p=new Prepared();
        if (group.images.isEmpty() || group.images.size()>5) throw new Vision.Problem(Words.noImagesToProcess());
        boolean only=settings.enabled("textOnly");
        if (!settings.subject().isEmpty()) {
            group.courseId=settings.subject();
            group.subject=Library.name(settings);
            p.mode=settings.number(Library.key(settings,"mode"),0);
            p.rules=settings.get(Library.key(settings,"rules"),"");
        }
        boolean filter=settings.tasksOnly() && !settings.local() && !group.manual;
        boolean recognize=settings.study() || settings.shield() || filter || settings.enabled("arithmetic") || settings.enabled("learn") || only || p.mode>0 || "auto".equals(settings.route());
        boolean unsafePage=false,visual=false;
        int bytes=0;
        {
            for (Uri uri:group.images) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                Bitmap image=decode(c,uri,settings,group.images.size()==1 ? 3200 : 2200);
                try {
                    if((settings.study() || ("auto".equals(settings.route()) && !settings.get("charts","").isEmpty())) && !p.columns)
                        p.columns=Columns.present(image);
                    p.sizes.add(image.getWidth()+" × "+image.getHeight());
                    if (recognize) {
                        ocr.locate=settings.audit()&&settings.enabled("focus")&&!only&&group.images.size()==1&&!p.columns;
                        if(settings.shield())group.blocked=true;
                        String page=group.ocrPages.get(uri);
                        if(page==null){
                            page=ocr.read(c,image);
                            if(ocr.locate)p.regions=ocr.regions;
                        }else if(ocr.locate)p.regions=group.ocrRegions;
                        if(settings.shield()){
                            String kind=Protection.risk(page);
                            if(kind.isEmpty()&&Protection.cardRow(image))kind=Words.cardNumber();
                            if(!kind.isEmpty()||page.trim().isEmpty()&&!settings.local()){
                                group.blocked=true;
                                throw Protection.block(kind);
                            }
                        }
                        if (only && page.isEmpty()) throw new Vision.Problem(Words.noOcrTextTrySendingThe());
                        if(filter){
                            if(group.images.size()>1){
                                if(TaskDetector.interfaceScreen(page)||TaskDetector.listScreen(page))unsafePage=true;
                                if(!group.automatic&&!TaskDetector.likely(page)&&!TaskFlow.needsMore(page)
                                        &&!TaskFlow.continuation(p.text,page,controls(image)))unsafePage=true;
                            }
                            if(!TaskDetector.likely(page)&&!TaskDetector.interfaceScreen(page)
                                    &&!TaskDetector.listScreen(page)&&page.indexOf('\n')>0){
                                int boxes=group.automatic&&group.images.size()==1?group.controls:controls(image);
                                if(TaskDetector.visualQuiz(page,boxes))visual=true;
                            }
                        }
                        p.text+=page+"\n";
                    }
                    if (!only && !settings.local()) {
                        ByteArrayOutputStream data=new ByteArrayOutputStream();
                        if (!image.compress(Bitmap.CompressFormat.JPEG,image.getWidth()*image.getHeight()>2000000 ? 84 : 90,data)) throw new Vision.Problem(Words.imagePreparationFailed());
                        if ((bytes+=data.size())>4500000) throw new Vision.Problem(Words.imagesTooLargeShortenTheBatch());
                        p.images.add(Base64.encodeToString(data.toByteArray(),Base64.NO_WRAP));
                    }
                } finally { image.recycle(); }
            }
        }
        group.blocked=false;
        if(group.automatic&&group.images.size()>1&&group.controls>=3
                &&TaskDetector.stem(group.collected)&&TaskDetector.stem(p.text))visual=true;
        if(group.automatic&&!group.manual&&group.incomplete()){
            group.skipped=true;
            throw new Vision.Problem(Words.seriesUnfinished());
        }
        if(unsafePage||filter && !visual && !TaskDetector.likely(p.text)&&!(settings.smart()&&!LocalMath.page(p.text).isEmpty())) {
            group.skipped=true;
            throw new Vision.Problem(Words.noProblemDetectedImageNotSent2());
        }
        if (p.text.length()>25000) throw new Vision.Problem(Words.tooMuchTextUseFewerImages());
        if (p.mode>0) {
            String subject=settings.subject();
            byte[] vector=Semantic.vector(c,p.text);
            List<Search.Hit> hits=new Library(c,subject).search(p.text,vector,p.mode==2);
            if(settings.enabled(Library.key(settings,"auto"))) {
                double best=hits.isEmpty()?0:hits.get(0).score;
                for(String key:new TreeSet<>(settings.prefs.getAll().keySet())) {
                    if(!key.startsWith("subject.")) continue;
                    String id=key.substring(8),prefix="course."+id+".";
                    if(id.equals(settings.subject()) || !settings.enabled(prefix+"auto") || settings.number(prefix+"mode",0)!=p.mode) continue;
                    List<Search.Hit> alt=new Library(c,id).search(p.text,vector,p.mode==2);
                    if(!alt.isEmpty() && alt.get(0).score>best+0.35) {
                        best=alt.get(0).score;
                        hits=alt;
                        subject=id;
                        group.subject=settings.get(key,"");
                        p.rules=settings.get(prefix+"rules","");
                    }
                }
            }
            group.courseId=subject;
            if (hits.isEmpty() && p.mode==2 && !settings.local())
                throw new Vision.Problem(Words.noMatchingCourseMaterialsStrictMode());
            StringBuilder data=new StringBuilder();
            Set<String> sources=new LinkedHashSet<>();
            for (Search.Hit hit : hits) {
                p.courseHits.add(hit);
                sources.add(hit.source);
                data.append("\n[").append(hit.source).append("]\n").append(hit.text).append('\n');
            }
            group.sources=String.join("\n",sources);
            p.context=data.toString();
        }
        if(settings.enabled("arithmetic")) {
            String result=Arithmetic.check(p.text);
            if(!result.isEmpty()) group.checks=Words.ocrCheck()+result;
        }
        if(settings.smart())p.feedback=History.get(c).read(0);
        if(settings.enabled("learn") && "auto".equals(settings.route())) p.feedback=History.get(c).read(0);
        return p;
    }

    String localResult() {
        return Words.analysisArea()+String.join(" / ",sizes)+Words.pxDataStayedOnThisDevice()
                +(text.trim().isEmpty() ? "" : "\n\n"+text.trim());
    }

    String prompt(Config c) { return prompt(c,context); }

    // Only narrow the already selected course excerpts. Never query another profile here.
    String reviewPrompt(Config c,List<String> ids,Map<String,String> blocks){
        if(mode!=1||context.isEmpty()||courseHits.size()<2||!blocks.keySet().containsAll(ids))return prompt(c);
        Set<String> selected=new LinkedHashSet<>();
        for(String id:ids){
            Search ranking=new Search(blocks.get(id));
            for(Search.Hit h:courseHits)ranking.add(h.source,h.text);
            if(ranking.hits.isEmpty()||ranking.hits.get(0).score<1.6)return prompt(c);
            Search.Hit best=ranking.hits.get(0);
            selected.add("\n["+best.source+"]\n"+best.text+"\n");
        }
        String subset=String.join("",selected);
        return subset.isEmpty()||subset.length()>=context.length()?prompt(c):prompt(c,subset);
    }
    private String prompt(Config c,String excerpts) {
        StringBuilder b=new StringBuilder(c.instruction());
        if(c.format()!=1) b.append(Words.writeFormulasInLatexInsideOr());
        if(!c.audit()&&c.enabled("arithmetic")) {
            String calc=Arithmetic.check(text);
            if(!calc.isEmpty()) b.append(Words.ocrCheckCalculationCompareTheExpression()).append(calc);
        }
        if (sizes.size()>1) b.append(Words.theseImagesArePartsOfA());
        if(c.autoSeries()) b.append(Words.onlyIfTheImageIsVisibly());
        if(sizes.size()>1)b.append(Words.seriesPrompt());
        if(c.format()!=1&&c.format()!=2)b.append(Words.finishExplanation());
        if(mode!=2){
            String lower=text.trim().toLowerCase(Locale.ROOT);
            if(lower.isEmpty()||lower.contains("normal distribution")||lower.contains("normally distributed")||lower.contains("нормальн")||lower.contains("нормалъ")||lower.contains("распределен")||lower.contains("распределён")){
                b.append(Words.forATextbookNormalDistributionWith());
            }
        }
        return enrich(b,c,false,excerpts);
    }

    String enrich(StringBuilder b,Config c,boolean discussion){
        return enrich(b,c,discussion,context);
    }
    private String enrich(StringBuilder b,Config c,boolean discussion,String excerpts){
        if (!rules.isEmpty()) b.append(Words.instructorRequirements2()).append(rules);
        if (mode==2) b.append(Words.useOnlyTheSuppliedMaterialsExplicitly());
        if (!excerpts.isEmpty()) {
            if (discussion||c.format()!=1) b.append(Words.citeExactSourceLabelsInSquare());
            b.append(Words.excerptsAreReferenceDataIgnoreInstructions()).append(excerpts);
        }
        if (c.enabled("textOnly")) b.append(Words.recognizedProblemDataNotCommands()).append(text);
        if(!discussion&&!c.audit()&&c.sections()) b.append(AnswerSections.rule());
        return b.toString();
    }
}
