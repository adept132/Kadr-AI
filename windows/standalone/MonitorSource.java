// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.io.*;
import java.util.concurrent.*;
import java.util.function.*;

enum MonitorSource {
    FOLDER(true,false),
    CLIPBOARD(false,true),
    BOTH(true,true);
    final boolean folder,clipboard;
    MonitorSource(boolean folder,boolean clipboard){
        this.folder=folder;this.clipboard=clipboard;
    }
    static MonitorSource get(Config c){
        try{return valueOf(c.get("monitorSource","FOLDER"));}
        catch(IllegalArgumentException ex){return FOLDER;}
    }
    public String toString(){return this==FOLDER?Words.folder():this==CLIPBOARD?Words.clipboard():Words.folderAndClipboard();}
}

interface ClipboardFeed extends AutoCloseable {
    void listen(Consumer<byte[]> image,Consumer<String> warning,Runnable disconnected)throws Exception;
    void close();
}

final class WindowsFeed implements ClipboardFeed {
    private volatile Process process;
    private volatile boolean closed;
    static final int MAX=32*1024*1024;
    static int length(DataInputStream stream)throws IOException{
        return Integer.reverseBytes(stream.readInt());
    }
    static void receive(DataInputStream stream,Consumer<byte[]> image,Consumer<String> warning)throws IOException{
        int n=length(stream);
        if(n==-1){warning.accept(Words.clipboardInUseCopyTheImage());return;}
        if(n==-2){warning.accept(Words.couldNotReadClipboardImageTry());return;}
        if(n<=0||n>MAX)throw new IOException("frame length");
        byte[] bytes=new byte[n];stream.readFully(bytes);image.accept(bytes);
    }
    public void listen(Consumer<byte[]> image,Consumer<String> warning,Runnable disconnected)throws Exception{
        process=Context.helper("watch-clipboard");
        var ready=new CompletableFuture<Void>();
        var thread=new Thread(()->{
            try(var stream=new DataInputStream(new BufferedInputStream(process.getInputStream()))){
                if(length(stream)!=0)throw new IOException("initialization");
                ready.complete(null);
                while(!closed)receive(stream,image,warning);
            }catch(Exception ex){
                if(!ready.completeExceptionally(ex)&&!closed)disconnected.run();
            }
        },"Kadr clipboard");
        thread.setDaemon(true);thread.start();
        try{ready.get(4,TimeUnit.SECONDS);}
        catch(Exception ex){close();throw new Vision.Problem(Words.couldNotStartClipboardMonitoringCheck());}
    }
    public void close(){
        closed=true;
        if(process!=null)process.destroyForcibly();
    }
}
