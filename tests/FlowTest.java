// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import org.json.*;
public class FlowTest {
    public static void main(String[] args)throws Exception{
        String quiz="Маркетинг / Вуз\n1. Что является частью плана?\n1) Текст\n2) Цена\n3) Рынок\n4) Спрос\n";
        String tail="2. Назовите подходящий термин:\n1) Итог\n2) Сбор\nРасчёт\n3)\nУведомления\n4)";
        assert TaskDetector.likely(quiz+tail);
        assert TaskDetector.likely(quiz+tail.replace("Уведомления","Поиск вариантов"));
        assert !TaskDetector.likely("Уведомления\n"+quiz+tail);
        assert !TaskDetector.likely(quiz+tail.replace("Уведомления","Код подтверждения"));
        assert !TaskFlow.cut(quiz+tail);
        assert RussianChoice.normalize(quiz+tail).endsWith("4) Уведомления\n");
        assert TaskFlow.cut(quiz+tail.replace("Уведомления\n",""));
        assert TaskFlow.cut(quiz+tail.replace("Расчёт\n3)","3) Расчёт"));
        assert TaskFlow.cut("Задание 2. Выберите ответ:\nА) Москва");
        assert TaskFlow.cut("Решите уравнение 2x +");
        assert TaskFlow.cut("Найдите сумму, если");
        assert TaskFlow.cut("Что из перечисленных вариантов верно?");
        assert TaskFlow.related("Задание 1. Вопрос\nЗадание 2. Дано:", "Задание 2. Продолжение");
        assert !TaskFlow.related("Найдите значение 2 +","Сегодня отличная погода");
        assert !TaskFlow.cut("Сколько будет дважды два?");
        assert !TaskFlow.cut("Выберите столицу Франции:\nА) Лондон\nБ) Париж");
        String list="Формат отчета включает:\nВводные сведения\nСводные данные\nВыводы";
        assert TaskDetector.likely(list)&&!TaskFlow.cut(list);
        assert TaskFlow.delay("Вычислите объем, если")==45000;
        assert TaskFlow.delay("Чему равен косинус нуля?")==10000;
        assert TaskFlow.continuation("Укажите свойства металлов:","a) Блеск\nb) Пластичность\nc) Прозрачность");
        assert !TaskFlow.continuation("Сколько дней в году?","Кто автор романа?");
        assert !TaskFlow.continuation("Найдите массу, если","Настройки\nWi-Fi\nBluetooth");
        assert TaskDetector.likely("Назначение акселерометра заключается в\nOa\nOb\nOc\nod\nизмерении ускорения\nрегистрации времени\nоценке объема\nрасчете плотности");
        assert !TaskDetector.likely("Повестка встречи включает ...\na. Обед\nb. Регистрация\nc. Подведение итогов");
        assert TaskFlow.continuation("Вычислите площадь, если","высота равна 6 м, основание равно 8 м. Ответ округлите.");
        assert !TaskFlow.continuation("Вычислите площадь, если","Решите уравнение 8x = 3.");
        assert TaskFlow.continuation("Выберите ответ:\nО 1. Пять","[З 2. Десять\nО 3. Пятнадцать",2);
        assert TaskDetector.visualQuiz("Как изменится температура?\nО d) Уменьшится",4);
        assert !TaskDetector.visualQuiz("Настройки\nЗвук\nЭкран\nСеть",4);
        String rows="\nКарточки\nСетка\nСписок\nТаблица";
        for(String menu:new String[]{
                "Виды отображения каталога"+rows,
                "Выберите вид каталога:"+rows.replace("\n","\r\n☐ "),
                "Способы сортировки файлов\n\nПо имени\n\nПо дате\n\nПо размеру",
                "Choose a view:\n□ Grid\n□ Cards\n□ Details",
                "Choose а view:\nо\nCards\nGrid\nRows\nDetails",
                "Vtew mode\nо\nо\nо\nCompact\nSimple\nDetailed",
                "Select а layout\nо\nо\nGrid\nList\nTable\nGallery",
                "Sort by\nName\nSize\nModified",
                "Display options:\nCompact\nGrid\nList"}){
            assert TaskDetector.interfaceScreen(menu):menu;
            assert !TaskDetector.likely(menu)&&!TaskDetector.visualQuiz(menu,4):menu;
            assert !TaskFlow.needsMore(menu)&&!TaskFlow.continuation("Выберите верные ответы:",menu,4):menu;
        }
        for(String exercise:new String[]{
                "Виды химической связи\nКовалентная\nИонная\nМеталлическая",
                "Какой вид каталога выбрать?"+rows,
                "Виды отображения каталога:\na) Карточки\nb) Сетка\nc) Список",
                "Display options:\nWhich one is correct?\nGrid\nList",
                "Выберите верное утверждение:"+rows}){
            assert !TaskDetector.interfaceScreen(exercise):exercise;
            assert TaskDetector.likely(exercise)||TaskDetector.visualQuiz(exercise,4):exercise;
        }
        assert !TaskDetector.visualQuiz("Меню в кафе\nСуп\nРис\nМорс",4);
        assert !TaskFlow.continuation("Выберите столицу:\nа) Осло\nб) Рим\nв) Прага\nг) Минск",
                "Мой список\nСалат\nВода\nХлеб\nСыр",4);
        assert !TaskFlow.continuation("Укажите страны:\nИспания\nПольша","Мои покупки\nСыр\nЧай",2);
        assert TaskFlow.continuation("Укажите права покупателя:","оооо\nОбмен\nВозврат\nРемонт\nКомпенсация",4);
        assert TaskFlow.continuation("Укажите один ответ. Что измеряет барометр?\nДавление","Силу\nДлину\nВремя",3);
        assert TaskDetector.optionsPage("С] З. Равнина\nб] 4. Холм");
        assert !TaskFlow.continuation("Выберите единицы:","Наш список\nКнига\nТетрадь\nКарандаш",3);
        assert TaskFlow.optionTail("б З. Сила\n[2 4. Масса");
        assert TaskFlow.needsMore("Какие материалы относятся к проводникам");
        assert !TaskFlow.needsMore("Какие материалы относятся к проводникам?");
        String gap="Основная цель моделирования заключается в";
        String answers="построении схемы процесса\nзамене исходного объекта моделью\nописании его свойств\nпоиске зависимостей";
        String column="\nа.\nЬ.\nс.\n"+answers;
        for(String page:new String[]{
                gap+" ...\n☐ a. Первый\n☐ b. Второй\n☐ c. Третий",
                gap+"\nО а. первом\nО Ь. втором\nО с третьем\nО 4. четвёртом",
                gap+" ."+column, gap+" ...\nо\nо"+column,
                "The main purpose of this method is ...\na.\nb.\nc.\nFirst choice\nSecond choice\nThird choice"}){
            assert TaskDetector.choices(page):page;
            assert TaskDetector.likely(page):page;
            assert !TaskFlow.cut(page):page;
        }
        assert !TaskDetector.likely(gap+" ...");
        assert !TaskDetector.likely(gap+" .\nа.\nЬ.\nс.\nпервая строка");
        assert !TaskDetector.likely(gap+" ...\na.\nb.\nc.\nпервая строка");
        assert !TaskDetector.likely("Заметки о проекте\na. Обсуждение\nb. Продолжение...");
        assert !TaskDetector.likely("Оглавление\n"+gap+" ."+column);
        assert !TaskDetector.likely("Продолжение статьи...\n"+answers);
        assert !TaskDetector.likely("Настройки\nВыберите язык...\na.\nb.\nc.\nРусский\nEnglish\nDeutsch");
        assert !TaskFlow.related("Найдите сумму, если",list);
        assert !TaskFlow.cut("Выберите вариант: a. Москва b. Санкт-Петербург c. Казань");
        assert !TaskFlow.cut("Выберите вариант:\nа. первый (по тексту\nб. второй\nв. третий,");
        assert !TaskFlow.cut("Что означает символ ( в тексте?");
        assert !TaskFlow.cut("Найдите значение 7 × 6 =");
        assert !TaskFlow.cut("Какова вероятность события В");
        assert !TaskFlow.cut("Продолжите пословицу: тише едешь…");
        assert TaskFlow.cut("Выберите ответ:\nа) Земля\nб)");
        assert TaskFlow.cut("Задание 12.");
        assert TaskFlow.cut("Вычислите 12 ×");
        assert !TaskDetector.likely("Параметры приложения включают:\nНастройки\nУведомления\nПрофиль");
        assert !TaskDetector.likely("План на сегодня:\nСходить в магазин\nКупить хлеб\nПрочитать книгу");
        assert TaskFlow.cut("Выберите планету\nА. Земля\nБ)");
        assert TaskFlow.cut("Вычислите массу тела, если она равна");
        assert TaskFlow.cut("Choose the correct answer:");
        assert TaskFlow.cut("Что из перечисленного относится к");
        assert TaskFlow.cut("Найдите значение 8x —");
        assert TaskFlow.cut("Сколько времени прошло, если поезд проехал");
        assert !TaskFlow.cut("Выберите два города:\nа. Казань\nь. Тула");
        assert !TaskFlow.cut("Что такое C++");
        assert !TaskFlow.cut("Упростите 7 × (5 + 8)-");
        assert !TaskFlow.related("Задача 10. Масса равна 10 кг,","Объясните строение клетки.");
        assert TaskFlow.related("Задание 6. Длина равна 3 см,","а ширина равна 4 см. Найдите площадь.");
        assert !TaskFlow.related("Определите", "Какова температура кипения воды?");
        assert !TaskFlow.related("Найдите 4 +","Чат\nКогда придешь?");
        assert TaskFlow.cut("Решите задачу, если путь равен");
        assert TaskFlow.cut("Сколько будет 18 х");
        assert TaskFlow.cut("Найдите скорость\nпри расстоянии 120 км и времени заезда, если");
        assert TaskFlow.cut("Вычислите\n(7 + 4");
        assert !TaskFlow.cut("Решите уравнение 7x = 42");
        assert TaskDetector.likely("Кто написал стихотворение «Парус»?");
        assert !TaskFlow.related("Упражнение 16. Составьте предложение со словами","В чём особенности обмена веществ?");
        assert TaskFlow.cut("Вычислите силу, если известны ускорение и");
        assert TaskFlow.cut("Определите, при каких значениях t");
        assert !TaskFlow.cut("Найдите длину стороны В");
        assert !TaskDetector.likely("Выберите языковую версию\nEnglish\nРусский");
        assert TaskDetector.likely("Выберите верный ответ\nРусский\nEnglish");
        assert TaskDetector.likely("Посчитайте число способов");
        assert TaskDetector.likely("Кто автор стихотворения\nА) Пушкин  Б) Лермонтов");
        assert TaskFlow.cut("Решите уравнение\n2 × 4");
        assert !TaskFlow.cut("Найдите вероятность события В");
        assert TaskFlow.cut("Определите площадь комнаты в");
        assert TaskFlow.inWindow(4,45004)&&!TaskFlow.inWindow(4,45005);
        assert TaskFlow.related("Задание 3. Выберите ответ:","А) Москва\nБ) Тула");
        assert TaskFlow.related("Решите уравнение 2x +","3 = 11");
        assert !TaskFlow.related("Задание 3. Выберите ответ:","Задание 4. Сколько будет 3+3?");
        assert !TaskFlow.related("Решите уравнение 2x +","Пароль и настройки");
        assert !TaskFlow.related("Продолжение следует","Продолжение следует");
        assert !TaskFlow.related("Укажите ответ:","Сколько будет 2 + 3?");
        JSONObject row=new JSONObject().put("answer","1. Луна\n2. Земля").put("input",100).put("cost",0.001);
        assert TaskFlow.topics(row).size()==3;
        assert TaskFlow.joins(0,5000)&&TaskFlow.remaining(5000,10000)==5000;
        assert !TaskFlow.joins(5000,15000)&&TaskFlow.remaining(5000,15001)==0;
        JSONObject multi=new JSONObject().put("answer","Ответы\n1) А\n2) Б\n\nПояснения\n1) Начало\nВторая строка\nОкончание\n2) Другая причина");
        assert TaskFlow.topics(multi).get("1").endsWith("Окончание");
        assert TaskFlow.topics(multi).get("2").endsWith("Другая причина");
        assert TaskFlow.topics(multi).get(TaskFlow.ALL).equals(multi.getString("answer"));
        assert TaskDetector.likely("Столица европейской страны\n1) Париж\n2) Москва\n3) Берлин");
        String ocr="Единица измерения мощности в СИ\nа) Вольт\n6) Ньютон\nв) Джоуль\nг) Ватт";
        assert TaskDetector.likely(ocr);
        assert TaskDetector.likely(ocr.replace("а)","a)"));
        assert TaskDetector.likely("Пример операционной системы для компьютера\nа) Excel\n6) Firefox\nB) Chrome\nr) Linux");
        assert !TaskDetector.likely(ocr.replace("в)","д)"));
        assert !TaskDetector.likely("Настройки\n"+ocr);
        assert !TaskDetector.likely("Меню на сегодня\nа) Хлеб\n6) Чай");
        assert TaskDetector.likely("x² + 3x");
        assert !TaskDetector.preferRetry("Настройки","Решите уравнение");
        assert TaskDetector.preferRetry("","Найдите сумму");
        for(int cap:new int[]{180,230,960}){
            String line="A".repeat(cap/2);
            String full=line+"\n"+"B".repeat(cap);
            assert AnswerSections.preview(full,cap).equals(line+Words.previewMore());
            String emoji="A".repeat(cap-Words.previewMore().length()-1)+"😎"+"B".repeat(cap);
            assert !AnswerSections.preview(emoji,cap).contains("\uD83D");
            assert AnswerSections.preview(line,cap).equals(line);
        }
        assert AnswerSections.preview(multi.toString(),60).length()<=60;
        for(int i=0;i<8;i++)TaskFlow.append(row,"2",new JSONObject().put("q","секрет"+i).put("a","да").put("cost",0.001).put("input",4));
        assert !TaskFlow.prompt(row,"1","Что?").contains("секрет");
        String p=TaskFlow.prompt(row,"2","Почему?");
        assert p.contains("секрет7")&&!p.contains("секрет1")&&!p.contains("Луна");
        assert row.getInt("input")==132&&Math.abs(row.getDouble("cost")-0.009)<1e-8;
        assert TaskFlow.prompt(row,"16-4","Почему?").contains("16-4");
        JSONObject abstain=new JSONObject().put("complete",false).put("after","Не хватает данных");
        row.put("reviews",new JSONArray().put(abstain));
        assert !TaskFlow.incomplete(row.put("answer","Недостаточно данных. Не указано стандартное отклонение."));
        assert !TaskFlow.incomplete(row.put("answer","Не хватает данных. Условие не обрезано."));
        assert !TaskFlow.incomplete(row.put("answer","В условии отсутствует скорость, пришлите её значение."));
        assert TaskFlow.incomplete(row.put("answer","Обрезаны варианты ответа."));
        assert TaskFlow.incomplete(row.put("answer","Не видно нижней части условия."));
        assert TaskFlow.incomplete(row.put("answer","Пришлите продолжение."));
        assert TaskFlow.incomplete(row.put("answer","Отсутствует рисунок к заданию 1."));
        row.put("answer","Недостаточно информации");
        assert TaskFlow.incomplete(row.put("reviews",new JSONArray().put(abstain.put("after","Таблица обрезана"))));
        java.util.Map<String,Object> data=new java.util.HashMap<>();
        data.put("provider","OPENAI");data.put("useChat",true);
        data.put("chat.model","test");data.put("chat.secret","mock");
        data.put("strategy","compare");
        Config c=SmartTest.config(data);
        Plan plan=new Plan(c,"test");
        assert plan.targets.size()==1&&plan.targets.get(0).subscription()&&plan.fallback==null;
        c.sessionAuto=true;assert c.autoSeries();c.sessionAuto=null;assert !c.autoSeries();
        System.out.println("TaskFlow OK");
    }
}
