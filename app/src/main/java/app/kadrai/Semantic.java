// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import ai.onnxruntime.*;
import android.content.Context;
import java.io.*;
import java.util.*;
import java.util.regex.*;

final class Semantic {
    private static Semantic instance;
    private static boolean unavailable;
    private final OrtEnvironment env=OrtEnvironment.getEnvironment();
    private final OrtSession session;
    private final Map<String,Integer> vocab=new HashMap<>();
    private static final Pattern WORD=Pattern.compile("[\\p{L}\\p{M}\\p{N}]+|[^\\s]");
    private Semantic(Context c) throws Exception {
        try (BufferedReader r=new BufferedReader(new InputStreamReader(c.getAssets().open("vocab.txt"),"UTF-8"))) {
            int i=0;
            for(String line;(line=r.readLine())!=null;) vocab.put(line,i++);
        }
        try(InputStream in=c.getAssets().open("model.onnx"); OrtSession.SessionOptions opts=new OrtSession.SessionOptions()) {
            opts.setIntraOpNumThreads(2);
            opts.setInterOpNumThreads(1);
            session=env.createSession(Library.read(in,16000000),opts);
        }
    }

    private long[] tokens(String text) {
        long[] ids=new long[192];
        ids[0]=2;
        int n=1;
        Matcher words=WORD.matcher(text);
        while(words.find() && n<191) {
            String w=words.group();
            if(w.length()>100){ids[n++]=1;continue;}
            int start=n;
            for(int i=0;i<w.length() && n<191;) {
                int j=w.length();
                Integer id=null;
                for(;j>i;j--) {
                    id=vocab.get((i==0?"":"##")+w.substring(i,j));
                    if(id!=null) break;
                }
                if(id==null){n=start;ids[n++]=1;break;}
                ids[n++]=id;
                i=j;
            }
        }
        ids[n++]=3;
        return Arrays.copyOf(ids,n);
    }

    private byte[] encode(String text) throws Exception {
        long[] ids=tokens(text),mask=new long[ids.length];
        Arrays.fill(mask,1);
        try(OnnxTensor tokens=OnnxTensor.createTensor(env,new long[][]{ids});
            OnnxTensor attention=OnnxTensor.createTensor(env,new long[][]{mask});
            OnnxTensor types=OnnxTensor.createTensor(env,new long[1][ids.length])) {
            Map<String,OnnxTensor> inputs=new HashMap<>();
            inputs.put("input_ids",tokens);
            inputs.put("attention_mask",attention);
            if(session.getInputNames().contains("token_type_ids")) inputs.put("token_type_ids",types);
            try(OrtSession.Result result=session.run(inputs)) {
                Object output=result.get(0).getValue();
                float[] vector=output instanceof float[][][] ? ((float[][][])output)[0][0] : ((float[][])output)[0];
                float max=0;
                for(float x:vector) max=Math.max(max,Math.abs(x));
                if(!(max>0)) return null;
                byte[] compressed=new byte[vector.length];
                for(int i=0;i<vector.length;i++) compressed[i]=(byte)Math.round(127*vector[i]/max);
                return compressed;
            }
        }
    }

    static synchronized byte[] vector(Context c,String text) {
        if(unavailable || text.trim().isEmpty()) return null;
        try {
            if(instance==null) instance=new Semantic(c);
            return instance.encode(text);
        } catch(Exception | LinkageError e) {
            unavailable=true;
            return null;
        }
    }
    static double cosine(byte[] a,byte[] b) {
        if(a==null || b==null || a.length!=b.length) return 0;
        double aa=0,bb=0,ab=0;
        for(int i=0;i<a.length;i++){aa+=a[i]*a[i];bb+=b[i]*b[i];ab+=a[i]*b[i];}
        return aa*bb==0 ? 0 : ab/Math.sqrt(aa*bb);
    }
}
