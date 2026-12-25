// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.util.Locale;

public class ConsistencyTest {
    static String apply(String input){
        StringBuilder notes=new StringBuilder();
        String result=AnswerConsistency.apply(input,notes);
        assert (notes.length()==0)==input.equals(result);
        assert AnswerConsistency.apply(result,new StringBuilder()).equals(result);
        return result;
    }
    static void same(String input){assert apply(input).equals(input):input;}
    public static void main(String[] args){
        Words.select(1,Locale.US);
        String a="Ответы\n1) 220\n2) 1500 см²\n\nПояснения\n";
        String b="2) Сначала 50 × 6 = 300. Затем \\(300:2=150\\). Ответ: \\(150\\) см².\n1) Ответ: 220.";
        String r=apply(a+b);
        assert r.contains("1) 220\n2) 150 см² (исправлено локально)")&&r.endsWith(b):r;
        assert apply(a+"1) Ответ: 220.\n2) Ответ: 150 см².").contains("1500 см² · ⚠");
        same(a+"1) Ответ: 150 см².");
        same(a+b+"\n2) Ответ: 9.");
        same("Ответы\n1) 42\n\nПояснения\n1) 6 × 7 = 42. Проверим через 21 + 21.");
        same("Ответы\n1) 1 м\n\nПояснения\n1) Ответ: 100 см.");
        same("Ответы\n1) 22\\,014 г\n\nПояснения\n1) Ответ: 22014 г.");
        same("Ответы\n1) −0,50\n\nПояснения\n1) Ответ: -0.5.");
        same("Ответы\n1) 7\n\nПояснения\n1) Ответ: 8. При другом выборе ответ: 7.");
        same("Ответы\n1) А\n2) Б");
        same("Answer: 34");
        assert apply("Ответы\n1) 420 см\n\nПояснения\n1) Поэтому итог — 42 см.\nИтог: 42 см").contains("420 см · ⚠");
        assert apply("Ответы\n1) 420\n\nПояснения\n1) Проверим ответ: деление даёт остаток. 6 * 7 = 42.\nИтог: 42").contains("42 (исправлено локально)");
        same("Ответы\n1) 4\n\nПояснения\n1) Проверка: 4+1=5.");
        assert apply("Ответ: 11\nПояснение: 2 × 5 = 10. Итог: 10.").contains("10 (исправлено локально)");
        assert apply("Ответы\n1) 11\n\nПояснения\n2 × 5 = 10. Итог: 10.").contains("10 (исправлено локально)");
        assert apply("Ответы\n16-11а) Б\n\nПояснения\n16-11а) Ответ: В.").contains("Б · ⚠");
        String single="Ответы\n1) ";
        assert apply(single+"16 + 7 = 230 книг\n\nПояснения\n1) 16 + 7 = 23. Итог: 23 книги.").contains("16 + 7 = 23 книг (");
        assert apply(single+"230 книг; слагаемые: 16 и 7\n\nПояснения\n1) Итог: 23 книги.").contains("230 книг; слагаемые: 16 и 7 · ⚠");
        assert apply(single+"230 секунд\n\nПояснения\n1) Итог: 23 с.").contains("230 секунд · ⚠");
        assert apply(single+"Б)\n\nПояснения\n1) Итог: В)").contains("Б) · ⚠");
        same(single+"16 + 7 = 23\n\nПояснения\n1) Итог: 23 книги.");
        same(single+"15%\n\nПояснения\n1) Итог: 0,15.");
        Words.select(2,Locale.US);
        String en="Answers\n7) 400\n\nExplanations\n7) ";
        assert apply(en+"8 * 5 = 40.\nAnswer: 40.").contains("7) 40 (corrected locally)");
        assert apply(en+"8 * 6 = 40. Answer: 40.").contains("400 · ⚠");
        assert apply(en+"8 * 5 = 40.").contains("400 · ⚠");
        assert apply(en+"800 / 2 = 400. 8 * 5 = 40. Answer: 40.").contains("400 · ⚠");
        assert apply("Answers\nB\n\nExplanations\nCorrect answer: C.").contains("B · ⚠");
        same(en+"The total is 400.");
        System.out.println("PASS consistency, arithmetic evidence, warnings, ambiguity, units, per-task matching, EN/RU");
    }
}
