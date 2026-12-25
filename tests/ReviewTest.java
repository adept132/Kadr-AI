// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import java.io.*;
import java.util.*;
import java.security.*;
import java.security.interfaces.*;
import org.json.*;

class ReviewTest {
    static Review.Item item(String a,int n)throws Exception{
        return new Review.Item(new JSONObject().put("id","16-4").put("answer",a).put("confidence",n).put("complete",true));
    }
    static String enc(byte[] b){return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
    static String enc(String s)throws Exception{return enc(s.getBytes("UTF-8"));}
    public static void main(String[] args)throws Exception{
        String stem="Which outcome is most likely after the policy changes?";
        String sampleQuiz="1. "+stem+"\n1) higher spending\n2) new rules\n3) no change\n4) reduced demand";
        for(String sep:new String[]{" / "," I "," | "}){
            String page="Law"+sep+"Professional\n"+sampleQuiz;
            assert EnglishChoice.heading(page).equals("Law");
            assert Risk.blocks(page,Collections.singleton("1")).size()==1;
            assert EnglishChoice.prompt(page).contains("controlling rule");
        }
        assert Risk.blocks("A statement I disagree with\n"+sampleQuiz,Collections.singleton("1")).isEmpty();
        assert !EnglishChoice.safeText(sampleQuiz.replace("policy","chart"));
        assert !EnglishChoice.safeText(sampleQuiz.replace("new rules","higher spending"));
        assert EnglishChoice.safeText(sampleQuiz);
        assert Review.rotateSchool(sampleQuiz.replace("new rules","both 1 and 3"))==null;
        assert !EnglishChoice.english("Какой из вариантов соответствует условию?");
        Review.Item high=item("2",99);
        EnglishChoice.rank(high,"Law",stem,sampleQuiz);
        assert high.englishChoice&&high.needs()&&high.contentRisk>=2;
        Review.Item basic=item("1",99);
        EnglishChoice.rank(basic,"","Which color is visible?",sampleQuiz);
        assert basic.englishChoice&&!basic.needs();
        Review.Item close=item("1",99);
        EnglishChoice.rank(close,"","Which color is visible?",sampleQuiz.replace("new rules","higher spending today"));
        assert close.needs();
        Review.Item initial=item("1",91),reader=item("2",93);
        initial.englishChoice=true;initial.consider(reader,false);
        assert !EnglishChoice.allowReplacement(initial,item("2",99));
        initial.readerStrong=EnglishChoice.strongReader(reader);
        assert !EnglishChoice.allowReplacement(initial,item("2",95));
        assert !EnglishChoice.allowReplacement(initial,item("3",99));
        assert EnglishChoice.allowReplacement(initial,item("2",96));
        high.readerStrong=true;high.readerConfidence=96;high.second="3";
        assert EnglishChoice.arbitrate(high)&&EnglishChoice.allowReplacement(high,item("3",100));
        high.confidence=100;
        assert !EnglishChoice.arbitrate(high);
        reader.alt="1";
        assert !EnglishChoice.strongReader(reader);
        Review.Item unsure=item("2",99);unsure.ambiguous=true;
        assert !EnglishChoice.allowReplacement(initial,unsure);
        assert EnglishChoice.allowReplacement(item("1",96),item("2",97));
        Review.Item uncertainMatch=item("1",80);
        uncertainMatch.englishChoice=true;
        assert !EnglishChoice.suspect(uncertainMatch,item("2",97));
        assert !EnglishChoice.suspect(basic,item("1",98));
        assert EnglishChoice.suspect(uncertainMatch,item("1",97));
        uncertainMatch.verified=true;
        assert !EnglishChoice.suspect(uncertainMatch,item("1",97));
        uncertainMatch.verified=false;uncertainMatch.auditAgreement=true;
        EnglishChoice.judge(uncertainMatch,item("3",99),sampleQuiz);
        assert uncertainMatch.unresolved()&&uncertainMatch.answer.equals("1");
        assert uncertainMatch.json().getString("judgeAnswer").equals("3");
        EnglishChoice.judge(uncertainMatch,item("1",97),sampleQuiz);
        assert !uncertainMatch.unresolved()&&uncertainMatch.status.equals(Words.agreementChecked());
        EnglishChoice.judge(uncertainMatch,null,null);
        assert uncertainMatch.unresolved();
        Review.Item rival=item("2",94);
        initial.readerConfidence=98;
        rival.quote="higher spending";
        EnglishChoice.judge(initial,rival,sampleQuiz);
        assert initial.conflict&&initial.answer.equals("1");
        rival.quote="new rules";
        EnglishChoice.judge(initial,rival,sampleQuiz);
        assert initial.judgeGrounded&&initial.answer.equals("2")&&!initial.conflict;
        assert !EnglishChoice.promptForJudge(true,false,Collections.singletonList("1"),Collections.emptyMap()).contains("[1,2]");
        assert EnglishChoice.promptForJudge(false,true,Collections.singletonList("1"),Collections.singletonMap("1",initial)).contains("[1,2]");
        assert EnglishChoice.test(sampleQuiz);
        assert EnglishChoice.test("Which city is in Spain?\nA. Paris\nB. Bonn\nC. Madrid\nD. Rome");
        assert !EnglishChoice.test("Which city is in Spain?\nA. Paris\nB. Madrid");
        assert !EnglishChoice.test("Что означает слово?\n1) один\n2) два\n3) три\n4) четыре");
        Review.Item weak=item("1",55);weak.ambiguous=true;
        assert !EnglishChoice.shouldReview(weak,sampleQuiz,false);
        assert weak.unresolved()&&EnglishChoice.shouldReview(weak,sampleQuiz,true);
        assert !EnglishChoice.shouldReview(basic,sampleQuiz,false);
        assert EnglishChoice.shouldReview(basic,sampleQuiz,true);
        assert EnglishChoice.contradiction(item("5",99),sampleQuiz);
        assert !EnglishChoice.contradiction(item("5",99),null);
        Review.Item mismatch=item("1",100);
        mismatch.quote="new rules";mismatch.checkLabel(sampleQuiz);
        assert mismatch.mismatchedLabel&&EnglishChoice.shouldReview(mismatch,sampleQuiz,false);
        Review.Item calc=item("1",99);calc.bad=true;
        assert EnglishChoice.shouldReview(calc,null,false);
        String together=sampleQuiz+"\n"+sampleQuiz.replace("1. Which","2. Which");
        Map<String,Review.Item> missingChoices=Review.parse("{\"tasks\":[[\"1\",\"higher spending\",\"1\",98,true]]}");
        EnglishChoice.detectMissing(missingChoices,together);
        assert missingChoices.size()==2&&!missingChoices.get("2").complete;
        assert !missingChoices.get("1").quote.isEmpty();
        String school="3. Какой из предметов легче воды?\n1) камень\n2) пробка\n3) железо\n4) свинец";
        assert Review.independentChoice(item("2",81),school);
        assert !Review.independentChoice(item("2",97),school);
        assert !Review.independentChoice(item("1,2",81),school);
        assert !Review.independentChoice(item("1",75),null);
        String mc=Review.choicePrompt("Курс "+Config.rules()[1],13,4);
        assert mc.contains("Курс")&&!mc.contains(Config.rules()[1])&&mc.contains("не угадывай");
        assert Review.rotateSchool(school).contains("1) железо\n2) свинец\n3) камень\n4) пробка");
        assert Review.rotateSchool(school.replace("свинец","всё перечисленное"))==null;
        assert Review.rotateSchool(null)==null;
        assert Review.restoreLabel(item("4",98)).answer.equals("2");
        assert Review.restoreLabel(item("2,3",97))==null;
        for(String k:new String[]{"1","2","3","4"})assert Review.rotateLabel(Review.rotateLabel(k)).equals(k);
        String blockTest="7. Что указано?\n1) реальная ставка\n2) доходность\n3) номинальная ставка\n4) курс";
        assert Review.quotedOption(blockTest,"ставка")==0;
        assert Review.quotedOption(blockTest,"реальная ставка")==1;
        assert Review.quotedOption(blockTest,"курс")==0;
        Review.Item mixed=Review.parse("{\"tasks\":[[7,\"Доходность\",\"1\",99,true,\"2\"]]}").get("7");
        mixed.checkLabel(blockTest);
        assert mixed.needs()&&mixed.mismatchedLabel&&mixed.answer.equals("1")&&mixed.alt.equals("2");
        Review.Item incompleteChoice=Review.parse("{\"tasks\":[[7,\"\",\"Нет рисунка\",95,false]]}").get("7");
        assert !incompleteChoice.complete;
        assert item("−13",99).answer.equals("-13");
        assert item("−x",99).answer.equals("−x");
        assert Review.shortRule().contains("не угадывай");
        assert Review.testGuidance(0).contains("ровно одну");
        assert Review.testGuidance(26).contains("хвост теста");
        assert Review.testGuidance(24).contains("выбрать несколько");
        assert StudyRoute.identify("Моральная философия")==25;
        assert StudyRoute.identify("Машинное обучение")==3;
        assert StudyRoute.identify("Теория права")==16;
        assert Review.numberedChoices("1. Пример\n1) один\n2) два\n3) три\n4) четыре");
        assert !Review.numberedChoices("1) один\n2) два\n4) четыре");
        Map<String,Review.Item> compact=Review.parse("{\"tasks\":[[\"16-4\",\"3\",96,true,\"1\"],[2,\"нет рисунка\",0,false]]}");
        assert compact.size()==2&&compact.get("16-4").alt.equals("1")&&!compact.get("2").complete;
        try{Review.parse("{\"tasks\":[[1,2,true,0]]}");throw new AssertionError();}catch(org.json.JSONException expected){}

        assert Review.stem("1. Что неверно?\n1) Один\n2) Два","1","").equals("Что неверно?");
        assert Exact.solve("определитель [[2, 3], [5, 7]]").equals("-1");
        assert Exact.solve("2x+3y=8; 1x-1y=-1").equals("x=1, y=2");
        assert Exact.solve("1x+1y=1; 2x+2y=3").isEmpty();
        assert Exact.solve("сочетания из 10 по 3").equals("120");
        assert Exact.solve("размещения из 10 по 3").equals("720");
        assert Exact.solve("биномиальная вероятность из 3 по 2 p=0.5").equals("0.375");
        assert Exact.solve("генеральная дисперсия (2,4)").equals("1");
        assert Exact.solve("выборочная дисперсия с поправкой (2,4)").equals("2");
        assert Exact.solve("корреляция пирсона X=(1,2,3) Y=(4,3,2)").equals("-1");
        assert Exact.solve("наклон мнк X=(1,2,3) Y=(4,6,8)").equals("2");
        assert Exact.solve("константа мнк X=(1,2,3) Y=(4,6,8)").equals("2");
        assert Exact.solve("наклон мнк X=(1,1) Y=(4,6)").isEmpty();
        assert Exact.solve("95% доверительный интервал среднего при известном σ=10, n=100, среднее=0 (нормальное распределение)").startsWith("[-1.959");
        assert Exact.solve("вклад 100 под 10% годовых на 2 года с ежегодной капитализацией").equals("121");
        assert Exact.solve("эластичность спроса по цене при изменении спроса на -10% и цены на 5%").equals("-2");
        assert Exact.solve("Переведите 1111 из двоичной в шестнадцатеричную систему").equals("F");
        assert Exact.solve("эквивалентны ли ¬(P∧Q) и ¬P∨¬Q").equals("Да");
        assert Exact.solve("таблица истинности P→Q").endsWith("11110011");
        assert Exact.solve("таблица истинности P∧").isEmpty();
        assert Exact.solve("На карте масштаба 1:200000 отрезок равен 3 см. Сколько это километров?").equals("6");
        assert Exact.solve("В городе A (UTC+3) сейчас 1:00. Который час в городе Б (UTC-5)? Дай час от 0 до 23.").equals("17");
        assert Exact.solve("Тело движется из состояния покоя с ускорением 3 м/с². Какова скорость через 4 с в м/с?").equals("12");
        assert LocalMath.solve("Вычислите определённый интеграл от 0 до 2 функции 3x² +2x.").equals("12");
        assert Risk.gain(.03,.60,.05)<0&&Risk.gain(.35,.60,.05)>0;
        assert Risk.estimate(13,4,Review.LUNA,true)>Risk.estimate(13,4,Review.LUNA,false);
        String valid="1. Выберите метод\n1) один\n2) два\n3) три\n4) четыре";
        assert Risk.blocks(valid,Collections.singleton("1")).size()==1;
        for(String invalid:new String[]{valid.replace("2)","3)"),valid.replace("метод","рисунок"),valid+" □",valid+"\n1. второй номер"})
            assert Risk.blocks(invalid,Collections.singleton("1")).isEmpty();
        assert Risk.route(Review.LUNA,13,4,"Психология").equals(Review.TERRA);
        assert Risk.route(Review.LUNA,15,2,"Макроэкономика").equals(Review.TERRA);
        assert Risk.route(Review.LUNA,15,2,"Микроэкономика").equals(Review.LUNA);
        assert Risk.route(Review.LUNA,4,4,"1) скорость\n2) путь").equals(Review.SOL);
        assert Risk.route(Review.LUNA,4,1,"1) скорость").equals(Review.LUNA);
        assert Risk.route(Review.LUNA,12,4,"").equals(Review.SOL);
        assert Risk.calibrated(13,4,Review.LUNA,88,true,"причина")>Risk.calibrated(13,4,Review.LUNA,99,false,"причина");
        assert Risk.logit(15,2,Review.LUNA,false,"ВВП")!=Risk.logit(15,2,Review.LUNA,false,"");
        assert Risk.RESCUES[0][0][2]==6&&Risk.RESCUES[0][2][0]==0;
        assert StudyRoute.identify("Астрономия")==19&&StudyRoute.identify("Деловая этика")==23;
        assert Risk.route(Review.LUNA,23,4,"Деловая этика").equals(Review.TERRA);
        assert Risk.route(Review.TERRA,20,4,"Религиоведение").equals(Review.LUNA);
        String full="1. Какой метод относится к эмпирическим?\n1) A\n2) B\n3) C\n4) D";
        assert Risk.standalone(full);
        assert !Risk.standalone(full.replace("Какой метод","Какой метод по тексту"));
        assert !Risk.standalone(full.replace("4) D","4) B"));
        assert !Risk.standalone(full.replace("Какой метод относится к эмпирическим?","Сокращение спроса."));
        Review.Item abstain=item("Недостаточно данных",10);
        abstain.recheck=true;abstain.consider(item("2",96),false);
        assert !abstain.complete&&abstain.escalateConflict();
        abstain.consider(item("1",97),true);assert !abstain.complete;
        abstain.consider(item("2",96),false);abstain.consider(item("2",99),true);
        assert abstain.complete&&abstain.answer.equals("2");
        Review.Item uncertain=item("4",92);uncertain.ambiguous=true;
        assert !Risk.challenge(uncertain,false,0)&&Risk.challenge(uncertain,true,0);
        assert !Risk.challenge(uncertain,true,1);
        assert StudyRoute.identify("Связи с общественностью")==24;
        assert StudyRoute.identify("Статистика")==26;
        assert Handbook.search("Какая разница между паблисити и рекламой?",24).get(0).title.contains("14.4");
        assert Handbook.search("Сравните деонтологию и утилитаризм Канта и Милля",25).size()==2;
        assert Handbook.search("Найдите силу тока",4).isEmpty();
        for(Handbook.Entry entry:Handbook.all())assert entry.url.startsWith("https://");
        Review.Item sample=item("2",90);
        double v3=RiskV3.estimate(13,4,Review.LUNA,sample,"Какой метод относится к эмпирическим?",full);
        assert v3>0&&v3<1&&RiskV3.estimate(13,4,Review.LUNA,sample,"",null)==-1;
        assert RiskV3.estimate(13,4,Review.LUNA,item("2",99),"Какой метод относится к эмпирическим?",full)<v3;
        assert RiskV3.overlap(RiskV3.terms("финансы и рынок"),RiskV3.terms("рынок"))==.5;
        Review.Item trap=item("2",90);
        trap.balance("Что НЕ относится к группе?",13,4);
        assert trap.needs();
        Review.Item clear=item("3",99);
        clear.balance("Дайте определение",13,4);
        assert !clear.needs();
        clear.consider(null,false);
        assert clear.conflict&&!clear.escalateConflict();
        trap.consider(item("3",96),false);
        assert trap.escalateConflict();
        Review.Item x=item("40",95);
        x.assess("7 × 6 = ?",1);
        assert x.bad&&x.needs();
        Review.Item y=item("42",95);y.assess("7 × 6 = ?",1);
        x.consider(y,false);
        assert x.answer.equals("42")&&x.original.equals("40");
        Review.Item z=item("41",50);
        z.consider(item("42",95),false);
        assert z.conflict&&z.answer.equals("41");
        z.consider(item("43",95),true);
        assert z.conflict&&z.answer.equals("41");
        z.consider(item("42",95),true);
        assert !z.conflict&&z.answer.equals("42");
        assert !item("Недостаточно данных",99).complete;
        assert Review.fragment("1. 2 + 3 = ?\n2. 4 + 5 = ?","2",true).equals("4 + 5 = ?");
        Map<String,Review.Item> split=new LinkedHashMap<>();
        split.put(x.id,x);
        Review.detectMissing(split,"16-4. Вычислите 7 × 6 = ?\n16-5. Решите 2x = 20.");
        assert split.size()==2&&split.get("16-5").needs();
        assert Review.primary(1,3).equals(Review.LUNA);
        assert Review.primary(3,5).equals(StudyRoute.MINI);
        assert Review.primary(14,4).equals(Review.TERRA);
        assert Review.primary(18,4).equals(Review.SOL);
        try{Review.parse("{\"tasks\":[]}");throw new AssertionError();}catch(JSONException ok){}
        System.out.println("PASS risk, independent check, conflicting answers, OCR, correction, missing data, routing");
        JSONObject payload=ChatStream.payload("sample","Q",Arrays.asList("ABC"));
        assert payload.getBoolean("stream")&&!payload.getBoolean("store")&&!payload.has("max_output_tokens");
        String delta="data: {\"type\":\"response.output_text.delta\",\"delta\":\"42\"}\n\n";
        String done="data: {\"type\":\"response.completed\",\"response\":{\"usage\":{\"input_tokens\":15,\"output_tokens\":8}}}\n";
        Usage u=new Usage();
        assert ChatStream.read(new BufferedReader(new StringReader(delta+done)),u,t->{}).equals("42");
        assert u.input==15&&u.output==8;
        for(String bad:new String[]{delta,delta+"data: [DONE]\n","data: {\"type\":\"response.failed\"}\n",done}){
            try{ChatStream.read(new BufferedReader(new StringReader(bad)),u,t->{});throw new AssertionError();}
            catch(Vision.Problem ok){}
        }
        KeyPairGenerator gen=KeyPairGenerator.getInstance("RSA");gen.initialize(2048);
        KeyPair pair=gen.generateKeyPair();RSAPublicKey pub=(RSAPublicKey)pair.getPublic();
        JSONArray keys=new JSONArray().put(new JSONObject().put("kid","k").put("kty","RSA")
            .put("n",enc(pub.getModulus().toByteArray())).put("e",enc(pub.getPublicExponent().toByteArray())));
        String content=enc("{\"alg\":\"RS256\",\"kid\":\"k\"}")+"."+enc(new JSONObject().put("exp",System.currentTimeMillis()/1000+60)
            .put("iss",ChatAccount.ISSUER).put("aud","client").put("nonce","n").put("sub","user").toString());
        Signature sig=Signature.getInstance("SHA256withRSA");sig.initSign(pair.getPrivate());sig.update(content.getBytes("US-ASCII"));
        byte[] signature=sig.sign();String jwt=content+"."+enc(signature);
        assert ChatAccount.verify(jwt,"client","n",keys).equals("user");
        signature[0]^=1;
        for(int i=0;i<3;i++){
            try{ChatAccount.verify(i==0?content+"."+enc(signature):jwt,i==1?"bad":"client",i==2?"bad":"n",keys);throw new AssertionError();}
            catch(GeneralSecurityException ok){}
        }
        System.out.println("PASS ChatGPT image payload, completed and interrupted SSE, signed JWT, invalid signature, audience and nonce");
    }
}
