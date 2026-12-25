// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.util.Xml;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.xmlpull.v1.XmlPullParser;

final class Office {
    interface Page { int write(String text,int n) throws Exception; }
    static int parse(InputStream in,boolean slides,Page out) throws Exception {
        TreeMap<Integer,byte[]> pages=new TreeMap<>();
        List<String> strings=new ArrayList<>();
        int left=24*1024*1024,entries=0;
        try(ZipInputStream zip=new ZipInputStream(in)) {
            for(ZipEntry e;(e=zip.getNextEntry())!=null;) {
                if(++entries>4000) throw new IOException();
                String key=e.getName();
                boolean shared=!slides && key.equals("xl/sharedStrings.xml");
                String prefix=slides?"ppt/slides/slide":"xl/worksheets/sheet";
                if(shared || key.matches(prefix+"[1-9][0-9]{0,5}\\.xml")) {
                    byte[] data=Library.read(zip,Math.min(left,8000000));
                    left-=data.length;
                    if(shared) xml(data,strings,true);
                    else pages.put(Integer.parseInt(key.substring(prefix.length(),key.length()-4)),data);
                    if(pages.size()>300) throw new IOException();
                } else {
                    byte[] buf=new byte[16384];
                    for(int n;(n=zip.read(buf))!=-1;) if((left-=n)<0) throw new IOException();
                }
            }
        }
        int count=0;
        for(Map.Entry<Integer,byte[]> page:pages.entrySet()){
            String text=xml(page.getValue(),strings,false);
            if(text.length()>2000000 || count+text.length()/1100>5000) throw new IOException();
            count+=out.write(text,page.getKey());
        }
        return count;
    }

    private static String xml(byte[] bytes,List<String> strings,boolean shared) throws Exception {
        XmlPullParser x=Xml.newPullParser();
        x.setInput(new ByteArrayInputStream(bytes),"UTF-8");
        StringBuilder b=new StringBuilder();
        boolean ref=false;
        for(int t=x.nextToken();t!=XmlPullParser.END_DOCUMENT;t=x.nextToken()) {
            if(t==XmlPullParser.DOCDECL || b.length()>2000000 || strings.size()>150000) throw new IOException();
            String tag=x.getName();
            if(t==XmlPullParser.START_TAG) {
                if("c".equals(tag)) {
                    ref="s".equals(x.getAttributeValue(null,"t"));
                    String cell=x.getAttributeValue(null,"r");
                    if(cell!=null) b.append(cell).append(": ");
                } else if("t".equals(tag)) b.append(x.nextText());
                else if("f".equals(tag) && !x.getNamespace().contains("math")) b.append('=').append(x.nextText()).append(" → ");
                else if("v".equals(tag)) {
                    String value=x.nextText();
                    b.append(ref?strings.get(Integer.parseInt(value)):value);
                } else if("den".equals(tag)) b.append(" / ");
                else if("sup".equals(tag)) b.append('^');
            } else if(t==XmlPullParser.END_TAG) {
                if(shared && "si".equals(tag)){strings.add(b.toString());b.setLength(0);}
                if("row".equals(tag)||"p".equals(tag)) b.append('\n');
                if("c".equals(tag)||"tc".equals(tag)) b.append(" | ");
                if("c".equals(tag)) ref=false;
            }
        }
        return b.toString();
    }
}
