// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import java.nio.file.*;
import java.util.Locale;
import javax.imageio.*;
import javax.imageio.metadata.*;
import javax.swing.*;
import org.json.JSONObject;

/** Render an offline demo from Swing widgets. Never load the user's profile. */
public final class Demo {
    static void render(boolean en) throws Exception {
        System.setProperty("kadr.home",Files.createTempDirectory("kadr-demo-").toString());
        Words.select(en?2:1,Locale.ROOT);
        var c=new Context();
        c.config.prefs.edit().putInt("uiLanguage",en?2:1).putBoolean("local",false).apply();
        var f=Context.HOME.resolve("example.png");
        var page=new java.awt.image.BufferedImage(1040,442,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var pen=page.createGraphics();
        pen.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        pen.setColor(java.awt.Color.WHITE);pen.fillRect(0,0,1040,442);
        pen.setColor(new java.awt.Color(0x006a5c));
        pen.setFont(new java.awt.Font("Segoe UI",java.awt.Font.BOLD,34));
        pen.drawString(en?"ECONOMETRICS":"ЭКОНОМЕТРИКА",48,66);
        pen.setColor(new java.awt.Color(0x142e37));
        pen.setFont(new java.awt.Font("Segoe UI",java.awt.Font.PLAIN,40));
        pen.drawString(en?"Simple OLS regression with an intercept":"Парная МНК-регрессия с константой",48,140);
        pen.drawString(en?"r = −0.75,   sₓ = 4,   sᵧ = 12":"r = −0,75,   sₓ = 4,   sᵧ = 12",48,206);
        pen.drawString(en?"1. Find the slope of y on x.":"1. Найдите наклон регрессии y на x.",48,314);
        pen.drawString(en?"2. What share of variance does it explain?":"2. Какую долю дисперсии y объясняет модель?",48,380);
        pen.dispose();
        ImageIO.write(page,"png",f.toFile());
        UI.theme(c.config);
        var app=new Desktop(c,false);
        app.setUndecorated(true);app.setLocation(-12000,-12000);
        app.setSize(1200,920);app.setVisible(true);app.validate();app.arrange(false);
        var writer=ImageIO.getImageWritersByFormatName("gif").next();
        try(var out=ImageIO.createImageOutputStream(new java.io.File(en?"demo-en.gif":"demo.gif"))){
            writer.setOutput(out);writer.prepareWriteSequence(null);
            var sample=new JSONObject().put("images",new org.json.JSONArray().put(f.toString())).put("time",System.currentTimeMillis())
                .put("answer",en?"Answers\n1) −2.25\n2) 56.25%\n\nExplanations\n1) b = r · sᵧ / sₓ = −0.75 · 12 / 4 = −2.25\n2) R² = r² = 0.5625":"Ответы\n1) −2,25\n2) 56,25%\n\nПояснения\n1) b = r · sᵧ / sₓ = −0,75 · 12 / 4 = −2,25\n2) R² = r² = 0,5625")
                .put("local",false).put("model",en?"Example":"Пример");
            for(int i=0;i<4;i++){
                if(i==1)app.addPath(f);
                if(i==2)app.show(sample,false);
                if(i==3){
                    TaskFlow.append(sample,"2",new JSONObject().put("q",en?"Does this prove causation?":"Значит, x влияет на y?").put("a",en?"No. R² measures fit. A third factor could affect both x and y.":"Нет. R² показывает качество подгонки. На x и y может влиять общая причина.").put("model",en?"Example":"Пример"));
                    app.show(sample,false);app.topic.setSelectedItem("2");
                }
                app.status(en?"Offline demo · example answers":"Демонстрация без сети · примеры ответов");
                app.validate();
                if(i==3)app.conversation.getVerticalScrollBar().setValue(Integer.MAX_VALUE);
                var frame=new java.awt.image.BufferedImage(1200,920,java.awt.image.BufferedImage.TYPE_INT_RGB);
                var g=frame.createGraphics();app.printAll(g);g.dispose();
                var md=writer.getDefaultImageMetadata(new ImageTypeSpecifier(frame),null);
                String format=md.getNativeMetadataFormatName();
                var root=(IIOMetadataNode)md.getAsTree(format);
                var ctrl=(IIOMetadataNode)root.getElementsByTagName("GraphicControlExtension").item(0);
                ctrl.setAttribute("delayTime",new String[]{"75","280","360","420"}[i]);
                md.setFromTree(format,root);
                writer.writeToSequence(new IIOImage(frame,null,md),null);
                if(i==3)ImageIO.write(frame,"png",new java.io.File(en?"preview-en.png":"preview.png"));
            }
            writer.endWriteSequence();
        }finally{writer.dispose();app.dispose();}
    }
    public static void main(String[] args)throws Exception{
        SwingUtilities.invokeAndWait(()->{try{render(args[0].equals("en"));}catch(Exception e){throw new RuntimeException(e);}});
        System.exit(0);
    }
}
