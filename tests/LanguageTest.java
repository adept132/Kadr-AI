// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import java.util.Locale;
import java.lang.reflect.Method;
import org.json.JSONObject;

public class LanguageTest {
    public static void main(String[] args) throws Exception {
        Locale ru=Locale.forLanguageTag("ru-RU");
        assert !Words.useEnglish(0,ru) && Words.useEnglish(0,Locale.UK);
        assert Words.useEnglish(0,Locale.FRANCE);
        Words.select(1,Locale.US);
        assert Config.defaultPrompt().contains("по-русски");
        assert Provider.LOCAL.toString().contains("Локальная");
        String previous=new AnswerSections("Ответы\n1) 42\n\nПояснения\n1) 6 × 7").display();
        assert !Words.batchHint(0).contains("45")&&Words.batchHint(1).contains("2 снимка");
        assert Words.batchHint(4).contains("5 снимков")&&Words.batchHint(5).contains("45");
        assert Words.statsSummary(3,0,3,-1).contains("Без цены 3")&&!Words.statsSummary(3,0,3,-1).contains("$0");
        assert Usage.compact(0).equals("$0")&&Usage.compact(0.000123).equals("$0.000123");
        assert Usage.compact(10).equals("$10")&&Usage.compact(0.0000001).startsWith("<");
        Words.select(2,ru);
        assert !Words.batchHint(0).contains("45")&&Words.batchHint(2).contains("3 screenshots");
        assert Words.batchHint(5).contains("45")&&Words.connectionError("HTTP 403").contains("denied");
        int count=0;
        for(Method m:Words.class.getDeclaredMethods()) {
            if (m.getParameterCount()!=0 || m.getReturnType()!=String.class || m.isSynthetic())continue;
            String text=(String)m.invoke(null);
            assert !text.trim().isEmpty()&&!text.matches("(?s).*[а-яА-ЯёЁ].*"):m.getName();
            count++;
        }
        assert count>1400;
        for(String route:Plan.STRATEGIES){
            String pool=Plan.modelPool(route,Smart.BALANCE);
            assert pool.isEmpty()==Plan.fields(route).contains("fallback");
            assert !Words.modelRule(route).matches("(?s).*[а-яА-ЯёЁ].*");
            assert Words.manualModelNote(pool).contains(pool);
        }
        assert Plan.modelPool("study",0).contains("GPT-6 Luna / GPT-5.4 mini");
        assert Plan.modelPool("audit",0).contains("Luna");
        assert Plan.modelPool("smart",Smart.FREE).equals(Smart.modes()[Smart.FREE]);
        assert Config.defaultPrompt().contains("in English") && Config.formats()[0].equals("Custom instructions");
        assert Provider.LOCAL.toString().startsWith("Local");
        assert new AnswerSections(previous).display().startsWith("Answers\n");
        String content="**Answers**\n1) 11\n2) 42\n\n**Explanations**\n1) 5 + 6\n2) 6 × 7";
        AnswerSections sections=new AnswerSections(content);
        assert sections.structured && sections.answers.equals("1) 11\n2) 42") && sections.details.contains("6 × 7");
        String followup=TaskFlow.prompt(new JSONObject().put("answer",content),"2","Why?");
        assert followup.contains("English") && followup.contains("42") && !followup.contains("11"):followup;
        assert TaskDetector.likely("Which number is prime?\nA) 4\nB) 7");
        assert !TaskDetector.likely("Settings\nNotifications\nBattery\nBluetooth");
        assert !TaskFlow.cut("Which number is prime?\nA) 4\nB) 7");
        assert TaskFlow.cut("Find the area if") && TaskFlow.cut("Problem 2. Calculate 5 +");
        assert TaskFlow.related("Problem 7. Find x if","Problem 7. x + 3 = 10");
        assert !TaskFlow.related("Problem 7. Find x if","Problem 8. Calculate 2 + 2");
        assert TaskFlow.missingPage("Answer options are cut off.");
        assert !TaskFlow.missingPage("Insufficient data. The standard deviation is not given.");
        assert !TaskFlow.missingPage("The text is not cropped.");
        assert TaskFlow.missingPage("Обрезаны варианты ответа.");
        assert LocalMath.page("Question 1. What is 17 + 8?\nProblem 2. Calculate 3 × 7?").equals("1) 25\n2) 21");
        assert LocalMath.page("Найдите 2 + 2").equals("4");
        assert LocalMath.solve(Words.demoIntegral()).equals("3x^4 + C"):LocalMath.solve(Words.demoIntegral());
        assert LocalMath.solve("Find the derivative of x^2").equals("2x");
        assert LocalMath.dimensions("N = kg*m/s^2").equals("Dimensions match");
        assert Exact.solve("Mean (4,6)").equals("5");
        assert Exact.solve("Convert 1010 from binary to decimal").equals("10");
        assert StudyRoute.identify("World history")==8 && StudyRoute.identify("Computer science")==3;
        assert StudyRoute.identify("Political science and sociology")==14;
        assert StudyRoute.level("University olympiad")==5 && StudyRoute.level("High school")==2;
        assert !Handbook.search("What is market segmentation?",21).isEmpty();
        assert Plan.vote("Answer: B").equals("b");
        String normal=NormalBounds.estimate("Normally distributed with mean 50 mm. In practice at least 32 mm and at most 68 mm. Find the probability: a) greater than 55 mm; b) less than 40 mm.", "Insufficient data");
        assert normal.contains("20.23") && normal.contains("4.78"):normal;
        Words.select(0,ru);
        assert Config.formats()[0].equals("Своя инструкция") && Provider.LOCAL.toString().contains("Локальная");
        assert new AnswerSections(content).display().startsWith("Ответы\n");
        System.out.println("PASS RU/EN switch, "+count+" text methods, prompts, history, grouping, routing and calculations");
    }
}
