// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.util.Base64;
import android.webkit.*;
import android.widget.TextView;
import android.view.View;
import java.io.*;
import java.util.*;

final class AnswerView {
    private static final String ORIGIN="https://kadr.invalid/";
    static String plain(String s) {
        return s.replaceAll("(?m)^#{1,6}\\s+","").replaceAll("(?m)^\\s*[-*] ","• ")
            .replaceAll("\\*\\*([^*\\n]+)\\*\\*","$1")
            .replace("\\(","").replace("\\)","").replace("\\[","").replace("\\]","")
            .replace("\\approx","≈").replace("\\pi","π").replace("\\sigma","σ")
            .replace("\\leq","≤").replace("\\geq","≥").replace("\\times","×")
            .replace("\\cdot","·").replace("\\sqrt","√").replace("\\quad"," ")
            .replace("\\%","%").replace("\\Rightarrow","⇒").replace("\\rightarrow","→")
            .replace("\\det","det").replace("\\le ","≤ ").replace("\\ge ","≥ ")
            .replaceAll("\\\\(?:mathrm|text|operatorname|mathbf)\\{([^{}]*)\\}","$1")
            .replaceAll("\\\\begin\\{[pb]?matrix\\}([^{}]+)\\\\end\\{[pb]?matrix\\}","[$1]")
            .replace("\\infty","∞").replace("\\int","∫").replace("\\sum","∑")
            .replace("\\alpha","α").replace("\\beta","β").replace("\\mu","μ")
            .replaceAll("√\\{([^{}]*)\\}","√($1)")
            .replaceAll("\\^2(?!\\d)","²").replaceAll("\\^3(?!\\d)","³")
            .replaceAll("\\^\\{([^{}]*)\\}","^($1)")
            .replace("{,}",",").replace("\\,"," ").replace("\\left(","(").replace("\\right)",")")
            .replaceAll("\\\\(?:d|t)?frac\\{([^{}]*)\\}\\{([^{}]*)\\}","($1)/($2)");
    }

    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    static WebView make(BaseActivity a,String raw,TextView fallback) {
        WebView web=new WebView(a);
        WebSettings settings=web.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBlockNetworkLoads(true);
        settings.setJavaScriptEnabled(true);
        settings.setTextZoom(Math.round(100*a.getResources().getConfiguration().fontScale));
        web.setBackgroundColor(a.WHITE);
        web.setVisibility(View.INVISIBLE);
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onReceivedTitle(WebView w,String title){
                if(title==null||!title.startsWith("kadr-height-"))return;
                try{
                    int px=(int)Math.ceil(Integer.parseInt(title.substring(12))*w.getResources().getDisplayMetrics().density);
                    if(px>0&&px<=30000)w.setMinimumHeight(px);
                }catch(NumberFormatException ignored){}
            }
        });
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return true;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r){
                String url=r.getUrl().toString();
                if(url.startsWith(ORIGIN)){
                    String name=url.substring(ORIGIN.length());
                    if(name.matches("katex\\.min\\.(js|css)|answer\\.js|fonts/KaTeX_[a-zA-Z0-9-]+\\.woff2")){
                        String mime=name.endsWith(".js")?"application/javascript":name.endsWith(".css")?"text/css":"font/woff2";
                        try { return new WebResourceResponse(mime,null,a.getAssets().open("katex/"+name)); }
                        catch(IOException ignored){}
                    }
                }
                return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
            }
            @Override public void onPageFinished(WebView w,String url){
                w.evaluateJavascript("document.body.dataset.ready",value->{
                    if("\"yes\"".equals(value)){
                        // A wrap-content WebView may be measured before KaTeX and its fonts load.
                        w.evaluateJavascript("if(window.ResizeObserver){new ResizeObserver(()=>document.title='kadr-height-'+(document.body.offsetHeight+26)).observe(document.body)};document.body.offsetHeight+26",height->{
                            if(!w.isAttachedToWindow())return;
                            try{
                                int px=(int)Math.ceil(Double.parseDouble(height)*w.getResources().getDisplayMetrics().density);
                                if(px<=0||px>30000){w.setVisibility(View.GONE);return;}
                                w.setMinimumHeight(px);
                                fallback.setVisibility(View.GONE);
                                w.setVisibility(View.VISIBLE);
                                w.requestLayout();
                            }catch(NumberFormatException ignored){w.setVisibility(View.GONE);}
                        });
                    } else w.setVisibility(View.GONE);
                });
            }
        });
        String content=Base64.encodeToString(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8),Base64.NO_WRAP);
        String html="<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'>"
            +"<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; font-src 'self'\">"
            +"<link rel=stylesheet href=katex.min.css><style>body{margin:12px;font:17px/1.53 sans-serif;overflow-wrap:anywhere;white-space:pre-wrap;color:"
            +String.format(Locale.ROOT,"#%06x",a.INK&0xffffff)+"}.katex{font-size:1.13em}.eq{display:inline-block;max-width:100%;overflow-x:auto;vertical-align:middle;padding:4px 0}.block{display:block}.katex-display{margin:6px 0}strong{font-weight:700}code{font-size:.92em}</style>"
            +"<body data-content='"+content+"'><script src=katex.min.js></script><script src=answer.js></script></body>";
        web.loadDataWithBaseURL(ORIGIN,html,"text/html","UTF-8",null);
        return web;
    }
}
