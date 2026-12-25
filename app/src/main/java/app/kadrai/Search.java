// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.util.*;

final class Search {
    static final class Hit {
        final String source, text;
        final double score;
        Hit(String source,String text,double score) {
            this.source=source;
            this.text=text;
            this.score=score;
        }
    }

    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "как","что","для","или","из","это","the","при","под","над","если","при","какой","какая",
            "какие","ответ","укажите","выберите",Words.question(),"правильный","является","вариант","такое","каков"));
    private static Set<String> words(String text) {
        Set<String> result = new LinkedHashSet<>();
        for (String w : text.toLowerCase(Locale.ROOT).replace('ё','е').split("[^\\p{L}\\p{N}]+")) {
            if (w.length()<3 || STOP.contains(w)) continue;
            if (w.length()>=6) w = w.replaceFirst("(иями|ого|ему|ами|ями|ыми|ий|ый|ое|ая|ые|ов|ия|ии|ию|ие|ую|ей|ом|ам|ях|ах|а|у|е|ы|и|я)$","");
            result.add(w);
        }
        return result;
    }

    final Set<String> query;
    final List<Hit> hits = new ArrayList<>();
    Search(String text) { query = words(text); }

    void add(String source,String text) {
        add(source,text,0);
    }
    void add(String source,String text,double similarity) {
        if (query.isEmpty()) return;
        Set<String> tokens = words(text);
        int n = tokens.size();
        tokens.retainAll(query);
        if (tokens.isEmpty() && similarity<0.76) return;
        double score = 0;
        for (String w : tokens) score += Math.min(9,w.length());
        score /= Math.sqrt(30+n);
        score+=Math.max(0,similarity-0.42)*3;
        hits.add(new Hit(source,text,score));
        hits.sort((a,b) -> Double.compare(b.score,a.score));
        if (hits.size()>4) hits.remove(4);
    }
}
