// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.io.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;
import javax.swing.*;
import java.util.*;
import java.util.List;
import org.json.*;

final class SelfTest {
    private static Desktop window;
    private static final StringBuilder log=new StringBuilder();
    private static void verify(boolean value,String name){
        if(!value)throw new IllegalStateException(name);
        log.append("PASS ").append(name).append('\n');
    }
    static void run(){
        Path tmp=Path.of(System.getProperty("java.io.tmpdir"));
        int code=1;
        try{
            Path home=Files.createTempDirectory(tmp,"KadrSelfTest-");
            System.setProperty("kadr.home",home.toString());
            ImageIO.setUseCache(false);
            var ctx=new Context();
            String random=UUID.randomUUID().toString();
            ctx.config.save(Provider.OPENAI,Provider.OPENAI.endpoint,Review.LUNA,ctx.config.prompt(),random);
            verify(new Context().config.token().equals(random),"Windows DPAPI");
            var img=new BufferedImage(900,300,BufferedImage.TYPE_INT_RGB);
            var g=img.createGraphics();g.setColor(Color.WHITE);g.fillRect(0,0,900,300);
            g.setColor(Color.BLACK);g.setFont(new Font("Arial",Font.PLAIN,46));
            g.drawString("17 + 8 = ?",42,110);g.dispose();
            var file=home.resolve("question.png");ImageIO.write(img,"png",file.toFile());
            String ocr=new Ocr().read(ctx,new Bitmap(img));
            verify(ocr.contains("17")&&ocr.contains("8"),"OCR");
            var png=new ByteArrayOutputStream();
            ImageIO.write(img,"png",png);
            String local=QuizOcr.read(Context.APP.resolve("ocr"),png.toByteArray(),true);
            verify(local.contains("17")&&local.contains("8"),"Tesseract");
            verify(Semantic.vector(ctx,Words.localTest())!=null,"ONNX");
            try(var doc=new org.apache.pdfbox.pdmodel.PDDocument()){
                doc.addPage(new org.apache.pdfbox.pdmodel.PDPage());verify(doc.getNumberOfPages()==1,"PDF");
            }
            SwingUtilities.invokeAndWait(()->{
                try{
                    UI.theme(ctx.config);window=new Desktop(ctx,false);window.setUndecorated(true);window.setLocation(-15000,-15000);window.setVisible(true);
                    var area=UI.output();UI.render(area,"\\(\\frac{1}{2}\\)");
                    verify(area.getText().length()<5,"TeX");
                    verify(window.monitor.getSelectedItem()==MonitorSource.FOLDER,"Default source");
                    window.monitor.setSelectedItem(MonitorSource.CLIPBOARD);
                    verify(MonitorSource.get(new Context().config)==MonitorSource.CLIPBOARD,"Clipboard preference");
                    window.monitor.setSelectedItem(MonitorSource.BOTH);
                    verify(MonitorSource.get(new Context().config)==MonitorSource.BOTH,"Combined preference");
                    window.offline.doClick();window.addPath(file);window.solve.doClick();
                }catch(Exception e){throw new RuntimeException(e);}
            });
            for(int i=0;i<150&&window.session.busy.get()>0;i++)Thread.sleep(100);
            SwingUtilities.invokeAndWait(()->verify(window.current!=null&&window.current.optString("answer").contains("25"),"Local solver and desktop"));
            verify(new Context().history.read(0).size()==1,"History");
            code=0;
        }catch(Throwable e){
            StringWriter w=new StringWriter();e.printStackTrace(new PrintWriter(w));log.append(w);
        }finally{
            try{if(window!=null)SwingUtilities.invokeAndWait(window::closeApp);}catch(Exception ignored){}
            try{Files.writeString(tmp.resolve("Kadr-self-test.txt"),log);}catch(IOException ignored){}
            System.exit(code);
        }
    }
}
