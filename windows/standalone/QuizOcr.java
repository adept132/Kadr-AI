// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;

/** Local second pass for numbered quizzes. Keep the source pixels out of temporary files. */
final class QuizOcr {
    private static final Pattern QUESTION=Pattern.compile("(?m)^\\h*(?:№\\h*)?\\d{1,3}\\.\\h+\\S");
    private static final Pattern ANSWER=Pattern.compile("(?imu)^\\h*[1-9a-fа-е]\\h*\\)\\h*\\S");
    static boolean candidate(String text){
        return QUESTION.matcher(text).results().limit(2).count()==2
            && ANSWER.matcher(text).results().limit(2).count()==2
            && !TaskDetector.listScreen(text)&&Protection.risk(text).isEmpty();
    }

    static boolean use(String first,String second){
        // Never hide a sensitive-data match from the privacy check.
        if(!Protection.risk(second).isEmpty())return true;
        return second.length()*4L>=first.length()*3L
            && QUESTION.matcher(second).results().count()>=QUESTION.matcher(first).results().count()
            && ANSWER.matcher(second).results().count()>=ANSWER.matcher(first).results().count()
            && (!TaskDetector.likely(first)||TaskDetector.likely(second))
            && (TaskFlow.cut(first)||!TaskFlow.cut(second));
    }

    static String read(Path dir,byte[] png,boolean russian)throws InterruptedException{
        Path exe=dir.resolve("tesseract.exe");
        if(!Files.isRegularFile(exe))return "";
        ProcessBuilder command=new ProcessBuilder(exe.toString(),"stdin","stdout","--tessdata-dir",".",
                "-l",russian?"rus+eng":"eng+rus","--psm","3","-c","classify_enable_learning=0");
        command.directory(dir.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
        command.environment().put("OMP_THREAD_LIMIT","1");
        // Both directions can block. Enforce a deadline even if the process stops reading.
        try{
            Process process=command.start();
            ExecutorService io=Executors.newFixedThreadPool(2);
            try{
                var input=io.submit(()->{
                    try(var out=process.getOutputStream()){out.write(png);}
                    return null;
                });
                var output=io.submit(()->{
                    try(var in=process.getInputStream()){return in.readNBytes(1024*1024);}
                });
                if(!process.waitFor(12,TimeUnit.SECONDS)||process.exitValue()!=0)return "";
                input.get(1,TimeUnit.SECONDS);
                byte[] data=output.get(1,TimeUnit.SECONDS);
                if(data.length==1024*1024)return "";
                return StudyRoute.repairNumbering(new String(data,StandardCharsets.UTF_8).replace("\r","").trim());
            }finally{
                process.destroyForcibly();
                io.shutdownNow();
            }
        }catch(IOException|ExecutionException|TimeoutException unavailable){return "";}
    }
}
