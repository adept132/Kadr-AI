// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import javax.imageio.*;
import javax.imageio.stream.*;
import org.json.*;

final class Context {
    static final Path APP=folder();
    static Path folder(){
        try{return Path.of(Context.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParent();}
        catch(Exception e){throw new IllegalStateException(e);}
    }
    static final Path HOME=Path.of(System.getProperty("kadr.home",System.getenv("LOCALAPPDATA")+"/KadrAI")).toAbsolutePath().normalize();
    final History history;
    final SharedPreferences preferences=new SharedPreferences();
    final Config config=new Config(preferences);
    Context(){history=new History();history.retention=config;history.purge();}
    File getNoBackupFilesDir(){return HOME.toFile();}
    Context getAssets(){return this;}
    InputStream open(String name)throws IOException{return Files.newInputStream(APP.resolve(name));}
    static void atomic(Path path,byte[] data)throws IOException{
        Files.createDirectories(path.getParent());
        Path scratch=Files.createTempFile(path.getParent(),"txn-",".tmp");
        try{
            Files.write(scratch,data);
            Files.move(scratch,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        }finally{Files.deleteIfExists(scratch);}
    }
    static void json(Path path,JSONObject obj){
        try{atomic(path,obj.toString().getBytes(StandardCharsets.UTF_8));}
        catch(IOException e){throw new UncheckedIOException(e);}
    }
    static JSONObject load(Path p){
        try{return Files.exists(p)?new JSONObject(Files.readString(p)):new JSONObject();}
        catch(IOException e){throw new UncheckedIOException(e);}
    }
    static Process helper(String... args)throws IOException{
        List<String> cmd=new ArrayList<>();cmd.add(APP.resolve("Native.exe").toString());Collections.addAll(cmd,args);
        return new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
    }
    static byte[] pipe(byte[] data,String... args)throws Exception{
        Process p=helper(args);
        try{
            var output=CompletableFuture.supplyAsync(()->{
                try{return p.getInputStream().readAllBytes();}catch(IOException ex){throw new UncheckedIOException(ex);}
            });
            try(var stream=p.getOutputStream()){stream.write(data);}
            if(!p.waitFor(35,TimeUnit.SECONDS)||p.exitValue()!=0)throw new IOException("Windows helper");
            return output.get(2,TimeUnit.SECONDS);
        }finally{p.destroyForcibly();}
    }
}
final class SharedPreferences {
    final Path file=Context.HOME.resolve("settings.json");
    private JSONObject data=Context.load(file);
    private SecretKey master;
    SharedPreferences(){
        if(!data.has("provider"))data.put("provider","OPENAI").put("local",true).put("format",3).put("autoSeries",true);
    }
    synchronized SecretKey master()throws Exception{
        if(master!=null)return master;
        Path key=Context.HOME.resolve("device.key");
        byte[] raw;
        if(Files.exists(key))raw=Context.pipe(Files.readAllBytes(key),"unprotect");
        else{
            if(data.keySet().stream().anyMatch(k->k.endsWith(".secret")))throw new IOException("Missing key");
            raw=new byte[32];new SecureRandom().nextBytes(raw);
            Context.atomic(key,Context.pipe(raw,"protect"));
        }
        try{return master=new SecretKeySpec(raw,"AES");}finally{Arrays.fill(raw,(byte)0);}
    }
    synchronized Map<String,Object> getAll(){return data.toMap();}
    synchronized String getString(String key,String fallback){return data.optString(key,fallback);}
    synchronized boolean getBoolean(String key,boolean fallback){return data.optBoolean(key,fallback);}
    synchronized int getInt(String key,int fallback){return data.optInt(key,fallback);}
    synchronized boolean contains(String key){return data.has(key);}
    Editor edit(){return new Editor();}
    final class Editor{
        private final Map<String,Object> changes=new HashMap<>();
        Editor putString(String key,String value){changes.put(key,value);return this;}
        Editor putBoolean(String key,boolean value){changes.put(key,value);return this;}
        Editor putInt(String key,int value){changes.put(key,value);return this;}
        Editor remove(String key){return putString(key,null);}
        void apply(){
            synchronized(SharedPreferences.this){
                JSONObject next=new JSONObject(data.toString());
                changes.forEach(next::put);Context.json(file,next);data=next;
            }
        }
        boolean commit(){apply();return true;}
    }
}
class Journal {
    final Path dir=Context.HOME.resolve("history");
    final LinkedList<JSONObject> rows=new LinkedList<>();
    Journal(){
        try{
            Files.createDirectories(dir);
            try(var entries=Files.list(dir)){
                entries.filter(f->f.getFileName().toString().matches("[0-9]+\\.json")).sorted(Comparator.reverseOrder()).forEach(f->{
                    try{rows.add(Context.load(f));}catch(JSONException ignored){}
                });
            }
        }catch(IOException ex){throw new UncheckedIOException(ex);}
    }
    Config retention;
    synchronized void purge(){
        if(retention==null||retention.keepDays()==0)return;
        long cutoff=System.currentTimeMillis()-86400000L*retention.keepDays();
        for(JSONObject row:new ArrayList<>(rows)){
            long date=row.optLong("date");
            if(date>0&&date<cutoff)try{remove(row.getLong("id"));}catch(IOException ex){throw new UncheckedIOException(ex);}
        }
    }
    synchronized List<JSONObject> read(long id){
        purge();
        return rows.stream().filter(o->id==0||o.optLong("id")==id).map(o->new JSONObject(o.toString())).toList();
    }
    Path file(long id){return dir.resolve(id+".json");}
    synchronized long save(JSONObject row)throws Exception{return save(row,null);}
    synchronized long save(JSONObject row,List<Uri> originals)throws Exception{
        purge();
        long id=Math.max(System.currentTimeMillis(),rows.isEmpty()?0:rows.getFirst().getLong("id")+1);
        Path target=dir.resolve(String.valueOf(id));Files.createDirectories(target);
        JSONArray pages=row.getJSONArray("images");
        try{
            for(int i=0;i<pages.length();i++){
                Path copy=target.resolve(i+".png");
                Bitmap original=Bitmap.open(originals==null?Uri.parse(pages.getString(i)):originals.get(i),4096);
                ImageIO.write(original.image,"png",copy.toFile());
                pages.put(i,copy.toString());
            }
            row.put("uri",pages.getString(0)).put("id",id);
            Context.json(file(id),row);
        }catch(Exception ex){removeFiles(target);throw ex;}
        rows.addFirst(new JSONObject(row.toString()));
        while(rows.size()>100)remove(rows.getLast().getLong("id"));
        return id;
    }
    private void removeFiles(Path path)throws IOException{
        for(int i=0;i<5;i++)Files.deleteIfExists(path.resolve(i+".png"));
        Files.deleteIfExists(path);
    }
    synchronized void remove(long id)throws IOException{
        if(id<=0)return;
        Files.deleteIfExists(file(id));rows.removeIf(r->r.getLong("id")==id);
        removeFiles(dir.resolve(String.valueOf(id)));
    }
    synchronized void clear()throws IOException{for(var r:read(0))remove(r.getLong("id"));}
    synchronized JSONObject update(long id,java.util.function.Consumer<JSONObject> action){
        var row=read(id).get(0);action.accept(row);Context.json(file(id),row);
        rows.replaceAll(r->r.getLong("id")==id?row:r);return row;
    }
    synchronized JSONObject append(long id,String topic,JSONObject turn){return update(id,r->TaskFlow.append(r,topic,turn));}
    synchronized void rate(long id,boolean review,int n,int value){
        update(id,r->r.getJSONArray(review?"reviews":"runs").getJSONObject(n).put("rating",value));
    }
}
record Uri(Path file,byte[] bytes){
    Uri(Path file){this(file,null);}
    static Uri memory(byte[] bytes){return new Uri(Path.of("volatile-"+UUID.randomUUID()+".png"),bytes);}
    static Uri parse(String s){return new Uri(Path.of(s));}
    public String toString(){return file.toString();}
}
final class SystemClock{static long elapsedRealtime(){return System.nanoTime()/1000000L;}}
final class B64{
    static final int DEFAULT=0,NO_WRAP=2;
    static String encodeToString(byte[] b,int flags){return Base64.getEncoder().encodeToString(b);}
    static byte[] decode(String s,int flags){return Base64.getDecoder().decode(s);}
}
final class BitmapFactory{
    static Bitmap decodeByteArray(byte[] b,int start,int size){
        try{return new Bitmap(ImageIO.read(new ByteArrayInputStream(b,start,size)));}
        catch(IOException e){throw new UncheckedIOException(e);}
    }
}
final class Bitmap {
    enum CompressFormat{JPEG}
    enum Config{ARGB_8888}
    static Bitmap createBitmap(int[] pixels,int w,int h,Config format){
        var image=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        image.setRGB(0,0,w,h,pixels,0,w);
        return new Bitmap(image);
    }
    final BufferedImage image;
    Bitmap(BufferedImage img){image=Objects.requireNonNull(img);}
    int getWidth(){return image.getWidth();}
    int getHeight(){return image.getHeight();}
    static Bitmap open(Uri uri,int max)throws Exception{
        try(ImageInputStream stream=uri.bytes()==null?ImageIO.createImageInputStream(uri.file().toFile()):new javax.imageio.stream.MemoryCacheImageInputStream(new ByteArrayInputStream(uri.bytes()))){
            if(stream==null)throw new FileNotFoundException();
            var readers=ImageIO.getImageReaders(stream);
            if(!readers.hasNext())throw new Vision.Problem(Words.supportedFormatsArePngBmpAnd());
            ImageReader r=readers.next();
            try{
                r.setInput(stream);int w=r.getWidth(0),h=r.getHeight(0);
                if((long)w*h>80000000||Math.min(w,h)<1)throw new Vision.Problem(Words.checkImageSize());
                var spec=r.getDefaultReadParam();int n=Math.max(1,Math.max(w,h)/max);
                spec.setSourceSubsampling(n,n,0,0);Bitmap bmp=new Bitmap(r.read(0,spec));
                double scale=Math.min(1,max/(double)Math.max(bmp.getWidth(),bmp.getHeight()));
                return createScaledBitmap(bmp,Math.max(1,(int)(bmp.getWidth()*scale)),Math.max(1,(int)(bmp.getHeight()*scale)),true);
            }finally{r.dispose();}
        }
    }
    static Bitmap createBitmap(Bitmap b,int x,int y,int w,int h){return new Bitmap(b.image.getSubimage(x,y,w,h));}
    static Bitmap createScaledBitmap(Bitmap b,int w,int h,boolean smooth){
        BufferedImage img=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,smooth?RenderingHints.VALUE_INTERPOLATION_BICUBIC:RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(b.image,0,0,w,h,Color.WHITE,null);g.dispose();return new Bitmap(img);
    }
    void getPixels(int[] px,int start,int stride,int x,int y,int w,int h){image.getRGB(x,y,w,h,px,start,stride);}
    void recycle(){}
    boolean compress(CompressFormat type,int quality,OutputStream data){
        var writer=ImageIO.getImageWritersByFormatName("jpeg").next();
        try(var out=new MemoryCacheImageOutputStream(data)){
            writer.setOutput(out);var opts=writer.getDefaultWriteParam();
            opts.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);opts.setCompressionQuality(quality/100f);
            writer.write(null,new IIOImage(image,null,null),opts);return true;
        }catch(IOException ex){return false;}finally{writer.dispose();}
    }
}
final class Ocr {
    boolean locate;
    Map<String,int[]> regions=Map.of();
    String read(Context c,Bitmap b)throws Exception{
        ByteArrayOutputStream png=new ByteArrayOutputStream();
        ImageIO.write(b.image,"png",png);
        byte[] pixels=png.toByteArray();
        String first=recognize(c,b,pixels);
        if(c.config.study()&&QuizOcr.candidate(first)){
            String second=QuizOcr.read(Context.APP.resolve("ocr"),pixels,
                c.config.get("language",Words.defaultOcr()).equals("ru"));
            if(!second.isBlank()&&QuizOcr.use(first,second)){
                // Do not apply WinRT line positions to another engine's segmentation.
                regions=Map.of();
                return second;
            }
        }
        // Windows OCR can drop entire short lines (formula, choices) in small text.
        // Retry locally for clipped, unreadable or split-column text. Preserve the
        // original RGB upload and its coordinate system for any subsequent crops.
        boolean menu=TaskDetector.ambiguousMenu(first);
        boolean column=TaskDetector.detachedOptions(first);
        if(!TaskDetector.listScreen(first)&&Protection.risk(first).isEmpty()&&Math.max(b.getWidth(),b.getHeight())<=1500 && (TaskDetector.retryOcr(first)||TaskFlow.cut(first)||menu||column)){
            Bitmap large=column?Bitmap.createScaledBitmap(b,2*b.getWidth(),2*b.getHeight(),true):Prepared.contrast(b);
            Ocr retry=new Ocr();retry.locate=locate;
            try{
                String second=retry.recognize(c,large);
                if(TaskDetector.preferRetry(first,second)||menu&&TaskDetector.interfaceScreen(second)
                      ||column&&!TaskDetector.interfaceScreen(first)&&TaskDetector.likely(second)
                        &&!TaskFlow.cut(second)&&second.length()>first.length()
                      ||(TaskFlow.cut(first)||menu)&&second.lines().count()>first.lines().count()&&second.length()>first.length()
                      && !TaskDetector.interfaceScreen(first)){
                    for(int[] range:retry.regions.values()){range[0]=range[0]*b.getHeight()/large.getHeight();
                        range[1]=(range[1]*b.getHeight()+large.getHeight()-1)/large.getHeight();}
                    regions=retry.regions;
                    return second;
                }
            }catch(IOException|Vision.Problem ignored){ /* Keep the usable first pass. */ }
            finally{large.recycle();}
            // Large type can lose short options or merge adjacent letters at 2x.
            if(!menu&&!first.isBlank()&&TaskDetector.retryOcr(first)&&Protection.risk(first).isEmpty()){
                try{
                    if(first.matches("(?isu)[^\\n]{10,}\\n[а-дa-d6]\\)\\s*[\\p{L}\\d]{1,4}")){
                        Bitmap strip=optionStrip(b);
                        if(strip!=null){
                            String row=new Ocr().recognize(c,strip);
                            String joined=first.substring(0,first.indexOf('\n'))+"\n"+
                                row.replaceAll("(?iu)\\h+(?=[а-дa-d6]\\))","\n");
                            if(TaskDetector.preferRetry(first,joined)&&!TaskFlow.cut(joined)){
                                regions=Map.of();
                                return joined;
                            }
                        }
                    }else if(first.matches("(?su)\\p{L}{5,}\\s.*\\d.*")&&b.getWidth()>=400){
                        Bitmap small=Bitmap.createScaledBitmap(b,b.getWidth()*85/100,Math.max(1,b.getHeight()*85/100),true);
                        String third=retry.recognize(c,small);
                        if(TaskDetector.startsInstruction(third)&&TaskDetector.preferRetry(first,third)&&!TaskFlow.cut(third)){
                            for(int[] range:retry.regions.values()){
                                range[0]=range[0]*b.getHeight()/small.getHeight();
                                range[1]=(range[1]*b.getHeight()+small.getHeight()-1)/small.getHeight();
                            }
                            regions=retry.regions;
                            return third;
                        }
                    }
                }catch(IOException|Vision.Problem ignored){ /* Keep the original text. */ }
            }
        }
        return first;
    }
    // WinRT omits isolated one- or two-character answers. Read the aligned
    // options together on a temporary strip, retaining the original upload.
    static Bitmap optionStrip(Bitmap b){
        int w=b.getWidth(),h=b.getHeight(),top=-1,left=w,right=0;
        List<Rectangle> rows=new ArrayList<>();
        for(int y=0;y<=h;y++){
            boolean ink=false;
            if(y<h)for(int x=0;x<w;x++){
                int rgb=b.image.getRGB(x,y);
                if(((rgb>>16)&255)+((rgb>>8)&255)+(rgb&255)<480){
                    ink=true;left=Math.min(left,x);right=Math.max(right,x);
                }
            }
            if(ink&&top<0)top=y;
            if(!ink&&top>=0){
                if(y-top>=5)rows.add(new Rectangle(left,top,right-left+1,y-top));
                if(rows.size()>7)return null;
                top=-1;left=w;right=0;
            }
        }
        if(rows.size()<4)return null;
        Rectangle title=rows.remove(0),first=rows.get(0);
        int width=0,height=0;
        for(Rectangle row:rows){
            if(row.width*2>title.width||Math.abs(row.x-first.x)>first.height/2
                ||Math.abs(row.height-first.height)>first.height/2)return null;
            height=Math.max(height,row.height);
            width+=row.width;
        }
        int gap=height/2;
        width+=gap*(rows.size()+1);
        if(width>2000)return null;
        var strip=new BufferedImage(width,height+2*gap,BufferedImage.TYPE_INT_RGB);
        var g=strip.createGraphics();
        g.setColor(Color.WHITE);g.fillRect(0,0,width,strip.getHeight());
        int x=gap;
        for(Rectangle row:rows){
            g.drawImage(b.image.getSubimage(row.x,row.y,row.width,row.height),x,gap+(height-row.height)/2,null);
            x+=row.width+gap;
        }
        g.dispose();
        return Bitmap.createScaledBitmap(new Bitmap(strip),Math.min(3000,width*85/100),strip.getHeight()*85/100,true);
    }
    // WinRT sometimes emits "2)" after the text on the same visual row.
    // Pair only isolated labels with one nearby fragment to their right.
    static void joinLabels(List<String> text,List<int[]> boxes,int width){
        int tolerance=Math.max(3,Math.min(7,width/180));
        int labels=0;
        for(String line:text)if(line.matches("[1-9Зз]\\).*"))labels++;
        if(labels<2)return;
        for(int i=text.size()-1;i>=0;i--){
            if(!text.get(i).matches("[1-9Зз]\\)"))continue;
            int[] label=boxes.get(i);
            int match=-1;
            for(int j=0;j<boxes.size();j++){
                if(i==j||Math.abs(boxes.get(j)[1]-label[1])>tolerance)continue;
                int dx=boxes.get(j)[0]-label[0];
                if(match>=0||dx<5||dx>width/6||text.get(j).isBlank()
                        ||text.get(j).matches("(?:[0-9]+|[Зз])[.)].*")){
                    match=-1;break;
                }
                match=j;
            }
            // A column of consecutive labels followed by several text fragments
            // may be missing entries. Do not partially reorder such a block.
            if(match<0||Math.abs(match-i)!=1)continue;
            int keep=Math.min(i,match),drop=Math.max(i,match);
            text.set(keep,text.get(i)+" "+text.get(match));
            boxes.set(keep,label);
            text.remove(drop);boxes.remove(drop);
        }
    }
    private String recognize(Context c,Bitmap b)throws Exception{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        ImageIO.write(b.image,"png",bytes);
        return recognize(c,b,bytes.toByteArray());
    }
    private String recognize(Context c,Bitmap b,byte[] pixels)throws Exception{
        String data;
        try{data=new String(Context.pipe(pixels,"ocr",c.config.get("language",Words.defaultOcr())),StandardCharsets.UTF_8);}
        catch(IOException ex){
            // WinRT can fail on the first activation during memory pressure.
            Thread.sleep(350);
            try{data=new String(Context.pipe(pixels,"ocr",c.config.get("language",Words.defaultOcr())),StandardCharsets.UTF_8);}
            catch(IOException retry){throw new Vision.Problem(Words.ocrUnavailableCheckTheWindowsLanguage());}
        }
        // A question mark can resemble a digit in mathematical lines.
        // Require a second recognizer to agree on the entire left side before using its punctuation.
        Map<Integer,String> math=new HashMap<>();
        if(c.config.get("language",Words.defaultOcr()).equals("ru")&&data.matches("(?s).*=[ \\t]*[0-9]+\\s*(?:\\R.*|$)")){
            try{
                String other=new String(Context.pipe(pixels,"ocr","en-US"),StandardCharsets.UTF_8);
                for(String row:other.split("\\R")){
                    String[] item=row.split("\\t",3);
                    if(item.length==3)math.put(Integer.parseInt(item[1]),item[2].replaceAll("\\s+",""));
                }
            }catch(IOException ignored){}
        }
        List<String> text=new ArrayList<>();List<int[]> boxes=new ArrayList<>();
        for(String row:data.split("\\R")){
            String[] parts=row.split("\\t",3);
            if(parts.length!=3)continue;
            String line=parts[2].replaceAll("(?iu)^\\s*е\\s*с\\s*л\\s*и\\s*$","если")
                .replaceAll("(?<![\\p{L}])З(?=\\s*[+xх×=÷*/−-]\\s*\\d)","3")
                .replaceAll("(?<=\\d)\\s*[xх]\\s*(?=\\d)"," × ");
            String compact=line.replaceAll("\\s+","");
            if(compact.matches("[0-9.,()+×÷*/−-]{3,100}=\\d+")){
                int y=Integer.parseInt(parts[1]);
                String expression=compact.substring(0,compact.indexOf('='));
                if(math.entrySet().stream().anyMatch(m->Math.abs(m.getKey()-y)<6&&m.getValue().equals(expression+"=?")))
                    line=expression+" = ?";
            }
            text.add(line);boxes.add(new int[]{Integer.parseInt(parts[0]),Integer.parseInt(parts[1])});
        }
        joinLabels(text,boxes,b.getWidth());
        regions=locate?Regions.ranges(text,boxes,b.getWidth(),b.getHeight()):Map.of();
        return StudyRoute.repairNumbering(String.join("\n",text));
    }
    void close(){}
}
