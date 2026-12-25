// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.util.*;
import java.util.regex.*;
import org.json.*;

final class Plan {
    static final String[] STRATEGIES = {"one","compare","auto","study","audit","smart"};
    static String[] names() { return new String[]{Words.singleModel(),Words.compare(),Words.autoSelect(),Words.subjectAndLevel(),Words.adaptiveReview(),Words.kadrAiAutomaticMode()}; }
    // Only these strategies replace the model saved in the API settings.
    static String modelPool(String route,int smartMode) {
        if("study".equals(route))return "OpenAI · GPT-6 Luna / GPT-5.4 mini";
        if("audit".equals(route))return "OpenAI · Mini / Luna / Terra / Sol";
        if("smart".equals(route)){
            String[] modes=Smart.modes();
            return smartMode>=0&&smartMode<modes.length?modes[smartMode]:Words.kadrAiAutomaticMode();
        }
        return "";
    }
    static final String[] ROLES = {"second","third","math","charts","unclear","judge","fallback"};
    static String[] labels() { return new String[]{Words.secondModel(),Words.thirdModel(),Words.mathematics(),Words.tablesAndGraphs(),
        Words.reviewUnclearProblem(),Words.reviewDisagreement(),Words.fallbackOnError()}; }
    static List<String> fields(String mode) {
        if ("smart".equals(mode)||"study".equals(mode)||"audit".equals(mode)) return Collections.emptyList();
        if ("auto".equals(mode)) return Arrays.asList("math","charts","unclear","fallback");
        if ("compare".equals(mode)) return Arrays.asList("second","third","judge","fallback");
        return Collections.singletonList("fallback");
    }

    static final class Target {
        final Provider provider;
        final String model, address;
        Target(Provider provider, String model, String address) {
            this.provider = provider;
            this.model = model;
            this.address = address;
        }
        String label() { return (address.equals(ChatAccount.API+"/responses")?"ChatGPT":provider.title()) + " · " + model; }
        String encode() { return provider.name() + "\n" + model + "\n" + address; }
        static Target parse(String spec) {
            String[] parts = spec.split("\n", -1);
            if (parts.length != 3 || parts[1].trim().isEmpty()) throw new IllegalArgumentException();
            return new Target(Provider.valueOf(parts[0]), parts[1], parts[2]);
        }
        boolean subscription(){return provider==Provider.OPENAI&&address.equals(ChatAccount.API+"/responses");}
        void validate(Config c) throws Vision.Problem {
            if(!subscription()&&!c.allowed(provider,model,c.study()))
                throw new Vision.Problem(Words.unavailableModel()+model);
            if(c.smart()){
                if(subscription()&&Smart.subscription(c)&&model.equals(c.chatModel()))return;
                if(subscription()||!(provider==Provider.GEMINI&&Smart.gemini(c)&&model.equals(c.automatic(Provider.GEMINI,Smart.FLASH))
                    ||provider==Provider.OPENAI&&Smart.paid(c)))throw new Vision.Problem(Words.sourceDisabled());
            }
            if(c.chat()){
                if(provider!=Provider.OPENAI||!address.equals(ChatAccount.API+"/responses")||!model.equals(c.chatModel())||!c.configured())
                    throw new Vision.Problem(Words.connectChatgptAndSelectAModel());
                return;
            }
            if (!c.address(provider).equals(address) || !c.configured(provider))
                throw new Vision.Problem(Words.checkTheUrlAndKeyFor() + label());
            if (provider == Provider.GEMINI && !model.matches("[A-Za-z0-9._-]+"))
                throw new Vision.Problem(Words.checkTheGeminiModelId());
        }
    }

    static Target role(Config c, String key) {
        String spec = c.get(key,"");
        return spec.isEmpty() ? null : Target.parse(spec);
    }
    private static Target availableRole(Config c,String key){
        Target t=role(c,key);
        return t==null||t.subscription()||c.available(t.provider,t.model)?t:null;
    }
    static String classify(String raw) {
        String s = raw.toLowerCase(Locale.ROOT);
        if (s.matches("(?s).*(таблиц|диаграм|график|гистограм|chart|graph|table\\b).*")) return "charts";
        if (s.matches("(?s).*(calculate|equation|derivative|integral|square root|area of|вычисл|уравнени|интеграл|производн|корень|площадь|[∫√∑=]|\\d\\s*[-+×*/:÷]\\s*\\d).*"))
            return "math";
        if (s.trim().length() < 15 || s.contains("…") || s.contains("...")) return "unclear";
        return "primary";
    }

    final List<Target> targets = new ArrayList<>();
    final Target judge, fallback, clarification;
    int field,level;
    boolean complex;
    boolean unclear;
    String reason = "";
    Plan(Config c, String text) throws Vision.Problem {
        this(c,text,false);
    }
    Plan(Config c,String text,boolean columns) throws Vision.Problem {
        this(c,text,columns,"",c.subject());
    }
    Plan(Config c,String text,boolean columns,String course,String courseId) throws Vision.Problem {
        if(c.chat()){
            judge=fallback=clarification=null;
            mainChat(c);
            return;
        }
        Target main = new Target(c.provider(), c.model(), c.url());
        boolean compare = "compare".equals(c.route());
        if(c.study()) {
            if(!c.smart()&&c.provider()!=Provider.OPENAI) throw new Vision.Problem(Words.selectOpenaiForTheStudyStrategy());
            String key="course."+courseId+".";
            StudyRoute route=new StudyRoute(text,course,c.number(key+"field",0),c.number(key+"level",0),columns,c.enabled("economy"));
            field=route.subject;level=route.level;
            complex=columns||level==3||level==5||route.type.contains(Words.proof());
            String chosen=c.audit()?Review.primary(field,route.level):route.model;
            if(c.audit()&&Review.preferLuna(field,level,text))chosen=Review.LUNA;
            if(!c.smart()){
                String available=c.automatic(Provider.OPENAI,chosen);
                if(available.isEmpty())throw new Vision.Problem(Words.unavailableModel()+chosen);
                chosen=available;
            }
            main=new Target(Provider.OPENAI,chosen,Provider.OPENAI.endpoint);
            reason=c.audit()?route.reason.split(" · (экономия|точность|economy|accuracy) →")[0]+Words.review2()+chosen:route.reason.replace(route.model,chosen);
        } else if ("auto".equals(c.route())) {
            String role = columns ? "charts" : classify(text);
            unclear="unclear".equals(role);
            Target chosen = "primary".equals(role) || unclear ? null : availableRole(c,role);
            reason = Words.autoSelect2() + ("primary".equals(role) ? Words.generalQuestion() :
                    labels()[Arrays.asList(ROLES).indexOf(role)]);
            if (chosen != null) main = chosen;
            else reason += Words.primaryModel2();
            if(!c.available(main.provider,main.model)){
                String next=c.automatic(main.provider,main.model);
                if(next.isEmpty())throw new Vision.Problem(Words.unavailableModel()+main.model);
                main=new Target(main.provider,next,main.address);
                reason+=" → "+next;
            }
        }
        targets.add(main);
        if (compare) {
            for (String key : new String[]{"second","third"}) {
                Target extra = role(c,key);
                if (extra != null && targets.stream().noneMatch(t -> t.encode().equals(extra.encode())))
                    targets.add(extra);
            }
            if (targets.size()<2) throw new Vision.Problem(Words.chooseDifferentModelsForComparison2());
        }
        judge = compare ? availableRole(c,"judge") : null;
        if(judge!=null && c.enabled("alwaysJudge") && targets.stream().anyMatch(t->t.encode().equals(judge.encode())))
            throw new Vision.Problem(Words.assignASeparateReviewer());
        clarification = "auto".equals(c.route()) ? availableRole(c,"unclear") : null;
        fallback = c.study()?null:availableRole(c,"fallback");
        if(!c.smart())for (Target t : targets) t.validate(c);
    }

    private void mainChat(Config c)throws Vision.Problem{
        Target t=new Target(Provider.OPENAI,c.chatModel(),ChatAccount.API+"/responses");
        t.validate(c);targets.add(t);reason=Words.chatgptPlan2()+t.model;
    }
    private static final Pattern CHOICE = Pattern.compile(
        "^(?:(?:(?:short\\s+)?answer|(?:краткий\\s+)?ответ)\\s*[:–—-]?\\s*)?(?:(?:option|вариант)\\s*)?(?:№\\s*)?(\\d{1,3}|[а-яa-z])(?:[).:]\\s+.*|[).:]?|\\s+[—–-]\\s+.*)$");
    static String vote(String text) {
        AnswerSections parts=new AnswerSections(text);
        if(parts.structured) return parts.answers.trim().toLowerCase(Locale.ROOT).replace("*","").replaceAll("\\s+"," ");
        String line = text.trim().split("[\r\n]",2)[0].toLowerCase(Locale.ROOT)
                .replace("*","").trim().replaceAll("\\s+"," ");
        Matcher m = CHOICE.matcher(line);
        return m.matches() ? m.group(1) : line;
    }
    static int agreement(List<String> answers) {
        Map<String,Integer> counts = new HashMap<>();
        int max = 0;
        for (String answer : answers) {
            String key = vote(answer);
            if (!key.isEmpty()) max = Math.max(max, counts.merge(key,1,Integer::sum));
        }
        return max;
    }
}
