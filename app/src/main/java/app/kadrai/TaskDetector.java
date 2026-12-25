// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.util.Locale;
import java.util.regex.*;

final class TaskDetector {
    private static final Pattern COMMAND=Pattern.compile("(?iu)(?<!\\p{L})(вычисли\\p{L}*|реши\\p{L}*|най(ди|ти)\\p{L}*|определ(и|ить)\\p{L}*|укажи\\p{L}*|выбер\\p{L}*|выбрать|отметь\\p{L}*|рассчита\\p{L}*|объясни\\p{L}*|докаж\\p{L}*|составь\\p{L}*|сравни\\p{L}*|подставь\\p{L}*|соотнеси\\p{L}*|установите|заполн\\p{L}*|округли\\p{L}*|прочитайте|ответьте|рассудите|аргументируйте|вычтите|прибавьте|обозначьте|упорядочьте|разделите|умножьте|сложите|начертите|изобразите|посчита\\p{L}*|подсчита\\p{L}*|сосчита\\p{L}*|преобразуйте|дополните|рассмотрите|охарактеризуйте|перечисли|поясни|допишите|сопоставьте|расположите|расставьте|распределите|подберите|обоснуйте|сократите|подчеркните|выделите|исправьте|расшифруйте|перепишите|восстановите|проверьте|выведите|разложите|завершите|продолжи(?:те)?|запиш(?:и|ите)|выпиш(?:и|ите)|вставь(?:те)?|выполните|назови(?:те)?|приведи(?:те)?|опиши(?:те)?|поясните|постройте|раскройте|перечислите|выразите|напишите|сформулируйте|покажите|дайте\\s+(?:\\p{L}+\\s+){0,2}(?:определение|характеристику|оценку|ответ)|сколько|как(?:ой|ая|ое|ие|ую|их|ому|им|ого|ом)|чему|перевед\\p{L}*|упрост\\p{L}*|what|which|who|when|where|why|how much|how long|how does|how do|calculate|compute|differentiate|integrate|simplify|determine|compare|explain|identify|prove|describe|write down|convert|evaluate|give an example|solve|find|choose|select|evaluate|how many)(?!\\p{L})");
    private static final Pattern OPTION=Pattern.compile("(?imu)(?:^|\\s)(?:[□☐○◯☑●]\\s*)?\\(?([1-9а-еa-fь])[).:]\\s*[^\\s]");
    private static final Pattern QUIZ_STEM=Pattern.compile("(?iu)(?:includes?|consists of|is defined as|is called|is equal to|refers to|is an example of|включа(?:ет|ют)|относ(?:ится|ятся)|явля(?:ется|ются)|называ(?:ется|ют|ются)|определяется|характеризуется|состо(?:ит|ят) из|представля(?:ет|ют) собой|подразумевает|позволяет|содерж(?:ит|ат)|верн(?:о|ы)|выбер\\p{L}*|укажи\\p{L}*|отметь\\p{L}*|из (?:перечисленных|следующих)|варианты ответа|includes?|consists? of|select|choose)");
    private static final Pattern BOX=Pattern.compile("(?m)^\\s*[□☐○◯☑●]\\s*\\S");
    // Tight crops can lose some or all dots at the end of a fill-in stem.
    private static final Pattern GAP=Pattern.compile(
        "(?iu)^.{8,}?(?:(?:заключа(?:ется|ются)|состо(?:ит|ят))\\h+в\\h*[.…]*|\\.\\.|…)\\h*(?=\\r?\\n|$)");
    // Windows OCR may emit the label column first, using Cyrillic lookalikes.
    private static final Pattern COLUMN=Pattern.compile(
        "(?imu)^\\h*[aа][.)]\\h*\\r?\\n\\h*[bбь6][.)]\\h*\\r?\\n\\h*[cсв][.)]\\h*$");
    private static final Pattern OPTION_TEXT=Pattern.compile("[\\p{L}\\d]{2,}");
    static boolean detachedOptions(String s){
        Matcher labels=COLUMN.matcher(s);
        if(!labels.find()||UI.matcher(s).find())return false;
        String stem=s.substring(0,labels.start()).trim();
        if(stem.length()<8||!(GAP.matcher(stem).find()||QUIZ_STEM.matcher(stem).find()
                ||stem.endsWith("?")||stem.endsWith(":")))return false;
        int rows=0;
        for(String line:s.substring(labels.end()).split("\\r?\\n")){
            if(OPTION_TEXT.matcher(line).find()&&++rows==3)return true;
        }
        return false;
    }
    // OCR sometimes reads labels as a separate column or drops them entirely.
    // Require an exercise stem and multiple substantive rows for an unlabelled list.
    static boolean choices(String s){
        // Do not let an isolated label consume the next label as its answer.
        if(layout(s))return true;
        if(COLUMN.matcher(s).find())return detachedOptions(s);
        Matcher labels=OPTION.matcher(s);
        char letter=0,digit=0;
        while(labels.find()){
            char id=Character.toLowerCase(labels.group(1).charAt(0));
            if(Character.isDigit(id)){
                if(digit!=0&&digit!=id)return true;
                digit=id;
            }else{
                if(letter!=0&&letter!=id)return true;
                letter=id;
            }
        }
        if(UI.matcher(s).find())return false;
        Matcher boxes=BOX.matcher(s);
        boolean marked=boxes.find()&&boxes.find();
        String[] lines=s.split("\\r?\\n");
        int rows=0;boolean stem=false;
        for(String raw:lines){
            String line=raw.trim();
            if(!stem){
                if(line.length()>=8&&(line.endsWith("?")||line.endsWith(":")||line.endsWith("："))
                        &&(marked||QUIZ_STEM.matcher(line).find()||line.endsWith("?")))stem=true;
                continue;
            }
            if(line.matches(".*[\\p{L}\\d]{2,}.*")&&++rows>=(marked?2:3))return true;
        }
        return false;
    }
    private static final Pattern MATH=Pattern.compile("(?iu)(?:\\d|(?<!\\p{L})[xyzа-я](?!\\p{L})|\\))\\s*[-+×*/÷−^=<>≤≥]\\s*(?:\\d|[xyz]|\\(|\\?)|[√∫∑]");
    private static final Pattern QUESTION=Pattern.compile("[\\p{L}\\d)](?:[»”\"'’\\]]{1,3})?\\s*\\?");
    private static final Pattern NUMBERED=Pattern.compile("(?m)^\\s*(?:№\\s*)?\\d{1,3}[-.]\\d{1,3}[.)]?\\s+\\p{L}");
    private static final Pattern UI=Pattern.compile("(?iu)(?<!\\p{L})(настройки|уведомления|галерея|скриншот|контакты|батарея|сообщения|приложения|settings|notifications|battery|bluetooth|поиск|профиль|клавиатура|чат|пароль|обновления|память)(?!\\p{L})");
    // A question or numbered list inside a dialog, chat or menu is not by
    // itself evidence of a task. Match interface elements on their own lines.
    private static final Pattern SCREEN=Pattern.compile(
        "(?ium)^\\s*(?:(?:настройки|чат|сообщения|уведомления|диалоги|контакты|переписка|галерея|профиль|календарь|погода|прогноз погоды|почта|баланс|мои счета|переводы|расписание|плейлист|содержание|оглавление|программа курса|файлы|помощь|вход в аккаунт|поиск|settings|notifications|messages|chats?|inbox)(?:[ \\t:·].{0,45})?|(?:отмена|отменить|отклонить|разрешить|оплатить|поделиться|сохранить|войти|удалить|cancel|allow|dismiss|отправить|ответить|копировать|открыть настройки)|(?:забыли пароль|введите код|код подтверждения|восстановить доступ|пароль|войти через|синхронизация|баланс[: ]|(?:выберите|изменить) (?:язык(?:$|[ \\t]+(?:интерфейса|приложения|устройства|меню|системы|отображения|ввода))|тему оформления|часовой пояс|папку|файл|аккаунт|способ оплаты)|подключение bluetooth|удалить (?:этот |эту )?|закрыть (?:окно|вкладку|документ)).*)\\s*$");
    private static final Pattern HEADER=Pattern.compile("(?iu)^(?:задани[ея]|вопрос|задача|упражнение|question|problem|task|exercise|№)\\s*№?\\s*\\d+");
    // A row of unlabelled checkboxes can be a view picker, even when its
    // title starts with a quiz-like word ("types", "choose") or ends in ':'.
    // Mixed-language OCR substitutes Cyrillic а for the article and may
    // read the i in "view" as t or l. Keep this tolerance within UI titles.
    private static final Pattern VIEW_PICKER=Pattern.compile(
        "(?iu)^(?:(?:выберите|выбрать|изменить)\\h+)?"
        +"(?:(?:(?:виды?|типы?|режимы?|способы?|параметры|варианты)\\h+)?"
        +"(?:отображения|отображение|просмотра|сортировки|сортировка|группировки|группировка)"
        +"(?:\\h+(?:каталога|файлов|папки|списка|товаров|элементов|результатов|по))?"
        +"|(?:вид|режим)\\h+(?:каталога|списка|папки)|сортировать\\h+по"
        +"|(?:(?:select|choose|change)\\h+(?:[aа]\\h+)?)?(?:(?:folder|catalog|list)\\h+)?"
        +"(?:v[itl1]ew(?: options| mode)?|layout|display options|sort by|group by|sort order))\\h*[:：]?$");
    private static boolean viewPicker(String s){
        int end=s.indexOf('\n');
        if(end<0||end>90||!VIEW_PICKER.matcher(s.substring(0,end).trim()).matches())return false;
        String items=s.substring(end+1);
        if(items.contains("?")||OPTION.matcher(items).find()||instruction(items)
                ||QUIZ_STEM.matcher(items).find()||MATH.matcher(items).find())return false;
        int rows=0;
        for(String line:items.split("\\R+")){
            String item=line.trim();
            if(item.isEmpty())continue;
            if(item.length()>40||marker(item)&&!GLYPH.matcher(item).matches())return false;
            if(OPTION_TEXT.matcher(item).find())rows++;
        }
        return rows>=2;
    }
    static boolean interfaceScreen(String raw){
        String s=raw.trim().toLowerCase(Locale.ROOT);
        if(viewPicker(s))return true;
        if(ambiguousMenu(s)&&s.matches("(?s).*(?:русский|english|deutsch|français|español)\\s*\\n\\s*(?:русский|english|deutsch|français|español).*"))return true;
        return s.contains("custom instructions")&&s.contains("input")&&s.contains("output")||s.contains("своя инструкция")&&s.contains("выход")&&s.contains("вход")||
                !HEADER.matcher(s).find()&&screenOutsideQuiz(s);
    }
    private static boolean screenOutsideQuiz(String text){
        Matcher hits=SCREEN.matcher(text);
        if(!hits.find())return false;
        // Standalone option text can coincide with a navigation label. Only
        // relax those terms on a page containing repeated numbered quizzes.
        int first=hits.start();
        // An isolated navigation noun can itself be a multiple-choice answer.
        // Never relax actual menu headings or other interface markers.
        if(first>0&&COLUMN.matcher(text.substring(0,first)).find()&&layout(text)
                &&hits.group().trim().equals("оглавление")&&!hits.find())return false;
        hits.reset();hits.find();
        do{
            if(!hits.group().trim().matches("(?u)(?:поиск(?: [\\p{L} -]{1,42})?|уведомления)"))return true;
        }while(hits.find());
        if(text.length()>24000||first==0)return true;
        Matcher questions=Pattern.compile("(?m)^\\d{1,6}\\.\\h+.{10,}").matcher(text);
        if(!questions.find()||questions.start()>=first||!questions.find())return true;
        Matcher labels=Pattern.compile("(?m)^\\h*([1-4])\\h*\\)").matcher(text);
        int expected=1,runs=0;
        while(labels.find()){
            int n=labels.group(1).charAt(0)-'0';
            if(n==1)expected=1;
            if(n!=expected){expected=1;continue;}
            if(++expected==5){runs++;expected=1;}
        }
        return runs<2;
    }
    static boolean instruction(String text){return COMMAND.matcher(text).find();}
    static boolean quizStem(String text){return QUIZ_STEM.matcher(text).find();}
    static boolean startsInstruction(String text){return COMMAND.matcher(text).lookingAt();}
    private static final Pattern SELECT_MENU=Pattern.compile("(?imu)^(?:выберите|выбрать|select|choose)\\s+[^?!.:\\n]{3,55}$");
    static boolean ambiguousMenu(String raw){
        String s=raw.trim();
        return !s.contains("?")&&SELECT_MENU.matcher(s).find()&&s.indexOf('\n')>0
            &&!OPTION.matcher(s).find()&&!BOX.matcher(s).find()&&!SELECTION_WORDS.matcher(s).find();
    }
    private static final Pattern SELECTION_WORDS=Pattern.compile("(?iu)вариант|ответ|верн|утвержден|правильн|ошиб|correct|true|false");
    // Multiple printed labels after a stem often survive OCR without the question mark.
    private static final Pattern LIST=Pattern.compile("(?imu)^[ \\t]*(?:[□☐○◯☑●]\\h*)?\\(?([1-6а-деa-e])\\h*[).:]\\h*\\p{L}");
    private static boolean optionRun(String s){
        if(UI.matcher(s).find())return false;
        Matcher m=LIST.matcher(s);
        int first=-1,next=-1,count=0;
        while(m.find()){
            int label=m.group(1).charAt(0);
            // OCR often reads Cyrillic б) as 6). Only accept it between а) and в).
            if(label=='6'&&(next=='б'||next=='b')&&count==1){next='б';label='б';}
            // Latin text in the options can switch OCR to Latin B for Cyrillic В.
            if(label=='b'&&next=='в'&&count==2&&first=='а')label='в';
            if(label=='1'||label=='а'||label=='a'){
                String stem=s.substring(0,m.start()).trim();
                if(stem.length()<12||!stem.matches("(?su).*\\p{L}{3}.*"))return false;
                first=label;count=1;
            }else if(label==next)count++;
            else count=0;
            next=label+1;
            if(count>=3&&s.substring(0,m.start()).contains(")"))return true;
        }
        return false;
    }
    static boolean retryOcr(String first){
        return first.trim().isEmpty()||!interfaceScreen(first)&&!likely(first);
    }
    static boolean preferRetry(String first,String second){
        if(second.trim().isEmpty()||interfaceScreen(first))return false;
        if(first.trim().isEmpty())return true;
        if(listScreen(first))return false;
        return !likely(first)&&likely(second)&&!interfaceScreen(second);
    }
    // Recognizers may emit one block of labels followed by a block of answers.
    // Count content rows separately so a column of empty labels cannot pass.
    private static final Pattern MARK=Pattern.compile(
        "(?iu)^\\h*(?:[□☐○◯●©☑оoп]|\\[\\]|lj|[бсcоo]\\])?\\h*\\(?[1-9a-fа-еьсз][.)_:]\\h*");
    private static final Pattern GLYPH=Pattern.compile(
        "(?iu)^(?:[оoпг©□☐○◯●☑]{1,3}\\h*[1-9a-fа-еьсзg]?|[1-9a-fа-еьсз][.)_])\\h*[.)_%]?$");
    private static final Pattern ORGANIZER=Pattern.compile(
        "(?iu)^(?:меню|расписание|заметки|повестка|оглавление|содержание|программа (?:встречи|мероприятия|семинара|конференции)|п\\.?лан (?:на|работы?|встречи?)|подготовка (?:к |отч[её]та)|список (?:дел|покупок)|agenda|to.do list|meeting notes)(?:\\s|$)");
    private static final Pattern FILL=Pattern.compile(
        "(?iu)(?:\\.{2,}|…|(?:заключа(?:ется|ются)|состо(?:ит|ят))\\h+[вb]|связан[аоы]?\\h+с|можно использовать|понимают|подразумевают|относят|равн[аоы]?|явля(?:ется|ются)|включа(?:ет|ют)|называ(?:ется|ются)|называют|применяют)\\h*[.…:]*$");
    static boolean listScreen(String raw){return ORGANIZER.matcher(raw.trim()).find();}
    static boolean stem(String raw){
        String head=raw.trim().split("\\r?\\n",3)[0];
        return head.length()>=7&&!listScreen(head)&&!UI.matcher(head).find()
                &&(FILL.matcher(head).find()||head.endsWith("?")||head.endsWith(":")
                ||QUIZ_STEM.matcher(head).find()||instruction(head));
    }
    static boolean marker(String line){return MARK.matcher(line).find()||line.matches("(?iu)^[оoп©]\\h+[а-яa-z0-9]\\h+.*")||GLYPH.matcher(line.trim()).matches();}
    // When a radio label and its text land in separate blocks, the visible
    // controls corroborate question stems even if most labels are unreadable.
    static boolean visualQuiz(String raw,int controls){
        if(controls<3||listScreen(raw)||interfaceScreen(raw))return false;
        String[] lines=raw.trim().split("\\R+");
        if(lines.length<2||lines[0].length()<8||UI.matcher(lines[0]).find())return false;
        String head=lines[0].toLowerCase(Locale.ROOT);
        if(head.endsWith("?")||instruction(head))return true;
        if(lines.length<4)return false;
        if(stem(raw)||choices(raw))return true;
        int labels=0;
        for(int i=1;i<lines.length;i++)if(marker(lines[i]))labels++;
        return labels>=2||head.matches("(?u)(?:основн\\p{L}*\\s+)?(?:типы|виды|формы|функции|факторы|признаки|примеры|причины|методы|свойства|формула|единица измерения|название|значение)\\s+.{5,}");
    }
    static boolean optionsPage(String raw){
        int marks=0,rows=0;
        for(String line:raw.trim().split("\\R+")){
            if(line.trim().isEmpty())continue;
            if(++rows==1&&!marker(line)&&line.trim().length()>7)return false;
            if(marker(line)&&++marks>=2)return true;
        }
        return false;
    }
    static boolean layout(String raw){
        String[] lines=raw.trim().split("\\R+");
        if(lines.length<4||lines[0].length()<8||listScreen(raw)||UI.matcher(lines[0]).find())return false;
        boolean gap=FILL.matcher(lines[0]).find()||FILL.matcher(lines[1]).find()&&!marker(lines[1]);
        int marks=0,rows=0,detached=0;
        for(int i=1;i<lines.length;i++){
            String line=lines[i].trim();
            if(GLYPH.matcher(line).matches()){marks++;detached++;continue;}
            Matcher m=MARK.matcher(line);
            if(m.find()){marks++;line=line.substring(m.end());}
            if(OPTION_TEXT.matcher(line).find())rows++;
        }
        return rows>=3&&(gap&&marks>=1
                ||marks>=3&&(detached>=2||stem(raw)||lines[0].indexOf(' ')>0&&raw.contains(". ")));
    }
    static boolean likely(String raw) {
        String s=raw.trim().toLowerCase(Locale.ROOT);
        if(s.isEmpty()||interfaceScreen(s)||listScreen(s))return false;
        if(layout(s))return true;
        if(NUMBERED.matcher(s).find()||HEADER.matcher(s).find()&&s.length()>12)return true;
        if(instruction(s))return true;
        if(choices(s)){
            if(optionRun(s)||GAP.matcher(s).find()&&!UI.matcher(s).find())return true;
            // Distinguish an introductory heading with a numbered contents
            // list from choices after a question, sentence stem or formula.
            // Multiple question blocks can be declarative (no '?' or imperative).
            // Look for a repeated start of an answer list, not just a numbered menu.
            Matcher starts=Pattern.compile("(?m)^\\s*(?:1|а|a)\\s*\\)\\s*\\S").matcher(s);
            if(starts.find()&&starts.find())return true;
            int eol=s.indexOf('\n');
            if(eol<0||s.matches("(?s)^(?:кто|что|где|сколько|зачем|почему|в каком|при каких|чем|как)\\s+.*")||OPTION.matcher(s.substring(0,eol)).find()||
                    s.contains("?")||s.contains(":")||QUIZ_STEM.matcher(s).find()||
                    MATH.matcher(s).find()||s.matches("(?s).*(?:равн[аоы]?|составляет|это|называется|являются|относятся)\\s*\\n.*"))return true;
            return false;
        }
        if(UI.matcher(s).find()) return false;
        if(s.matches("(?s)^(?:кто|что|где|когда|откуда|почему|зачем|скольк\\p{L}*)\\s+.{8,}")&&
                !s.contains("\n")&&!s.endsWith("."))return true;
        return QUESTION.matcher(s).find()||MATH.matcher(s).find()
            ||s.matches("(?su).*(?:\\b(?:sin|cos|tg|ctg|ln|log|lim)\\s*\\(?[xуyαβ0-9]|\\b[xyzхуа]\\s*[²³]\\s*[+−=–-]|\\d\\s*[·∙]\\s*\\d).*");
    }
}
