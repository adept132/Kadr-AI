// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.util.*;
import java.util.regex.*;

// Original Russian study notes. Content is static; no web requests at inference time.
final class Handbook {
    static final String OS="https://openstax.org/books/";
    static final class Entry {
        final int field;final String title,note,url;
        final Pattern[] terms;
        Entry(int f,String title,String keys,String note,String url){
            this.field=f;this.title=title;this.note=note;this.url=url.startsWith("https://")?url:OS+url;
            terms=Arrays.stream(keys.split(";")).map(Pattern::compile).toArray(Pattern[]::new);
        }
    }
    static final String PR="principles-marketing/pages/14-4-public-relations-and-its-role-in-the-promotion-mix";
    static final String PS="psychology-2e/pages/6-3-operant-conditioning";
    static final String ST="statistics/pages/2-7-measures-of-the-spread-of-the-data";
    private static Entry guide(String terms,String enTitle,String ruTitle,String en,String ru,String url){
        boolean english=Words.isEnglish();
        return new Entry(-1,english?enTitle:ruTitle,terms,english?en:ru,url);
    }
    static Entry[] all() { return new Entry[]{
        guide("безработ|unemploy;квалификац|професси|поиск|ваканс|структурн|фрикцион|навык|skill|search|frictional|structural",
            "Macroeconomics · 8","Макроэкономика · 8",
            "Structural unemployment reflects a skills mismatch. Frictional unemployment occurs while searching between jobs.",
            "Структурная безработица связана с несоответствием навыков вакансиям. Фрикционная возникает при поиске новой работы.",
            "principles-macroeconomics-2e/pages/8-key-terms"),
        guide("товар|продукт|product|бренд|brand;позиционир|positioning;конкурент|потребител|consumer|competitor",
            "Marketing · 5.6","Маркетинг · 5.6",
            "Positioning concerns the product's place relative to competitors in the customer's mind.",
            "Позиционирование определяет место продукта в восприятии потребителя относительно конкурентов.",
            "principles-marketing/pages/5-6-product-positioning"),
        guide("рынок|рынк|market;ценн.{0,8}бумаг|облигац|акци[йяию]|эмисси|securit|bond|share;первичн|вторичн|primary|secondary",
            "Finance · 1.5","Финансы · 1.5",
            "The primary market places newly issued securities. Existing securities trade on the secondary market.",
            "Первичный рынок служит для размещения новых выпусков ценных бумаг. На вторичном обращаются уже выпущенные бумаги.",
            "principles-finance-2e/pages/1-5-markets-and-participants"),
        guide("оцениван|оценк|assessment;формирующ|итогов|formative|summative;обратн.{0,8}связ|feedback",
            "Yale · Assessment","Йельский университет · Оценивание",
            "Formative assessment guides improvements as learning proceeds. Summative assessment evaluates the outcome at the end of a unit.",
            "Формирующее оценивание даёт обратную связь для корректировки обучения в процессе. Итоговое оценивает результат завершённого этапа.",
            "https://poorvucenter.yale.edu/teaching/teaching-resource-library/formative-summative-assessments"),
        guide("колебан|маятник|oscillat|pendulum;равновес|амплитуд|equilibrium|amplitude;скорост|ускорен|velocity|speed",
            "Physics · 15.1","Физика · 15.1",
            "For simple harmonic motion the speed is maximal at equilibrium, zero at the turning points. Acceleration is proportional to displacement and opposite in sign.",
            "При гармонических колебаниях модуль скорости максимален в положении равновесия и равен нулю в крайних точках. Ускорение направлено к равновесию.",
            "university-physics-volume-1/pages/15-1-simple-harmonic-motion"),
        guide("трофическ|пищев.{0,12}цеп|trophic|food chain;продуцент|producer|автотроф;консумент|потребител|травояд|consumer|herbivore",
            "Biology · 46.1","Биология · 46.1",
            "Producers form the first trophic level. Primary consumers feed on producers and form the second level.",
            "Продуценты занимают первый трофический уровень. Первичные консументы питаются продуцентами и занимают второй уровень.",
            "biology-2e/pages/46-1-ecology-of-ecosystems"),
        guide("обобщенн.{0,6}друг|generalized other;социализац|социолог|мид|mead|socializ;обществ.{0,10}ожидан|общественн.{0,8}норм|social expectation",
            "Sociology · 5.1","Социология · 5.1",
            "Mead's generalized other represents the shared social expectations a person internalizes.",
            "У Джорджа Герберта Мида обобщённый другой выражает усвоенные человеком общие ожидания общества.",
            "introduction-sociology-3e/pages/5-1-theories-of-self-development"),
        new Entry(24,Words.publicRelationsMarketing144(),"паблисити;связи с общественност|пиар;редакцион|сми;реклам;publicity;public relations;editorial;media;advertis",Words.editorialCoverageDiffersFromPaidPlacement(),PR),
        new Entry(24,Words.crisisCommunicationMarketing144(),"кризис;репутаци;пресс-релиз;негативн.{0,12}публик;crisis;reputation;press release;negative publicity",Words.crisisCommunicationAddressesThreatsToReputation(),PR),
        new Entry(24,Words.communicationModelsHandbookTable12(),"грюниг|груниг|грунидж;двусторонн;симметрич;асимметрич;пресс-агент;grunig;two-way;symmetric;asymmetric;press agen",Words.inTwoWayAsymmetricCommunicationFeedback(),"https://www.armpr.org/_files/ugd/46f88f_0976d60ea2ff4c1b8ddfe5fe93df1a14.pdf#page=22"),
        new Entry(23,Words.stakeholdersBusinessEthics31(),"стейкхолдер;заинтересованн.{0,10}сторон;акционер;корпоративн.{0,20}ответствен;stakeholder;shareholder;corporate responsib",Words.stakeholdersIncludeMoreThanOwnersConsider(),"business-ethics/pages/3-1-adopting-a-stakeholder-orientation"),
        new Entry(25,Words.dutyEthicsBusinessEthics25(),"деонтолог;кант[ауе]?\\b;категорическ.{0,12}императив;моральн.{0,12}долг;deontolog;kant;categorical imperative;moral duty",Words.kantEvaluatesActionsByPrinciplesAnd(),"business-ethics/pages/2-5-deontology-ethics-as-duty"),
        new Entry(25,Words.utilitarianismBusinessEthics24(),"утилитар;бентам;милл[яь];совокупн.{0,12}благ;наибольш.{0,12}счаст;utilitarian;bentham;mill;greatest happiness",Words.compareTheConsequencesOfAlternativesFor(),"business-ethics/pages/2-4-utilitarianism-the-greatest-good-for-the-greatest-number"),
        new Entry(21,Words.segmentationMarketing51(),"сегментац;целев.{0,12}рын;психограф;демограф;segment;target market;psychograph;demograph",Words.segmentationGroupsConsumersDemographicsDescribePopulation(),"principles-marketing/pages/5-1-market-segmentation-and-consumer-markets"),
        new Entry(21,Words.servicesMarketing111(),"услуг;неотделим;неосязаем;изменчив;несохраняем;service;inseparability;intangibility;variability;perishability",Words.inseparabilityConnectsDeliveryWithConsumptionVariability(),"principles-marketing/pages/11-1-classification-of-services"),
        new Entry(20,Words.religionAndSocietySociology3eCh(),"религи;функционализм;интеракционизм;теори.{0,10}конфликт;religion;functionalism;interactionism;conflict theory",Words.inTheSociologyOfReligionFunctionalism(),"introduction-sociology-3e/pages/15-section-summary"),
        new Entry(13,Words.conditioningPsychology2e63(),"оперант;подкреплен;наказани;обусловливан;operant;reinforcement;punishment;conditioning",Words.reinforcementIncreasesABehaviorSFrequency(),PS),
        new Entry(13,Words.typesOfLearningPsychology2e6(),"классическ.{0,15}обуслов;условн.{0,10}рефлекс;безусловн.{0,10}стимул;оперант;classical conditioning;conditioned reflex;unconditioned stimulus;operant conditioning",Words.classicalConditioningAssociatesStimuliOperantConditioning(),PS),
        new Entry(15,Words.monetaryPolicyEconomics3e284(),"денежно-кредит;монетарн;процентн.{0,12}став;совокупн.{0,12}спрос;monetary;interest rate;aggregate demand",Words.inTheStandardModelExpansionaryMonetary(),"principles-economics-3e/pages/28-4-monetary-policy-and-economic-outcomes"),
        new Entry(26,Words.dispersionStatistics27(),"стандартн.{0,15}отклон;дисперси;вариац;выборочн;standard deviation;variance;variation;sample",Words.standardDeviationIsTheSquareRoot(),ST),
        new Entry(26,Words.standardizationStatistics27(),"z[- ]?(оцен|счет|балл);стандартизац;стандартн.{0,12}отклон;z[- ]?score;standardiz;standard deviation",Words.subtractTheMeanAndDivideBy(),ST)
    }; }
    static List<Entry> search(String raw,int field){
        String q=raw.substring(0,Math.min(16000,raw.length())).toLowerCase(Locale.ROOT).replace('ё','е');
        Map<Entry,Integer> scores=new LinkedHashMap<>();
        for(Entry e:all()){
            int hits=0;
            for(Pattern p:e.terms)if(p.matcher(q).find())hits++;
            if(hits>=2||hits==1&&field==e.field)scores.put(e,3*hits+(field==e.field?2:0));
        }
        List<Entry> result=new ArrayList<>(scores.keySet());
        result.sort((a,b)->Integer.compare(scores.get(b),scores.get(a)));
        return result.subList(0,Math.min(2,result.size()));
    }
    // Search within one numbered task. Terms in a different question must not add to the score.
    static List<Entry> forItems(Collection<String> blocks,int field){
        List<Entry> result=new ArrayList<>();
        Set<String> titles=new HashSet<>();
        for(String block:blocks){
            if(block==null)continue;
            for(Entry e:search(block,field)){
                if(titles.add(e.title))result.add(e);
                if(result.size()==2)return result;
                break;
            }
        }
        return result;
    }
    static String prompt(List<Entry> notes){
        if(notes.isEmpty())return "";
        StringBuilder b=new StringBuilder(Words.referenceForRelevantQuestionsDoNot());
        for(Entry e:notes)b.append('\n').append(e.note);
        return b.toString();
    }
    static String citations(List<Entry> notes){
        StringBuilder b=new StringBuilder();
        for(Entry e:notes)b.append(Words.reference2()).append(e.title).append('\n').append(e.url);
        return b.toString();
    }
}
