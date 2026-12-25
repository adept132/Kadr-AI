// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.util.*;
import java.util.regex.*;

final class StudyRoute {
    static String[] subjects() { return new String[]{Words.detectFromNameAndImage(),Words.mathematics(),Words.probability(),Words.computerScience(),Words.physics(),
        Words.biology(),Words.chemistry(),Words.geography(),Words.history(),Words.literature(),Words.languages(),Words.philosophy(),Words.logic(),Words.psychology(),
        Words.sociology(),Words.economics(),Words.law(),Words.socialStudies(),Words.econometrics(),Words.astronomy(),Words.religiousStudies(),Words.marketing(),Words.management(),Words.businessEthics(),Words.publicRelations(),Words.moralPhilosophy(),Words.statistics()}; }
    static String[] levels() { return new String[]{Words.detectFromImage(),Words.school(),Words.highSchool(),Words.schoolOlympiad(),Words.university(),Words.universityOlympiad()}; }
    private static final String[] WORDS={"",
        "абстрактн\\S* алгебр|математик|алгебр|определител|перестановок|вершин|подпространств|геометри|треугольник|уравнени|квадратн|чисел|интеграл|производн|многочлен|функци|вычисли|math|algebra|geometry|matrix|determinant|polynomial|calculus|equation|derivative|integral|theorem|triangle|eigenvalue",
        "вероятност|статистик|дисперси|случайн\\S* величин|распределени|матожидани|ожидани|монет|исходов|пуассон|probability|random variable|conditional probability|normal distribution|expected value|bayes",
        "информатик|программи|алгоритм|двоичн|остовн|графа|массив|байт|циклическ|псевдокод|python|while|return|ipv4|computer science|programming|binary|algorithm|array|recursion|python|jupyter|database|computer network",
        "физик|скорост|ускорени|сил[уыа] |масс[ауые]|трен[ия]|энерги|сопротивлени|джоул|оптик|м/с|кг|резистор|волн|physics|velocity|acceleration|kinetic|momentum|resistance|electric field|gravity|magnetism|newton",
        "биолог|экологи|фотосинтез|клетк|организм|генетик|хромосом|растен|животн|эволюц|экосистем|митохондр|biology|ecosystem|photosynth|cellular|organism|genetic|chromosome|mitosis|dna",
        "хими|молярн|моль|реакци|окислен|валентност|раствор|веществ|кислот|chemistry|molar|molecule|chemical|reaction|oxidation|valence|acid|alkali|isotope",
        "географ|материк|континент|урбанизац|широт|долгот|климат|миграци|рельеф|населени|geography|continent|latitude|longitude|climate|migration|population density",
        "истори|век[аеу]|импери|династи|царств|революци|реформ|хронолог|восстани|правлени|колониал|history|empire|dynasty|revolution|reign|world war|century",
        "литератур|роман[аеу]|стихотвор|геро[йя]|метафор|эпитет|поэ[тз]|писател|сочинени|лирическ|literature|novel|poem|metaphor|poetry|protagonist|literary",
        "лингвист|язык|морфем|орфограф|синоним|слог|грамматик|синтакс|подлежащ|сказуем|фонети|част[ьи] речи|linguistic|language|grammar|morpheme|synonym|syllable|syntax|adjective|adverb",
        "философ|сократ|платон|аристотел|познани|эпистемолог|онтолог|утилитаризм|кант[ауе]?|philosophy|socrates|plato|aristotle|epistemology|ontology",
        "логик|импликаци|силлогизм|квантор|тавтологи|посылк|высказыван|логическ|logic|implication|syllogism|quantifier|tautology|premise|truth table",
        "психолог|поведени|сознани|когнитив|эмоци|мотиваци|психик|восприяти|обусловливани|psychology|behavior|behaviour|cognitive|emotion|motivation|conditioning|reinforcement",
        "социолог|стратификаци|социальн|девиаци|социализаци|голосовани|сообществ|sociology|stratification|socialization|social class|deviance",
        "микроэконом|макроэконом|экономик|экономич|налог|прибыл|вклад|процент|капитализац|монополи|спрос|потребител|цена|издерж|выручк|курно|доход|microeconomics|macroeconomics|economics|economic|taxation|profit|inflation|supply|demand|gdp",
        "правовед|юриспруден|законодат|договор|кодекс|истец|юридическ|судебн|law|legislation|contract|jurisprudence|plaintiff|legal|judicial",
        "обществознани|конституци|парламент|политик|демократи|государств|гражданск|social studies|civics|constitution|parliament|politics|democracy|citizenship",
        "эконометрик|регресси|гетероскедастич|автокорреляц|инструментальн\\S* перемен|мультиколлинеар|econometrics|regression|heteroscedastic|heteroskedastic|autocorrelation|instrumental variable",
        "астроном|галактик|созвезди|космолог|сверхнов|квазар|astronomy|galaxy|constellation|cosmology|supernova|quasar",
        "религиовед|религи|индуизм|буддизм|конфесси|religious studies|religion|hinduism|buddhism|denomination",
        "маркетинг|позиционировани|сегментаци\\S* рынка|бренд|marketing|positioning|market segmentation|brand",
        "менеджмент|управлени\\S* персоналом|руководств\\S* организаци|management|human resources|organizational leadership",
        "делов\\S* этик|этик\\S* бизнеса|корпоративн\\S* этик|business ethics|corporate ethics",
        "связ[ьи] с общественност|паблисити|пресс-релиз|пиар|public relations|public relations|publicity|press release",
        "моральн\\S* философи|деонтолог|утилитаризм|консеквенциализм|moral philosophy|deontology|utilitarianism|consequentialism",
        "статистик|стандартн\\S* отклонен|доверительн\\S* интервал|statistics|standard deviation|confidence interval|sample variance"};
    static final String NANO="gpt-5.4-nano", MINI="gpt-5.4-mini";
    final int subject,level;
    final String type,model,reason;
    private static final Pattern[] patterns=new Pattern[WORDS.length];
    static {
        for(int i=1;i<WORDS.length;i++)patterns[i]=Pattern.compile("(?<!\\p{L})(?:"+WORDS[i]+")");
    }
    private static boolean has(String text,String regex){return Pattern.compile(regex).matcher(text).find();}
    private static String clean(String s){return s.toLowerCase(Locale.ROOT).replace('ё','е');}
    static int identify(String s) {
        s=clean(s);
        if(s.startsWith("mathematical logic"))return 12;
        if(s.startsWith("machine learning"))return 3;
        if(s.startsWith("electrical engineering"))return 4;
        if(s.startsWith("international law"))return 16;
        if(s.startsWith("accounting"))return 15;
        if(s.startsWith("world history"))return 8;
        if(s.startsWith("moral philosophy"))return 25;
        if(s.startsWith("statistics")||s.startsWith("статистика"))return 26;
        if(s.startsWith("моральная философия"))return 25;
        if(s.startsWith("машинное обучение"))return 3;
        if(s.startsWith("электротехник"))return 4;
        if(s.startsWith("теория права")||s.startsWith("международное право"))return 16;
        if(s.startsWith("бухгалтерск"))return 15;
        if(s.startsWith("теория вероятност")||s.startsWith("математическая статистик")) return 2;
        if(s.startsWith("математическая логик")) return 12;
        if(s.startsWith("история")||s.startsWith("всемирная история")) return 8;
        int highest=0,id=0;
        for(int i=1;i<patterns.length;i++){
            int score=0;
            Matcher m=patterns[i].matcher(s);
            while(m.find())score+=m.start()<50?2:1;
            if(score>highest){id=i;highest=score;}
        }
        return id;
    }
    // Only correct a Cyrillic letter when the neighboring question numbers agree.
    // Option labels ending in ')' are a separate sequence.
    private static final Pattern DOT_LABEL=Pattern.compile("(?m)^\\h*([1-9Зз])\\h*\\.\\h+(?=\\S)");
    static String repairNumbering(String text){
        if(text.indexOf('З')<0&&text.indexOf('з')<0&&text.indexOf(" .")<0)return text;
        Matcher m=DOT_LABEL.matcher(text);
        List<Integer> numbers=new ArrayList<>();
        while(m.find()){
            char label=m.group(1).charAt(0);
            numbers.add(label=='З'||label=='з'?3:label-'0');
        }
        if(numbers.size()<2)return text;
        m.reset();
        StringBuilder result=new StringBuilder(text.length());
        int i=0,from=0;
        while(m.find()){
            int n=numbers.get(i);
            boolean prev=i>0&&numbers.get(i-1)==n-1;
            boolean next=i+1<numbers.size()&&numbers.get(i+1)==n+1;
            boolean letter=m.group(1).charAt(0)>'9';
            if(letter?prev&&next:prev||next){
                result.append(text,from,m.start(1)).append(n).append(". ");
                from=m.end();
            }
            i++;
        }
        return from==0?text:result.append(text,from,text.length()).toString();
    }
    // Read only a short title. Incidental words in the body have lower priority.
    private static final Pattern TITLE_LEVEL=Pattern.compile(
        "(?:^|[\\s/|:·—–-])(?:(олимпиада вуза|университетская олимпиада|university olympiad|college olympiad)"
        +"|(школьная олимпиада|school olympiad)|(старшая школа|профильная школа|high school|егэ|(?:10|11|12)\\s*(?:-й )?класс|grade (?:10|11|12))"
        +"|(школа|school|огэ|[1-9]\\s*(?:-й )?класс|grade [1-9])|(вуз|университет|бакалавриат|магистратура|university|college|graduate school))\\s*$");
    private static int titleLevel(String s){
        int end=s.indexOf('\n');
        if(end<0)end=s.length();
        if(end>96)return 0;
        String title=s.substring(0,end).trim().replace('\u00a0',' ');
        if(title.isEmpty()||Character.isDigit(title.charAt(0))&&!title.matches("\\d+\\s*(?:-й )?класс")
                ||title.contains("?")||title.contains("!")||ASK.matcher(title).find())return 0;
        Matcher tag=TITLE_LEVEL.matcher(title);
        if(!tag.find())return 0;
        if(tag.group(1)!=null)return 5;
        if(tag.group(2)!=null)return 3;
        if(tag.group(3)!=null)return 2;
        if(tag.group(4)!=null)return 1;
        return 4;
    }
    static int level(String raw) {
        String s=clean(raw).trim();
        int title=titleLevel(s);
        if(title!=0)return title;
        boolean contest=has(s,"олимпиад|олимп\\.|olympiad|турнир|задача со звездочк");
        boolean higher=has(s,"вуз|университет|студенческ|спецкурс|общий курс|магистратур|бакалавриат|college|university|undergraduate|graduate school");
        if(contest) return higher?5:3;
        if(higher)return 4;
        if(has(s,"старш\\S* школ|профильн\\S* школ|(?:10|11|12)\\s*(?:-й )?класс|егэ|high school|grade (?:10|11|12)"))return 2;
        if(has(s,"school|grade [1-9]\\b|школ|[1-9]\\s*(?:-й )?класс|огэ|начальн\\S* курс"))return 1;
        if(has(s,"homomorphism|eigenvalue|subspace|differential equation|econometrics|linear regression|integral|гомоморф|собственн\\S* значени|подпространств|линейн\\S* отображени|гамильтониан|дифференциальн\\S* уравнени|пуассон|стаксельберг|шта[кх]ельберг|курно|лагранж|эконометрик|гетероскедастич|линейн\\S* регресси|дисперси|квантор|интеграл|маклорен"))return 4;
        if(has(s,"derivative|trigonometry|logarithm|genotype|производн|тригонометр|логарифм|биномиальн|генотип|аллел|индукци|прогресси|молярн|электромагнит|капитализац"))return 2;
        if(has(s,"rectangle|arithmetic|perimeter|прямоугольник|таблиц\\S* умножения|арифметик|сколько процентов|найдите сумму|бит в|периметр|^\\s*\\d+\\s*[-+×*/]"))return 1;
        return 0;
    }
    private static boolean valid(int idx,String[] names){return idx>0 && idx<names.length;}
    StudyRoute(String raw,String course,int field,int grade,boolean columns,boolean economy){
        String s=clean(repairNumbering(raw));
        int named=identify(course);
        int header=identify(s.split("[\\n/]",2)[0]);
        int guess=named>0?named:header>0?header:identify(s);
        subject=valid(field,subjects())?field:guess;
        int namedGrade=titleLevel(clean(course).trim());
        int headerGrade=titleLevel(s.trim());
        level=valid(grade,levels())?grade:namedGrade!=0?namedGrade:headerGrade!=0?headerGrade:level(course+"\n"+s);
        boolean chart=columns||"charts".equals(Plan.classify(s));
        boolean reasoning=has(s,"докаж|обосну|доказат|эссе|сопоставьте|аргументиру|проанализир|интерпретиру|сравните|объясните почему|proof|prove|justify|analyze|explain why");
        boolean multiple=has(s,"select all|choose all|multiple answers|все верн|все правильн|несколько ответ|выберите все|отметьте все");
        int first=0,second=0,tasks=0;
        Matcher options=OPTION.matcher(s);
        while(options.find()){
            String mark=options.group(1);
            if("1aа".contains(mark))first++;else second++;
        }
        int sets=Math.min(first,second);
        Matcher numbered=QUESTION.matcher(s);
        while(numbered.find()){
            if(ASK.matcher(numbered.group(1)).find())tasks++;
        }
        boolean choices=sets>0 && (tasks<=1 || sets>=tasks);
        boolean ambiguous=(sets>1&&first!=second)||sets>6||s.indexOf('\ufffd')>=0;
        int longest=0;
        if(choices&&sets>1){
            Matcher headings=HEADING.matcher(s);
            int start=-1;
            while(headings.find()){
                if(start>=0)longest=Math.max(longest,headings.start()-start);
                start=headings.start();
            }
            if(start>=0)longest=Math.max(longest,s.length()-start);
        }
        boolean batch=tasks>1||sets>1;
        type=chart?Words.tableOrGraph():reasoning?Words.analysisOrProof():multiple?Words.multipleAnswers():
            batch?Words.multipleProblems():choices?Words.multipleChoice():"math".equals(Plan.classify(s))?Words.calculation():Words.question();
        String cause="";
        boolean mini=true;
        if(level==3||level==5||chart||reasoning||multiple||RISK.matcher(s).find()
                ||(tasks>=3&&!choices))cause=Words.routeComplex();
        else if(!choices&&tasks>1){
            // Retain the small arithmetic route for short school exercises.
            mini=level!=1||s.length()>170||!"math".equals(Plan.classify(s));
        }else if(ambiguous)cause=Words.routeUnclear();
        else if(choices&&sets==1&&!hasStem(s)){
            // A list alone provides no evidence that the task is easy.
            cause=Words.routeUnclear();
        }else if(!s.trim().isEmpty()){
            int size=s.length()/Math.max(1,sets);
            boolean advanced=level==4||level==0;
            boolean compact=longest<=(economy?470:330)&&size<=(choices?(economy?370:220):(economy?155:90));
            boolean direct=choices||DIRECT.matcher(s).find()||"math".equals(Plan.classify(s))&&level==1;
            boolean shortFact=compact&&direct&&(!advanced||choices||economy);
            // In accuracy mode keep specialist and ambiguous university items on mini.
            boolean specialist=subject==16||subject==18||subject==26;
            mini=!shortFact||(!economy && (advanced&&(specialist||size>155)||subject==0&&!choices));
            if(!mini)cause=Words.routeCompact();
            else if(!compact)cause=Words.routeLong();
        }
        model=mini?MINI:Review.LUNA;
        reason=(subject==0?Words.unknownSubject():subjects()[subject])+" · "+(level==0?Words.unknownLevel():levels()[level])
            +" · "+type+" · "+(economy?Words.economy2():Words.accuracy2())
            +(cause.isEmpty()?"":" · "+cause)+" → "+model;
    }
    private static final Pattern OPTION=Pattern.compile("(?m)(?<!\\S)([12абab])[).:]\\h*\\S");
    private static final Pattern HEADING=Pattern.compile("(?m)^\\h*\\d{1,3}\\.\\h+");
    private static final Pattern QUESTION=Pattern.compile("(?m)^\\h*\\d+(?:[-.]\\d+)?[.)]\\h*([^\\n]{3,})");
    private static final Pattern ASK=Pattern.compile("вычисл|реши|найд|сколько|укаж|определ|чему|како|в каком|докаж|объясн|что такое|сравните|\\?|\\b(?:calculate|find|what|which|who|when)\\b");
    private static final Pattern DIRECT=Pattern.compile("\\b(?:что|кто|где|когда|како\\p{L}*|сколько|чему|назовите|укажите|what|who|where|when|which|how many|name|identify)\\b");
    private static final Pattern RISK=Pattern.compile("\\b(?:не|кроме|исключая|исключени\\p{L}*|неверн\\p{L}*|неправильн\\p{L}*|наименее|не относится|соответстви\\p{L}*|последовательност\\p{L}*|хронолог\\p{L}*|интеграл\\p{L}*|производн\\p{L}*|дифференциальн\\p{L}*|not|except|least|incorrect|false|derivative|integral|chronological|sequence)\\b|[∫∑√]|\\d\\s*[+*/×÷−-]\\s*\\d.*[+*/×÷−-]\\s*\\d");
    private static boolean hasStem(String s){
        Matcher m=OPTION.matcher(s);
        if(!m.find())return false;
        String prefix=s.substring(0,m.start());
        int slash=prefix.indexOf('/');
        if(slash>=0&&prefix.indexOf('\n')>slash)prefix=prefix.substring(prefix.indexOf('\n')+1);
        return prefix.trim().length()>=8;
    }
}
