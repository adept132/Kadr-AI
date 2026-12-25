// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.util.*;
import org.json.*;

class StudyTest {
    public static void main(String[] args) throws Exception {
        assert Plan.agreement(Arrays.asList("Ответ: Б","Б) Сахар","В"))==2;
        assert Plan.agreement(Arrays.asList("2\nПояснение","**2**","1"))==2;
        assert Plan.agreement(Arrays.asList("17 суток","17 лет"))==1;
        assert Plan.agreement(Collections.emptyList())==0;
        assert Plan.classify("Найдите площадь фигуры").equals("math");
        assert Plan.classify("Что показывает график функции y=3x?").equals("charts");
        assert Plan.classify("???").equals("unclear");
        assert Plan.classify("Что называют периодом колебания?").equals("primary");
        for (Provider p:Provider.values()) {
            Plan.Target target = new Plan.Target(p,"test-id",p.endpoint);
            assert target.encode().equals(Plan.Target.parse(target.encode()).encode());
            for(int count: new int[]{0,1,2,5}) {
                List<String> images=new ArrayList<>();
                for(int i=1;i<=count;i++) images.add("ImageNumber"+i);
                String payload=p.payloadFor("test","Q",images);
                JSONObject doc=new JSONObject(payload);
                JSONArray parts=p==Provider.GEMINI?doc.getJSONArray("contents").getJSONObject(0).getJSONArray("parts"):
                    doc.getJSONArray("messages").getJSONObject(0).getJSONArray("content");
                assert parts.length()==count+1;
                for(int i=1;i<=count;i++) assert parts.getJSONObject(p==Provider.GEMINI||p==Provider.CLAUDE?i-1:i)
                    .toString().contains("ImageNumber"+i);
            }
        }
        assert Arithmetic.check("Вычислите (45 - 9) × 3 = ?\n1) 102\n2) 108").endsWith("108 · вариант 2");
        assert Arithmetic.check("Вычислите 37 + 58 = ?\n1) 98 2) 93\n3) 105 4) 95").endsWith("вариант 4");
        assert Arithmetic.check("√169 = ?").endsWith("13");
        assert Arithmetic.check("1,5 × 18 = ?").endsWith("27");
        assert Arithmetic.check("2³ + 3² = ?").endsWith("17");
        for(String bad:new String[]{"1/0 = ?","12 + = ?","2 + 3 = ?\n3 + 4 = ?","x² + 3 = ?","2 * 4 кг = ?"})
            assert Arithmetic.check(bad).isEmpty():bad;
        assert Feedback.sources("a · с. 1","[a · с. 2]").contains("вне");
        assert Feedback.sources("a · с. 1","[a · с. 1]").contains("проверены");
        List<JSONObject> ratings=new ArrayList<>();
        for(int i=1;i<=5;i++){
            ratings.add(new JSONObject().put("category","math").put("runs",new JSONArray()
                .put(new JSONObject().put("model","a").put("rating",1))
                .put(new JSONObject().put("model","b").put("rating",-1))));
            assert Feedback.preferMain(ratings,"a","b","math")== (i==5);
            assert !Feedback.preferMain(ratings,"a","b","charts");
        }
        for(String q:new String[]{"Какой металл жидкий при 20 °C?", "Вычислите интеграл", "1) Тетрадь 2) Ручка",
                "16-4. Случайная величина", "3 + 5 = ?", "Solve for x", "Укажите ВСЕ x", "√169"})
            assert TaskDetector.likely(q):q;
        for(String s:new String[]{"", "Настройки\nBluetooth", "Лекция о моделях", "Профиль\nПоиск",
                "Своя инструкция\nВход: 400 Выход: 50\nСколько будет 4+4?"})
            assert !TaskDetector.likely(s):s;
        assert TaskDetector.likely("Выберите язык программирования.\nа) Java б) CSS");
        assert !TaskDetector.likely("Выберите язык интерфейса\nРусский\nАнглийский");
        assert TaskDetector.likely("Округлите число до целых.");
        assert TaskDetector.likely("Тест\n1. Кислород\n1) газ\n2) металл\n2. Натрий\n1) газ\n2) металл");
        System.out.println("PASS task filter questions, choices, formulas and non-task screens");
        assert Config.formatAnswer(1,"3) 950").equals("3");
        assert Config.formatAnswer(1,"2) Тихий").equals("2");
        assert Config.formatAnswer(1,"1) А 2) Б").equals("1) А 2) Б");
        assert Config.formatAnswer(1,"1) А\n2) Б").equals("1) А\n2) Б");
        assert Config.formatAnswer(2,"3) 950").equals("3) 950");
        assert !TaskDetector.likely("Чат\nПривет, как дела?");
        for(String t:new String[]{"Погода\nКиров +8 °C","Доход + 200 руб.","Выберите язык интерфейса\nEnglish\nРусский",
                "Почта\nКак решить вопрос?","Содержание\n1. Урок\n2. Источники","Удалить папку?\nОтмена\nУдалить",
                "Чат\nСколько денег нужно?","Настройки\nВыберите режим"})assert !TaskDetector.likely(t):t;
        for(String t:new String[]{"Запишите уравнение реакции.","Сформулируйте закон Ома.",
                "Какое приложение отвечает за настройки сети?","Приведите пример глагола.","Дайте определение скорости.",
                "Вставьте пропущенный знак","Продолжите ряд чисел","Какую работу совершила сила?"})
            assert TaskDetector.likely(t):t;
        AnswerSections parts=new AnswerSections("**Ответы:**\n16-4) Б\n16-5) 17\n\n**Пояснения**\n16-4) Потому что...\n16-5) Вычислим...");
        assert parts.structured && parts.summary().equals("16-4) Б  ·  16-5) 17"):parts.summary();
        assert parts.display().indexOf("16-5) 17")<parts.display().indexOf("Пояснения");
        assert new AnswerSections("Ответы: 1) А\nПояснения: текст").summary().equals("1) А");
        assert new AnswerSections("Простой ответ").display().equals("Простой ответ");
        assert Plan.agreement(Arrays.asList("Ответы\n1) а\n2) б\nПояснения\n...","Ответы\n1) а\n2) в"))==1;
        assert StudyRoute.identify("Всемирная история")==8;
        assert StudyRoute.identify("Клетки и фотосинтез")==5;
        assert StudyRoute.identify("Эконометрика")==18;
        assert StudyRoute.identify("Психология")==13;
        assert StudyRoute.identify("Социология")==14;
        assert StudyRoute.identify("Теория вероятностей")==2;
        assert StudyRoute.level("Школьная олимпиада")==3;
        assert StudyRoute.level("Олимпиада вуза")==5;
        String damaged="География Старшая школа\n1 . Река\n2. Город\n1) А\n2) Б\nЗ. Горный хребет\n4. Озеро\n5. Страна";
        String repaired=StudyRoute.repairNumbering(damaged);
        assert repaired.equals(damaged.replace("1 .","1.").replace("З.","3."));
        assert StudyRoute.repairNumbering(repaired).equals(repaired);
        for(String same:new String[]{"З. Фрейд","1. А\nЗ. Б\n4. В","2. А\nЗ. Б\n5. В","2) А\nЗ. Б\n4) В","З. Автор\n4. Вопрос"}){
            assert StudyRoute.repairNumbering(same).equals(same);
        }
        assert StudyRoute.level("История Казахстана / Старшая школа\n1. Какого профиля больше вузов?")==2;
        assert StudyRoute.level("Литература Старшая школа\n1. Автор университетским курсом")==2;
        assert StudyRoute.level("Geography / High school\nWhat university is this?")==2;
        assert StudyRoute.level("Экономика / Вуз\nШкольная олимпиада")==4;
        assert StudyRoute.level("Математика / Олимпиада вуза\nШкола")==5;
        assert StudyRoute.level("Математика / Школьная олимпиада\nКакой вуз?")==3;
        assert new StudyRoute(damaged,"История / Вуз",0,0,false,false).level==4;
        assert new StudyRoute(damaged,"История / Вуз",0,3,false,false).level==3;
        assert StudyRoute.level("Старшая школа")==2;
        assert StudyRoute.level("Найдите гомоморфизмы")==4;
        assert new StudyRoute("Математика / Школа\n12 + 45","",0,0,false,false).model.equals(Review.LUNA);
        assert new StudyRoute("Школа\n12 + 45","",0,5,false,true).model.equals(StudyRoute.MINI);
        assert new StudyRoute("Вычислите","",1,1,true,true).model.equals(StudyRoute.MINI);
        assert new StudyRoute("Математика / Школа\n1. Вычислите 36 + 8.\n2. Решите 2x = 10.","",0,0,false,false).model.equals(Review.LUNA);
        assert new StudyRoute("Формальная логика / Спецкурс\nКак обозначают истину?\n1) A\n2) Б","",0,0,false,false).model.equals(Review.LUNA);
        assert new StudyRoute("Школа\n1) 3\n2) 12","",8,0,false,true).model.equals(StudyRoute.MINI);
        assert new StudyRoute("Математика / Школа\n1. Вычислите 36 + 8.\n2. Решите 2x = 10.\n3. Найдите площадь квадрата.","",0,0,false,false).model.equals(StudyRoute.MINI);
        assert new StudyRoute("Физика / Вуз\nСколько месяцев в году?\n1) 12\n2) 23","",0,0,false,false).model.equals(Review.LUNA);
        assert new StudyRoute("Формальная логика / Спецкурс\n1) A\n2) Б","",0,0,false,false).model.equals(StudyRoute.MINI);
        assert new StudyRoute("Физика / Вуз\n1) 12\n2) 23","",0,0,false,false).model.equals(StudyRoute.MINI);
        String quiz="География / Старшая школа\n1. Столица Японии?\n1) Токио\n2) Рим\n2. Где находится Нил?\n1) Африка\n2) Европа\n3. Столица Франции?\n1) Париж\n2) Москва";
        assert new StudyRoute(quiz,"",0,0,false,false).model.equals(Review.LUNA);
        for(String risky:new String[]{"Какой объект не относится к Европе?","Укажите неверное название","Выберите все верные ответы","Докажите утверждение","Which is NOT correct?"})
            assert new StudyRoute(quiz.replace("Столица Франции?",risky),"",0,0,false,true).model.equals(StudyRoute.MINI);
        assert new StudyRoute(quiz.replace("Столица Франции?", "дополнение ".repeat(50)),"",0,0,false,false).model.equals(StudyRoute.MINI);
        assert new StudyRoute("Биология / Школа\nЧто такое фотосинтез?","",0,0,false,false).model.equals(Review.LUNA);
        assert new StudyRoute("Economics / University\nWhat is inflation?","",0,0,false,false).model.equals(StudyRoute.MINI);
        assert new StudyRoute("Economics / University\nWhat is inflation?","",0,0,false,true).model.equals(Review.LUNA);
        assert new StudyRoute("","",0,0,false,true).model.equals(StudyRoute.MINI);
        System.out.println("PASS sections, multiple tasks, discipline, levels, role switching");
        Search hybrid=new Search("Аппарат");
        hybrid.add("s","Прибор",0.9);
        assert hybrid.hits.size()==1;
        System.out.println("PASS arithmetic, labels, feedback thresholds, hybrid search");
        Search search=new Search("Как часто проводится калибровка прибора Астра?");
        search.add("page 1","Все записи хранятся десять лет.");
        search.add("page 2","Калибровка прибора Астра проводится с интервалом 17 суток.");
        assert search.hits.size()==1 && search.hits.get(0).source.equals("page 2");
        for (int i=0;i<20;i++) search.add("other","Астра");
        assert search.hits.size()==4 && search.hits.get(0).source.equals("page 2");
        Search empty=new Search("");
        empty.add("anything","фрагмент");
        assert empty.hits.isEmpty();
        System.out.println("PASS comparison, routing, search, 8 providers x 0/1/2/5 images");
    }
}
