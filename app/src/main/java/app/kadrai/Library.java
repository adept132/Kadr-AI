// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.util.Xml;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;
import org.xmlpull.v1.XmlPullParser;

final class Library {
    static String[] modes() { return new String[]{Words.generalKnowledge(),Words.useMaterials(),Words.materialsOnly()}; }
    private final Context context;
    private final File directory;

    Library(Context context,String id) {
        if (!id.matches("[0-9a-f-]{36}")) throw new IllegalArgumentException();
        this.context=context;
        directory=new File(context.getNoBackupFilesDir(),"library/"+id);
    }

    static String name(Config config) { return config.get("subject."+config.subject(),""); }
    static String key(Config c,String field) { return "course."+c.subject()+"."+field; }

    List<File> files() {
        File[] list=directory.listFiles((d,n) -> n.endsWith(".jsonl"));
        if (list==null) return Collections.emptyList();
        Arrays.sort(list,Comparator.comparingLong(File::lastModified).reversed());
        return Arrays.asList(list);
    }

    static JSONObject info(File file) throws Exception {
        try (BufferedReader in = new BufferedReader(new FileReader(file))) {
            return new JSONObject(in.readLine());
        }
    }

    List<Search.Hit> search(String query) throws Exception {
        return search(query,Semantic.vector(context,query),false);
    }

    static String label(JSONObject info,int n) throws Exception {
        return info.getString("name")+info.optString("unit",info.getBoolean("pdf") ? Words.p() : Words.excerpt2())+n;
    }

    List<Search.Hit> search(String query,byte[] vector,boolean strict) throws Exception {
        Search search=new Search(query);
        for (File file : files()) {
            try (BufferedReader in=new BufferedReader(new FileReader(file))) {
                JSONObject info=new JSONObject(in.readLine());
                for (String line; (line=in.readLine())!=null;) {
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                    JSONObject block=new JSONObject(line);
                    double similarity=0;
                    if(vector!=null && block.has("v1"))
                        similarity=Semantic.cosine(vector,android.util.Base64.decode(block.getString("v1"),0));
                    search.add(label(info,block.getInt("n")),block.getString("text"),strict?Math.min(0.75,similarity):similarity);
                }
            }
        }
        return search.hits;
    }

    String page(String source) throws Exception {
        StringBuilder text=new StringBuilder();
        for(File f:files()) try(BufferedReader in=new BufferedReader(new FileReader(f))) {
            JSONObject meta=new JSONObject(in.readLine());
            if(!source.startsWith(meta.getString("name")+" · ")) continue;
            for(String line;(line=in.readLine())!=null;) {
                JSONObject block=new JSONObject(line);
                if(label(meta,block.getInt("n")).equals(source)) {
                    String part=block.getString("text");
                    int len=text.length();
                    if(len>=120 && part.startsWith(text.substring(len-120))) text.append(part.substring(120));
                    else text.append(part);
                    if(text.length()>60000) return text.substring(0,60000)+"…";
                }
            }
            if(text.length()>0) return text.toString();
        }
        return Words.excerptUnavailableTheMaterialMayHave();
    }

    private String title(Uri uri) {
        try (Cursor cursor=context.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if (cursor!=null && cursor.moveToFirst() && !cursor.isNull(0))
                return cursor.getString(0).replaceAll("[\\p{Cntrl}]"," ");
        }
        return Words.material();
    }

    static byte[] read(InputStream stream,int max) throws Exception {
        if (stream==null) throw new IOException();
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        byte[] buf=new byte[16384];
        for (int n;(n=stream.read(buf))!=-1;) {
            if (data.size()+n>max) throw new Vision.Problem(Words.fileTooLarge());
            data.write(buf,0,n);
        }
        return data.toByteArray();
    }

    static String docx(InputStream stream) throws Exception {
        ZipInputStream zip=new ZipInputStream(stream);
        long skipped=0;
        for (ZipEntry e;(e=zip.getNextEntry())!=null;) {
            if (!"word/document.xml".equals(e.getName())) {
                byte[] buffer=new byte[16384];
                for (int n;(n=zip.read(buffer))!=-1;) {
                    if ((skipped+=n)>40*1024*1024) throw new Vision.Problem(Words.docxTooLarge());
                }
                continue;
            }
            byte[] xml=read(zip,8*1024*1024);
            XmlPullParser parser=Xml.newPullParser();
            parser.setInput(new ByteArrayInputStream(xml),"UTF-8");
            StringBuilder b=new StringBuilder();
            for (int t=parser.nextToken();t!=XmlPullParser.END_DOCUMENT;t=parser.nextToken()) {
                if (t==XmlPullParser.DOCDECL) throw new IOException();
                if(t==XmlPullParser.START_TAG && "den".equals(parser.getName())) b.append(" / ");
                if(t==XmlPullParser.START_TAG && "sup".equals(parser.getName())) b.append("^");
                if(t==XmlPullParser.END_TAG && "tc".equals(parser.getName())) b.append(" | ");
                if (t==XmlPullParser.START_TAG && "t".equals(parser.getName())) b.append(parser.nextText());
                if (t==XmlPullParser.END_TAG && ("p".equals(parser.getName()) || "tab".equals(parser.getName()))) b.append('\n');
            }
            return b.toString();
        }
        throw new Vision.Problem(Words.noDocumentTextInDocx());
    }

    private int blocks(Writer out,String text,int page) throws Exception {
        text=text.replace('\u0000',' ').replaceAll("[ \\t]+"," ").trim();
        int count=0;
        for (int pos=0;pos<text.length();) {
            int end=Math.min(text.length(),pos+1250);
            if (end<text.length() && text.lastIndexOf(' ',end)>pos+950) end=text.lastIndexOf(' ',end);
            ++count;
            if(Thread.currentThread().isInterrupted()) throw new InterruptedException();
            String part=text.substring(pos,end);
            JSONObject block=new JSONObject().put("n",page==0 ? count : page).put("text",part);
            byte[] v=Semantic.vector(context,part);
            if(v!=null) block.put("v1",android.util.Base64.encodeToString(v,android.util.Base64.NO_WRAP));
            out.write(block.toString());
            out.write("\n");
            if (end==text.length()) break;
            pos=end-120;
        }
        return count;
    }

    private int pdf(File copy,Writer out,java.util.function.Consumer<String> progress) throws Exception {
        int count=0;
        try (ParcelFileDescriptor fd=ParcelFileDescriptor.open(copy,ParcelFileDescriptor.MODE_READ_ONLY);
             PdfRenderer renderer=new PdfRenderer(fd); Ocr ocr=new Ocr()) {
            if (renderer.getPageCount()>300) throw new Vision.Problem(Words.splitThePdfIntoPartsOf2());
            for (int i=0;i<renderer.getPageCount();i++) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                progress.accept(Words.page()+(i+1)+Words.of()+renderer.getPageCount());
                try (PdfRenderer.Page page=renderer.openPage(i)) {
                    StringBuilder b=new StringBuilder();
                    if (Build.VERSION.SDK_INT>=35) {
                        for (android.graphics.pdf.content.PdfPageTextContent part : page.getTextContents())
                            b.append(part.getText()).append('\n');
                    }
                    if (b.toString().trim().length()<12) {
                        float scale=2000f/Math.max(page.getWidth(),page.getHeight());
                        Bitmap bm=Bitmap.createBitmap(Math.max(1,Math.round(page.getWidth()*scale)),
                            Math.max(1,Math.round(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                        try {
                            bm.eraseColor(Color.WHITE);
                            page.render(bm,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                            String text=ocr.read(context,bm);
                            if (text.length()>b.length()) { b.setLength(0); b.append(text); }
                        } finally { bm.recycle(); }
                    }
                    count+=blocks(out,b.toString(),i+1);
                    if (count>5000) throw new Vision.Problem(Words.tooMuchTextSplitThePdf());
                }
            }
        }
        return count;
    }

    int add(Uri uri,java.util.function.Consumer<String> progress) throws Exception {
        String name=title(uri);
        String ext=name.toLowerCase(Locale.ROOT);
        boolean slides=ext.endsWith(".pptx"), sheets=ext.endsWith(".xlsx");
        boolean pdf=ext.endsWith(".pdf") || "application/pdf".equals(context.getContentResolver().getType(uri));
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException();
        if (files().size()>=40) throw new Vision.Problem(Words.thisSubjectAlreadyHas40Files());
        File temp=File.createTempFile("import",".tmp",directory);
        try {
            int count;
            try (Writer out=new BufferedWriter(new FileWriter(temp));
                 InputStream stream=context.getContentResolver().openInputStream(uri)) {
                out.write(new JSONObject().put("name",name).put("pdf",pdf).put("unit",slides?Words.slide():sheets?Words.sheet():null).toString()+"\n");
                if(slides || sheets) {
                    count=Office.parse(stream,slides,(text,n)->{
                        progress.accept((slides?Words.slide2():Words.sheet2())+n);
                        return blocks(out,text,n);
                    });
                } else if (pdf) {
                    File copy=File.createTempFile("pages",".pdf",context.getCacheDir());
                    try {
                        try (OutputStream dest=new FileOutputStream(copy)) {
                            byte[] buf=new byte[32768];
                            int total=0;
                            for (int n;(n=stream.read(buf))!=-1;) {
                                if ((total+=n)>40*1024*1024) throw new Vision.Problem(Words.pdfLargerThan40Mb());
                                dest.write(buf,0,n);
                            }
                        }
                        count=pdf(copy,out,progress);
                    } finally { copy.delete(); }
                } else {
                    String text=ext.endsWith(".docx") ? docx(stream) : new String(read(stream,2*1024*1024),"UTF-8");
                    if (text.indexOf('\0')>=0 || text.contains("\uFFFD")) throw new Vision.Problem(Words.selectUtf8TextDocxOr());
                    count=blocks(out,text,0);
                }
            }
            if (count==0) throw new Vision.Problem(Words.noReadableTextFound());
            if (!temp.renameTo(new File(directory,UUID.randomUUID()+".jsonl"))) throw new IOException();
            return count;
        } finally { temp.delete(); }
    }
}
