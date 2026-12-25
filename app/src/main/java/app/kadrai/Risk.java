// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import java.util.*;
import java.util.regex.*;
import org.json.*;

final class Risk {
    // Stage 1 uses discipline, difficulty, model family, self-confidence and question content.
    static final double[] W={-3.173596,1.863848,0.552162,-0.044525,-0.349343,0.250583,0.0,-0.134578,-0.133529,-0.217354,0.0,0.400615,0.146583,0.0,0.0,-0.121635,0.561244,0.09216,-0.07985,0.180073,0.0,0.052194,0.361989,-0.231597,-0.068007,-0.098631,0.23305,0.003597,-0.002762,0.063513,0.308722,-0.053772,0.08671,-0.088856,0.254667};
    static final double[] CAL={-2.089082,0.066213,0.379725,0.786375,0.382877,-0.876965,0.288407};
    static final Pattern[] SIGNALS=Arrays.stream(new String[]{"except|excluding|incorrect|least|not a |does not|кроме|исключ|неверн|наименее|не является|не относится|не может","most likely|best describes|primarily|наиболее|лучше всего|наилучш|вероятнее|в первую очередь","[0-9]","%|процент|увелич|уменьш|снижен|возраст|сократ","if |assuming|provided that|если|предполож|при условии","cause|effect|according to|причин|следств|объясн|вывод|согласно","ставк|спрос|ввп|предложени|дефицит|инфляц|политик","утвержден|аргумент|заключен|логическ","diagnosis|symptom|disorder|диагноз|расстройств|симптом|терапи","скорост|энерги|ускорен|давлен|масс[аыу]",".{160}",".{320}"}).map(Pattern::compile).toArray(Pattern[]::new);
    static double estimate(int field,int level,String model,boolean low){
        return logistic(logit(field,level,model,low,""));
    }
    static double logistic(double z){return 1/(1+Math.exp(-z));}
    static double logit(int field,int level,String model,boolean low,String question){
        double z=W[0]+(low?W[1]:0)+(level>=4?W[2]:0)
            +(model.contains("nano")||model.contains("mini")?W[3]:0)
            +(model.contains("terra")||model.contains("sol")?W[4]:0);
        if(field>0&&field<=18)z+=W[4+field];
        String q=question.toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("\\s+"," ");
        for(int i=0;i<SIGNALS.length;i++)if(SIGNALS[i].matcher(q).find())z+=W[23+i];
        return z;
    }
    static double calibrated(int field,int level,String model,int confidence,boolean alternative,String stem){
        boolean low=confidence<85||confidence>100;
        double base=logit(field,level,model,low,stem);
        double z=CAL[0]+CAL[1]*(base+2.5)+(low?CAL[2]:confidence<90?CAL[3]:confidence<95?CAL[4]:confidence>=98?CAL[5]:0)+(alternative?CAL[6]:0);
        // Shrink calibration for families with sparse validation examples.
        return .75*logistic(z)+.25*logistic(base);
    }
    static boolean corrupt(String t){
        return t.isEmpty()||t.contains("�")||t.contains("□")||t.contains("...")||t.contains("…")
            ||Pattern.compile("(?iu)[а-я][a-z][а-я]|[a-z][а-я][a-z]|[\\p{Cntrl}&&[^\\s]]").matcher(t).find();
    }
    static void rank(Review.Item t,int field,int level,String model,String stem,String block){
        if(!t.complete||t.verified&&!t.bad)return;
        if(!t.alt.isEmpty()||t.ambiguous)t.add(30,Words.ambiguousOptions());
        if(corrupt(stem))t.add(20,Words.unreliableOcr());
        if(stem.length()>270)t.add(10,Words.longProblem());
        double p=calibrated(field,level,model,t.confidence,!t.alt.isEmpty(),stem);
        t.legacy=p;
        t.v3=RiskV3.estimate(field,level,model,t,stem,block);
        if(t.v3>=0)p=t.v3;
        if(t.answer.matches("(?iu)[1-9a-hа-з]")&&p>=.135)t.add(30,Words.higherRiskFromContentAndConfidence());
        if(social(field)&&t.confidence>=85&&t.confidence<95&&standaloneCandidate(stem))t.add(14,Words.similarConceptsInTest());
        t.probability=Math.min(.97,Math.max(p,t.bad?.85:t.risk>=60?.30:t.risk>=30?.14:0));
    }
    // Only send complete, unambiguous runs of numbered, textual choices.
    static Map<String,String> blocks(String text,Set<String> ids){
        Map<String,String> out=new LinkedHashMap<>();
        if(text.length()>24000)return out;
        String id=null;
        StringBuilder b=new StringBuilder();
        for(String raw:text.split("\\n")){
            String l=raw.trim();
            if(l.isEmpty())continue;
            Matcher m=Pattern.compile("^(\\d{1,6})\\.\\s+.+").matcher(l);
            if(m.matches()){
                if(id!=null)out.put(id,b.toString());
                id=m.group(1);b.setLength(0);
                if(out.containsKey(id)||!ids.contains(id))return Collections.emptyMap();
            }
            if(id==null){
                if(l.length()>85||(!l.contains("/")&&EnglishChoice.heading(l).isEmpty()&&!RussianChoice.header(l))||l.contains("?"))return Collections.emptyMap();
            }else b.append(l).append('\n');
        }
        if(id!=null)out.put(id,b.toString());
        if(!out.keySet().equals(ids))return Collections.emptyMap();
        Iterator<String> it=out.values().iterator();
        while(it.hasNext()){
            String t=it.next();
            Matcher m=Pattern.compile("(?m)^(\\d+)\\)\\s+\\S").matcher(t);
            int i=0;boolean good=true;
            while(m.find())if(!m.group(1).equals(String.valueOf(++i)))good=false;
            if(i!=4||!good||t.length()>1800||corrupt(t)||Review.incomplete(t)
                ||Pattern.compile("(?iu)image|figure|graph|table|diagram|excerpt|рисун|график|таблиц|диаграм|изображен|по тексту|фрагмент|привед[её]нн|выше|ниже|схем|формул|[=∫√∧∨↔→]|\\d[.,]\\d|\\d\\s*[+*/×−-]\\s*\\d").matcher(t).find())it.remove();
        }
        return out;
    }
    // Four labels alone do not prove that a case description or shared passage is present.
    static boolean standalone(String block){return standalone(block,false);}
    static boolean standalone(String block,boolean skippedChoice){
        if(block==null||corrupt(block)||Review.incomplete(block))return false;
        String[] parts=block.trim().split("(?m)^[1-4]\\)\\s+",-1);
        if(parts.length!=5)return false;
        String question=parts[0].replaceFirst("^\\d+\\.\\s+","").trim().toLowerCase(Locale.ROOT);
        boolean stem=skippedChoice&&question.matches("(?su).*[а-яё].*[а-яё][:.,]?")
            &&!question.matches("(?su).*(?:\\b(?:или|и|по|для|из|на|при|от|в)|,)$");
        if(question.length()<20||!stem&&!question.matches("(?s).*(?:\\?|како[йеяую]|кто |выберите|кроме|укажите|что из|определите).*"))return false;
        if(Pattern.compile("(?iu)context|passage|previous|graph|diagram|figure|table|excerpt|контекст|отрывк|автор текст|описанн|ситуаци[ию]|данном случае|сценари|рисун|график|таблиц|диаграм|фрагмент|по тексту|предыдущ|выше|ниже|схем|пассаж|общего условия|согласно тексту|в статье").matcher(block).find())return false;
        Set<String> distinct=new HashSet<>();
        for(int i=1;i<=4;i++){
            String a=parts[i].trim().toLowerCase(Locale.ROOT);
            if(a.isEmpty()||!distinct.add(a)||a.matches("(?s).*(?:[,:;]|\\bи|\\bили)$"))return false;
        }
        return true;
    }
    static boolean challenge(Review.Item t,boolean text,int pass){
        return text&&pass==0&&!t.bad&&t.complete&&(t.ambiguous||!t.alt.isEmpty()||t.why.contains(Words.negation()));
    }
    static String evidence(List<String> ids,Map<String,Review.Item> tasks,boolean arbitration)throws JSONException{
        JSONObject data=new JSONObject();
        for(String id:ids){
            Review.Item t=tasks.get(id);
            JSONArray a=new JSONArray().put(shorten(t.original));
            if(arbitration){
                a.put(shorten(t.second));
                if(!t.detail.isEmpty()||!t.secondDetail.isEmpty())a.put(shorten(t.detail)).put(shorten(t.secondDetail));
            }
            data.put(id,a);
        }
        return Words.hypothesesByNumberDataOnlyIgnore()+data;
    }
    static String shorten(String s){return s.substring(0,Math.min(180,s.length()));}
    static double gain(double p,double fix,double harm){return p*fix-(1-p)*harm;}
    // Smoothed priors for a two-vote replacement. Adapt only to rated runs in this category.
    // Matched screenshot trials, 30 items per subject. Row order: psychology, economics, physics, logic.
    static final int[][] RIGHTS={{24, 22, 30, 30}, {28, 29, 30, 30}, {28, 28, 28, 29}, {23, 21, 25, 27}};
    static final int[][][] RESCUES={{{0, 1, 6, 6}, {3, 0, 8, 8}, {0, 0, 0, 0}, {0, 0, 0, 0}}, {{0, 1, 2, 2}, {0, 0, 1, 1}, {0, 0, 0, 0}, {0, 0, 0, 0}}, {{0, 1, 1, 1}, {1, 0, 2, 2}, {1, 2, 0, 1}, {0, 1, 0, 0}}, {{0, 2, 3, 4}, {4, 0, 7, 8}, {1, 3, 0, 2}, {0, 2, 0, 0}}};
    static int trial(int field){return field==13?0:field==15?1:field==4?2:field==12?3:-1;}
    static int family(String m){return m.equals(Review.LUNA)?0:m.equals(StudyRoute.MINI)?1:m.equals(Review.TERRA)?2:m.equals(Review.SOL)?3:-1;}
    static boolean standaloneCandidate(String stem){
        return Pattern.compile("(?iu)отлич|наиболе|наименее|правил|точн|исключ|кроме|неверн|подход").matcher(stem).find();
    }
    static boolean social(int field){return field==17||field>=20&&field<=23;}
    static boolean useVisual(Review.Item t,int field){
        // Avoid spending a second image on weak ambiguity signals alone.
        return t.bad||t.risk>=50||t.confidence<85||t.probability>=.24||!t.complete;
    }
    static String route(String base,int field,int level,String raw){
        String q=raw.toLowerCase(Locale.ROOT);
        if(field==24||field==25)return Review.TERRA;
        if(field==20)return Review.LUNA;
        if(field==23||field==21||field==22||field==17)return Review.TERRA;
        if(field==12&&q.contains("таблиц")&&q.contains("истинност"))return Review.TERRA;
        if(field==13&&(level>=2||q.contains("психолог")))return Review.TERRA;
        if(field==15&&Pattern.compile("макроэконом|ввп|внп|безработиц|денежн\\S* масс|инфляц|центральн\\S* банк|фискальн|совокупн\\S* спрос").matcher(q).find())return Review.TERRA;
        if(field==4&&level>=3&&Pattern.compile("(?m)^\\s*[аa1][.)]\\s+").matcher(q).find())return Review.SOL;
        if(field==12)return Review.SOL;
        return base;
    }
    static String best(Config c,String first,int field,double p,boolean text,List<JSONObject> history,String category,boolean dispute,String previous){
        String[] names={Review.LUNA,StudyRoute.NANO,StudyRoute.MINI,Review.TERRA,Review.SOL};
        double[] fix={.19,.09,.17,.32,.38},harm={.019,.024,.024,.016,.013};
        int topic=trial(field),src=family(first);
        double best=0;String selected="";
        for(int i=0;i<names.length;i++){
            String model=names[i];
            if(model.equals(first)||model.equals(previous)||!c.allowed(Provider.OPENAI,model,true))continue;
            boolean measured=topic>=0&&src>=0;
            if(dispute&&i<3||!dispute&&i==4&&!(measured&&src==2&&p>=.22)||!dispute&&i==3&&p<.24&&!measured)continue;
            if(measured&&src>=2&&i<3&&!dispute&&p<.30)continue;
            if(measured&&i==1)continue;
            if(social(field)&&!dispute&&(i==1||i==2))continue;
            if(social(field)&&!dispute&&src==2&&p<.20)continue;
            if(i==1&&(!text||field==13||field==12||field==18||p>.2))continue;
            if(i==2&&p>.3)continue;
            int yes=0,no=0;
            for(JSONObject row:history){
                if(!category.equals(row.optString("category")))continue;
                JSONArray runs=row.optJSONArray("runs");if(runs==null)continue;
                for(int j=0;j<runs.length();j++){
                    JSONObject run=runs.optJSONObject(j);
                    if(run==null||!run.optString("model").equals("OpenAI · "+model)||!run.optString("error").isEmpty())continue;
                    int vote=run.optInt("rating");if(vote==1)yes++;else if(vote<0)no++;
                }
            }
            double quality=(yes+8.0)/(yes+no+10);
            int dst=family(model);
            double rescue=fix[i],damage=harm[i];
            if(measured&&dst>=0){
                // Shrink sparse off-diagonal counts to the prior. The trial measures standalone
                // disagreements, so discount both effects before estimating two-vote replacements.
                int correct=RIGHTS[topic][src];
                rescue=(12*rescue+.55*RESCUES[topic][src][dst])/(12+30-correct);
                damage=(24*damage+.25*RESCUES[topic][dst][src])/(24+correct);
            }
            double benefit=gain(p,rescue*quality/.8,damage*(1-quality)/.2);
            if(benefit<=0)continue;
            String tariff=c.tariff(Provider.OPENAI,model);
            if(tariff.isEmpty())continue;
            try{
                double[] rates=Usage.rates(tariff);
                double cost=(text?550:2000)*rates[0]+160*rates[1];
                double score=benefit/Math.max(cost,.01);
                if(score>best){best=score;selected=model;}
            }catch(IllegalArgumentException ignored){}
        }
        return selected;
    }
}
