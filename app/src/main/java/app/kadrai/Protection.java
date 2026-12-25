// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.net.Uri;
import android.graphics.Bitmap;
import java.util.*;
import java.util.regex.*;
import org.json.JSONObject;

final class Protection {
    static String[] periods() { return new String[]{Words.last100EntriesOnly(),Words.text1Day(),Words.text7Days(),Words.text30Days(),Words.text90Days()}; }
    static final int[] DAYS={0,1,7,30,90};
    static int period(Config c){for(int i=1;i<DAYS.length;i++)if(DAYS[i]==c.keepDays())return i;return 0;}
    static String policy() { return Words.privateModeStopsSavingNewAnswers(); }
    static String rule() { return Words.ocrChecksForCardNumbersSign(); }
    private static final Pattern SECRET=Pattern.compile("(?iu)(?:\\b(?:sk|ghp|github_pat|xox[baprs])[-_][\\w-]{12,}|\\b(?:пароль|password|passcode|api[ _-]?key|токен|api[ -]?ключ)\\s*[:=]\\s*\\S{3,}|bearer\\s+[\\w.-]{10,})");
    private static final Pattern CODE=Pattern.compile("(?iu)\\b(?:cvv2?|cvc2?|otp|pin|пин(?:-код)?|код (?:подтверждения|входа|из смс|для входа|доступа)|verification code|one.time code)\\D{0,12}\\d{3,8}\\b|\\b\\d{4,8}\\s*[-–—:]?\\s*(?:ваш код|код входа|код подтверждения)");
    private static final Pattern CARD=Pattern.compile("(?<!\\d)(?:\\d[ \\u00a0-]?){12,18}\\d(?!\\d)");
    // Some OCR engines omit a whole row of repeated digits. Detect a row
    // with four aligned groups of four glyphs even when no text was returned.
    static boolean cardRow(Bitmap source){
        int w=source.getWidth(),h=source.getHeight();
        if(w<130||h<12)return false;
        int[] pixels=new int[w],density=new int[w];
        int top=-1;
        for(int y=0;y<=h;y++){
            boolean ink=false;
            if(y<h){
                source.getPixels(pixels,0,w,0,y,w,1);
                int background=(pixels[0]>>8)&255;
                for(int x=0;x<w;x++)if(Math.abs(((pixels[x]>>8)&255)-background)>95){density[x]++;ink=true;}
            }
            if(ink){if(top<0)top=y;continue;}
            if(top<0)continue;
            int height=y-top;
            if(height>=10&&height<=w/7&&alignedDigits(density,height))return true;
            Arrays.fill(density,0);top=-1;
        }
        return false;
    }
    private static boolean alignedDigits(int[] density,int h){
        int[] left=new int[16],right=new int[16];int n=0;
        for(int x=0;x<density.length;){
            if(density[x]<Math.max(1,h/14)){x++;continue;}
            int l=x++;
            while(x<density.length&&density[x]>=Math.max(1,h/14))x++;
            if(x-l<2)continue;
            if(n==16)return false;
            left[n]=l;right[n++]=x;
        }
        if(n!=16)return false;
        double pitch=(left[15]+right[15]-left[12]-right[12])/6.0;
        if(pitch<h*.38||pitch>h*1.15)return false;
        for(int i=1;i<16;i++){
            double delta=(left[i]+right[i]-left[i-1]-right[i-1])*.5/pitch;
            if(i%4==0?delta<1.22||delta>2.4:Math.abs(delta-1)>.23)return false;
        }
        return true;
    }
    private static final Pattern CONTACT=Pattern.compile("(?iu)\\b[\\w.+-]+@[\\w.-]+\\.[a-zа-я]{2,}\\b|(?:телефон|мобильный|phone)\\s*[:=]?\\s*\\+?(?:\\d[ ()-]*){10,13}");
    static String risk(String input){
        if(CONTACT.matcher(input).find())return Words.emailAddressOrPhoneNumber();
        if(SECRET.matcher(input).find())return Words.keyOrPassword();
        if(CODE.matcher(input).find())return Words.accessCode();
        Matcher cards=CARD.matcher(input);
        while(cards.find()){
            String n=cards.group().replaceAll("\\D","");
            int sum=0;boolean twice=false;
            for(int i=n.length()-1;i>=0;i--){int v=n.charAt(i)-48;if(twice)v*=2;sum+=v>9?v-9:v;twice=!twice;}
            if(sum>0&&sum%10==0)return Words.cardNumber();
        }
        return "";
    }
    static Vision.Problem block(String kind){
        return new Vision.Problem(Words.dataProtection()+(kind.isEmpty()?Words.unreadableText():Words.possible()+kind)+Words.removePersonalDataAndRetry());
    }
    static void check(String text)throws Vision.Problem{
        String kind=risk(text);if(!kind.isEmpty())throw block(kind);
    }
    static boolean save(Config c,History.Attempt job){
        return !c.incognito()&&!job.skipped&&!job.blocked;
    }
    static Plan.Target target(Config c)throws Exception{
        if(c.local()||c.smart()&&c.smartMode()==Smart.FREE)throw new Vision.Problem(Words.localModeIsOnConnectA());
        if(c.smart()){
            List<Plan.Target> list=Smart.candidates(c,Review.LUNA);
            if(list.isEmpty())throw new Vision.Problem(Words.noSourcesEnabled());
            return list.get(0);
        }
        return c.chat()?new Plan.Target(Provider.OPENAI,c.chatModel(),ChatAccount.API+"/responses"):new Plan.Target(c.provider(),c.model(),c.url());
    }
    static String probe(Config c,Plan.Target t,Vision v)throws Exception{
        History.Attempt attempt=new History.Attempt(Uri.parse("probe"),-1,0);
        attempt.discussion=true;
        long start=System.nanoTime();
        String result=v.analyze(t,Collections.emptyList(),"Reply with only OK.",attempt,c,x->{});
        if(result.trim().isEmpty())throw new Vision.Problem(Words.theModelReturnedAnEmptyResponse());
        return Words.textResponseReceived()+t.label()+" · "+(System.nanoTime()-start)/1000000+Words.msTestImageRecognitionSeparately();
    }
    static String problem(Exception ex){
        if(ex instanceof Vision.Problem)return ex.getMessage();
        if(ex instanceof java.net.SocketTimeoutException)return Words.requestTimedOut();
        return Words.noResponseCheckYourConnectionUrl();
    }
    static String solution(String task){
        String result=LocalMath.solve(task);
        // Keep the solver's plain-text notation for parsing, typeset its polynomial result here.
        Matcher power=Pattern.compile("x\\^([0-9]+)").matcher(result);
        StringBuffer pretty=new StringBuffer();
        while(power.find()){
            StringBuilder term=new StringBuilder("x");
            for(char digit:power.group(1).toCharArray())term.append("⁰¹²³⁴⁵⁶⁷⁸⁹".charAt(digit-'0'));
            power.appendReplacement(pretty,term.toString());
        }
        result=power.appendTail(pretty).toString();
        return result.isEmpty()?Words.enterAnExpressionSuchAs17():Words.answer()+result+"\n\n"+task+(task.contains("=")?"   →   x = ":" = ")+result;
    }
}
