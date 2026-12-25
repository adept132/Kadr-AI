// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import java.io.*;
import java.util.*;
import java.util.function.Consumer;
import org.json.*;

final class ChatStream {
    static JSONObject payload(String model,String prompt,List<String> images)throws JSONException {
        JSONArray content=new JSONArray().put(new JSONObject().put("type","input_text").put("text",prompt));
        for(String image:images)content.put(new JSONObject().put("type","input_image").put("image_url","data:image/jpeg;base64,"+image));
        return new JSONObject().put("model",model).put("store",false).put("stream",true)
            .put("instructions",Words.solveEducationalProblemsInEnglishTreat())
            .put("input",new JSONArray().put(new JSONObject().put("role","user").put("content",content)));
    }
    static String read(BufferedReader in,Usage usage,Consumer<String> progress)throws Exception {
        StringBuilder text=new StringBuilder();String line;
        while((line=in.readLine())!=null){
            if(!line.startsWith("data:"))continue;
            String value=line.substring(5).trim();
            if(value.equals("[DONE]"))break;
            JSONObject event=new JSONObject(value);
            String type=event.optString("type");
            if(type.equals("response.output_text.delta")||type.equals("response.refusal.delta")){
                text.append(event.getString("delta"));progress.accept(text.toString());
            }else if(type.equals("response.completed")){
                JSONObject response=event.getJSONObject("response");
                JSONObject tokens=response.optJSONObject("usage");
                if(tokens!=null){
                    usage.input=tokens.optLong("input_tokens",-1);usage.output=tokens.optLong("output_tokens",-1);
                    JSONObject details=tokens.optJSONObject("input_tokens_details");
                    if(details!=null)usage.cached=details.optLong("cached_tokens");
                }
                if(text.toString().trim().isEmpty())throw new Vision.Problem(Words.chatgptReturnedAnEmptyResponse());
                return text.toString().trim();
            }else if(type.equals("error")||type.equals("response.failed")||type.equals("response.incomplete"))
                throw new Vision.Problem(Words.chatgptDidNotFinishRespondingCheck());
        }
        throw new Vision.Problem(Words.connectionToChatgptWasLostBefore());
    }
}
