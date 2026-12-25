// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.io.*;
import java.util.*;

class ReplyTest {
    static String read(Provider provider, Usage usage, String source) throws Exception {
        List<String> previews = new ArrayList<>();
        String result = new Reply(provider, usage).read(
                new BufferedReader(new StringReader(source)), previews::add);
        if (source.startsWith("data:")) assert previews.get(previews.size()-1).equals(result);
        else assert previews.isEmpty();
        return result;
    }

    static void reject(Provider p, String source) throws Exception {
        try {
            read(p, new Usage(), source);
            throw new AssertionError(source);
        } catch (Vision.Problem expected) {}
    }

    public static void main(String[] args) throws Exception {
        String observed = "3\n\n13 × 7 = 91, потому что 10 × 7 = 70 и 3 × 7 = 21, а 70 + 21 = 91.";
        assert Config.formatAnswer(1, observed).equals("3");
        assert Config.formatAnswer(1, "1, 3\r\nДва варианта").equals("1, 3");
        assert Config.formatAnswer(1, "42 кг").equals("42 кг");
        assert Config.formatAnswer(0, observed).equals(observed);
        assert Config.formatAnswer(4, observed).equals(observed);
        String start = "data: {choices:[{delta:{content:'4'},finish_reason:null}]}\n\n";
        String stop = "data: {choices:[{delta:{content:'2'},finish_reason:'stop'}]}\n\n";
        for (Provider p : new Provider[]{Provider.OPENAI,Provider.ROUTER,Provider.CUSTOM}) {
            Usage u = new Usage();
            String s = start + ": heartbeat\n\n" + stop +
                "data: {choices:[],usage:{prompt_tokens:120,completion_tokens:10," +
                "prompt_tokens_details:{cached_tokens:20},cost:0.01}}\n\ndata: [DONE]";
            assert read(p,u,s).equals("42");
            assert u.input==120 && u.output==10 && u.cached==20;
            assert Math.abs(u.estimate("1/2/0,5") - (p==Provider.ROUTER ? .01 : .000130)) < 1e-10;
            reject(p,start);
            reject(p,start+"data: {error:{}}");
            reject(p,start+stop.replace("stop","length"));
            reject(p,"{choices:[{message:{content:'4'},finish_reason:'length'}]}");
        }
        Usage cut=new Usage();
        try {
            read(Provider.OPENAI,cut,start+stop.replace("stop","length")+
                "data: {choices:[],usage:{prompt_tokens:120,completion_tokens:3200}}\n\ndata: [DONE]");
            throw new AssertionError();
        } catch(Vision.Problem expected) { assert cut.input==120 && cut.output==3200; }
        Usage g = new Usage();
        assert read(Provider.GEMINI,g,"data: {candidates:[{content:{parts:[{thought:true,text:'skip'},"+
            "{text:'42'}]},finishReason:'STOP'}],usageMetadata:{promptTokenCount:80,totalTokenCount:100}}").equals("42");
        assert g.input==80 && g.output==20;
        reject(Provider.GEMINI,"{candidates:[{finishReason:'MAX_TOKENS'}]}");
        Usage c = new Usage();
        assert read(Provider.CLAUDE,c,"data: {type:'message_start',message:{usage:{input_tokens:10,"+
            "cache_read_input_tokens:5}}}\n\nevent: content_block_delta\ndata: {type:'content_block_delta',"+
            "delta:{type:'text_delta',text:'42'}}\n\ndata: {type:'message_delta',usage:{output_tokens:8},"+
            "delta:{stop_reason:'end_turn'}}\n\ndata: {type:'message_stop'}").equals("42");
        assert c.input==15 && c.output==8 && c.cached==5;
        reject(Provider.CLAUDE,"{stop_reason:'max_tokens',content:[{text:'4'}]}");
        Usage basic = new Usage();
        assert read(Provider.OPENAI,basic,"{\nchoices:[{message:{content:'42'}}],"+
                "usage:{prompt_tokens:1,completion_tokens:2}}").equals("42");
        assert basic.input==1 && basic.output==2 && basic.estimate("")==-1;
        assert Usage.rates("0,40/1,60")[2]==0.40;
        for (String bad : new String[]{"-1/1","NaN/0","1/Infinity","1/2/","1","1/2/3/4"}) {
            try { Usage.rates(bad); throw new AssertionError(bad); }
            catch (IllegalArgumentException expected) {}
        }
        System.out.println("PASS SSE, plain JSON, interruptions, token limits, usage and rates");
    }
}
