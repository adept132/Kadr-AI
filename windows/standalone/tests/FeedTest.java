// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.io.*;
import javax.imageio.ImageIO;

public class FeedTest {
    public static void main(String[] args)throws Exception{
        var dir=Path.of(args[0]);
        if(!dir.getFileName().toString().startsWith("clipboard-test-")||
           !Files.isSameFile(Context.APP,dir)||Files.mismatch(dir.resolve("Native.exe"),Path.of(args[1]))!=-1)
            throw new IllegalStateException("Synthetic source required");
        var images=new ArrayList<byte[]>();var warnings=new ArrayList<String>();
        var lost=new CountDownLatch(1);
        try(var feed=new WindowsFeed()){
            feed.listen(images::add,warnings::add,lost::countDown);
            assert lost.await(7,TimeUnit.SECONDS);
            assert images.size()==2&&warnings.size()==1&&warnings.get(0).contains("занят");
            var bitmap=ImageIO.read(new ByteArrayInputStream(images.get(0)));
            var png=ImageIO.read(new ByteArrayInputStream(images.get(1)));
            assert bitmap.getWidth()==320&&bitmap.getHeight()==140;
            assert png.getWidth()==410&&png.getHeight()==170;
        }
        System.out.println("PASS WindowsFeed + synthetic Win32 input, startup, text ignored, HBITMAP, PNG, contention, EOF");
    }
}
