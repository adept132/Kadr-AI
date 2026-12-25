// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;

public class QuizTest {
    static final String[] options={
        "возможность параметризации отчетов (параметризованные notebooks)",
        "только написание кода без комментариев",
        "публикацию в формате HTML или PDF с помощью nbconvert",
        "отсутствие возможности повторного воспроизведения",
        "сохранение кода, результатов и визуализаций в одном документе"};
    static BufferedImage quiz(int scale){
        var img=new BufferedImage(560*scale,227*scale,BufferedImage.TYPE_INT_RGB);
        var g=img.createGraphics();
        g.setColor(new Color(245,246,250));g.fillRect(0,0,img.getWidth(),img.getHeight());
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.scale(scale,scale);
        g.setFont(new Font("Arial",0,14));g.setColor(new Color(15,33,57));
        g.drawString("Автоматизация отчета с помощью Jupyter Notebook включает:",18,35);
        for(int i=0;i<5;i++){
            int y=80+24*i;
            g.setColor(Color.GRAY);g.drawRect(28,y-10,11,11);g.setColor(new Color(15,33,57));
            g.drawString("abcde".charAt(i)+".",47,y);g.drawString(options[i],71,y);
        }
        g.dispose();return img;
    }
    public static void main(String[] args)throws Exception{
        var fragments=new java.util.ArrayList<>(java.util.List.of("1) А","Б","2)","3)","В","4)"));
        var boxes=new java.util.ArrayList<int[]>(java.util.List.of(new int[]{40,10},new int[]{70,39},new int[]{40,40},
                new int[]{40,70},new int[]{70,71},new int[]{40,100}));
        Ocr.joinLabels(fragments,boxes,900);
        assert fragments.equals(java.util.List.of("1) А","2) Б","3) В","4)"))&&boxes.size()==4;
        assert boxes.get(1)[0]==40&&boxes.get(2)[1]==70;
        fragments.add("Вторая колонка");boxes.add(new int[]{500,101});
        Ocr.joinLabels(fragments,boxes,900);
        assert fragments.get(3).equals("4)");
        fragments=new java.util.ArrayList<>(java.util.List.of("1)","2)","5)","[в].","[ж]."));
        boxes=new java.util.ArrayList<>(java.util.List.of(new int[]{42,802},new int[]{42,827},new int[]{42,902},
                new int[]{70,801},new int[]{70,826}));
        Ocr.joinLabels(fragments,boxes,900);
        assert fragments.equals(java.util.List.of("1)","2)","5)","[в].","[ж]."));
        System.setProperty("kadr.home",Files.createTempDirectory("quiz-").toString());
        var ctx=new Context();
        String batch="1. What is the capital of France?\n1) Paris\n2) Rome\n2. What is the capital of Italy?\n1) Paris\n2) Rome";
        assert QuizOcr.candidate(batch);
        assert !QuizOcr.candidate(batch.substring(0,batch.indexOf("2. What")));
        assert !QuizOcr.candidate(batch+"\nOTP: 123456");
        assert !QuizOcr.use(batch,batch.substring(0,40));
        assert !QuizOcr.use(batch,batch.replace(") ",")\n"));
        assert !QuizOcr.use(batch,batch.replace("2. What","What"));
        assert !QuizOcr.use(batch,batch.replace("1) Paris","1)\nParis"));
        assert QuizOcr.use(batch,batch);
        assert QuizOcr.use(batch,"OTP: 123456");
        assert QuizOcr.read(Context.HOME.resolve("absent"),new byte[0],true).isEmpty();
        System.out.println("PASS quiz OCR fallback, sensitive data and detached labels");
        var radios=new BufferedImage(450,120,BufferedImage.TYPE_INT_RGB);
        var rg=radios.createGraphics();
        rg.setColor(Color.WHITE);rg.fillRect(0,0,450,120);
        rg.setColor(Color.BLACK);rg.drawOval(20,20,17,17);rg.drawOval(20,68,17,17);rg.dispose();
        assert Protection.solution(Words.demoIntegral()).contains("3x⁴ + C");
        assert Prepared.controls(new Bitmap(radios))==2;
        assert TaskFlow.continuation("Основные виды ресурсов включают:\nЗемля\nТруд","Капитал\nПредпринимательство",2);
        var options=new BufferedImage(400,200,BufferedImage.TYPE_INT_RGB);
        var pen=options.createGraphics();
        pen.setColor(Color.WHITE);
        pen.setFont(new Font("Arial",Font.PLAIN,18));
        pen.drawString("Choose the correct option:",10,25);
        pen.drawString("a) First item",10,65);
        pen.drawString("b) Second item",10,105);
        pen.drawString("c)",10,145);
        assert Prepared.plainOptions(new Bitmap(options))==-1;
        pen.drawString("Third item",48,145);
        assert Prepared.plainOptions(new Bitmap(options))>=0;
        pen.dispose();
        var decision=new History.Attempt(Uri.parse("synthetic.png"),1,0);
        decision.collected="Choose the symbol:\na.\nb.\nc.\nd.";
        decision.controls=4;
        decision.filledRows=true;
        assert !decision.incomplete();
        decision.filledRows=false;
        decision.emptyTail=true;
        assert decision.incomplete()&&decision.pause()==45000;
        assert TaskFlow.optionTail("c) X\nd) Y")&&!TaskFlow.optionTail("Music Library");
        var page=new BufferedImage(480,270,BufferedImage.TYPE_INT_RGB);
        var g=page.createGraphics();
        g.setColor(Color.WHITE);g.fillRect(0,0,480,270);g.setColor(Color.BLACK);
        g.setFont(new Font("Arial",Font.PLAIN,26));
        g.drawString("Обозначение единицы длины",16,42);
        for(int i=0;i<4;i++)g.drawString(new String[]{"а) м","б) кг","в) с","г) Н"}[i],16,94+i*42);
        Bitmap strip=Ocr.optionStrip(new Bitmap(page));
        assert strip!=null&&strip.getWidth()>strip.getHeight();
        g.fillRect(155,75,278,14);
        assert Ocr.optionStrip(new Bitmap(page))==null;
        g.dispose();
        System.out.println("PASS short options and rejection of long rows");
        for(int scale:new int[]{1,2}){
            String text=new Ocr().read(ctx,new Bitmap(quiz(scale)));
            assert TaskDetector.likely(text)&&!TaskFlow.cut(text):text;
            System.out.println("PASS checkbox OCR at "+scale+"x, accepted without waiting");
        }
    }
}
