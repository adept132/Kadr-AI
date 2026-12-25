// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.util.*;
import org.json.*;

class SmartTest {
    static Config config(Map<String,Object> data){
        return new Config((SharedPreferences) Proxy.newProxyInstance(SmartTest.class.getClassLoader(),
            new Class[]{SharedPreferences.class},(p,m,a)->m.getName().equals("contains")?data.containsKey(a[0]):data.getOrDefault(a[0],a[1])));
    }
    public static void main(String[] args)throws Exception{
        String split="1. Из целых от 0 до 3 выбирают 2 разных числа без учёта порядка\nсумму с остатком 0 по модулю 2?";
        if(!Residues.page(split).isEmpty()||!"1) 2".equals(Residues.page(split+"\n. Сколько наборов дают")))throw new AssertionError("OCR fragments");
        if(!"1) 13".equals(Residues.page("Информатика / Школа\n1. Переведите двоичное число 1101 в десятичную запись."))||!Residues.solve("Переведите двоичное число 10I в десятичную запись.").isEmpty())throw new AssertionError("binary");
        for(int n=4;n<15;n++)for(int m=2;m<=8;m++)for(int r=0;r<m;r++){
            int count=0;
            for(int x=1;x<=n;x++)for(int y=1;y<=n;y++)for(int z=1;z<=n;z++)
                if(x!=y&&y!=z&&x!=z&&(x+y+z)%m==r)count++;
            String line="Сколько упорядоченных троек разных чисел от 1 до "+n+" имеют сумму, дающую остаток "+r+" при делении на "+m+"?";
            String set="Из целых от 1 до "+n+" выбирают 3 разных числа без учёта порядка. Сколько наборов дают сумму с остатком "+r+" по модулю "+m+"?";
            assert Residues.solve(set).equals(""+(count/6));
            assert Residues.solve(line).equals(""+count);
            assert Residues.solve(line.replace("упорядоченных","неупорядоченных")).equals(""+(count/6));
            assert Residues.solve(line+" ещё условие").isEmpty();
            assert Residues.page("Теория вероятностей / Олимпиада вуза\n1. "+line.replace("при делении","при\nделении")).equals("1) "+count);
        }
        assert LocalMath.solve("2x + 5 = 13").equals("4");
        assert LocalMath.solve("x² - 5x + 6 = 0").equals("2, 3");
        assert LocalMath.solve("решите x² + 1 = 0").contains("Нет действительных");
        assert LocalMath.solve("Найдите производную 3x² + 5x - 3").equals("6x+5");
        assert LocalMath.solve("Найдите производную f(x) = 2x³ + 3x² − 4x в точке x = 2.").equals("32");
        assert LocalMath.solve("∫ 3x² dx").equals("x^3 + C");
        assert LocalMath.solve("интеграл от 1 до 4 2x dx").equals("15");
        assert LocalMath.dimensions("Н = кг·м/с²").contains("совпадают");
        assert LocalMath.dimensions("Дж = Н/м").contains("расходятся");
        assert LocalMath.dimensions("Вт = Дж/с").contains("совпадают");
        assert LocalMath.page("1. 12+13 = ?\n2. 4x=8").equals("1) 25\n2) 2");
        assert LocalMath.page("1. 12+13 = ?\n2. Что такое логика?").isEmpty();
        for(String bad:new String[]{"x/3 = 9","x + = 0","x^10 = 1","2x=0 ещё","a=1","1/0 = ?"})assert LocalMath.solve(bad).isEmpty():bad;
        Map<String,int[]> areas=Regions.ranges(Arrays.asList("1. Решите 1+2 = ?","2. Вычислите 7+3 = ?"),
            Arrays.asList(new int[]{10,20},new int[]{12,100}),500,300);
        assert areas.size()==2&&areas.get("1")[1]<100&&areas.get("2")[1]==300;
        assert Regions.ranges(Arrays.asList("1. Решите 1+2 = ?","1. Решите 2+3 = ?"),
            Arrays.asList(new int[]{10,20},new int[]{12,100}),500,300).isEmpty();
        System.out.println("PASS polynomial roots, calculus, units, OCR splitting, malformed expressions");
        Map<String,Object> map=new HashMap<>();
        map.put("provider","OPENAI");map.put("strategy","smart");map.put("smartMode",Smart.FREE);
        for(String key:new String[]{"smartPaid","smartGemini","smartChat","chat.secret","OPENAI.secret","GEMINI.secret"})map.put(key,true);
        map.put("chat.model","test");
        Config c=config(map);
        assert Smart.candidates(c,Review.LUNA).isEmpty();
        assert Smart.check(c,Review.TERRA,Review.LUNA,0)==null;
        for(Provider provider:Provider.values()){
            try{new Plan.Target(provider,"example",provider.endpoint).validate(c);throw new AssertionError();}
            catch(Vision.Problem ok){}
        }
        map.put("smartMode",Smart.BALANCE);
        assert Smart.candidates(c,Review.TERRA).get(0).provider==Provider.GEMINI;
        assert Smart.check(c,Review.TERRA,Review.LUNA,0).subscription();
        map.put("smartPaid",false);map.put("smartChat",false);
        assert Smart.candidates(c,Review.LUNA).size()==1&&Smart.check(c,Review.TERRA,Review.LUNA,1)==null;
        map.put("smartGemini",false);
        assert Smart.candidates(c,Review.LUNA).isEmpty();
        map.put("smartMode",Smart.FAST);map.put("smartPaid",true);
        assert Smart.candidates(c,Review.LUNA).get(0).provider==Provider.OPENAI;
        assert Smart.model(Smart.LOW,18,4,true,Collections.emptyList(),"").equals(Review.LUNA);
        assert Smart.model(Smart.ACCURATE,4,5,true,Collections.emptyList(),"").equals(Review.TERRA);
        assert Review.preferLuna(1,3,"сколько строк из 8 бит");
        String hash=Smart.cacheKey(Arrays.asList("abc"),"x","y");
        assert !hash.equals(Smart.cacheKey(Arrays.asList("ab"),"x","y"));
        assert !hash.equals(Smart.cacheKey(Arrays.asList("abc"),"xy",""));
        JSONObject rating=new JSONObject().put("rating",1);
        JSONObject row=new JSONObject().put("cacheKey",hash).put("answer","42").put("runs",new JSONArray().put(rating));
        assert Smart.cached(Arrays.asList(row),hash)==row;
        rating.put("rating",-1);assert Smart.cached(Arrays.asList(row),hash)==null;
        assert Review.parse("{tasks:[{id:'1',answer:'42',complete:true},{id:'invalid',answer:'4'}]}").size()==1;
        System.out.println("PASS source consent, offline guard, subscription isolation, cache invalidation, damaged JSON items");
    }
}
