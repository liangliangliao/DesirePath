package com.desirepath.app;

import java.net.URI;
import org.json.*;
import static com.desirepath.app.Jsons.*;

enum Route {
    GENERAL, AZURE, PROCESS, MAPPING;
    static final String GROK="https://api.grok.com/v1/responses";
    boolean xai(){return this==PROCESS||this==MAPPING;}
    String slot(){return xai()?"xai":this==AZURE?"azure":"";}
    String endpoint(String configured){
        if(xai())return GROK;
        if(this==AZURE)return new AzureConfig(configured,"").endpoint;
        URI u=URI.create(configured);
        if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||u.getFragment()!=null)
            throw new IllegalArgumentException("请填写有效 HTTPS 地址");
        return configured;
    }
    JSONObject payload(String model,String prompt){
        JSONArray messages=arr(obj("role","system","content",Ai.SYSTEM),obj("role","user","content",prompt));
        if(this==PROCESS)messages=arr(obj("role","user","content",prompt));
        if(!xai())return obj("model",model,"messages",messages);
        JSONObject body=obj("model",model,"store",false,"input",messages);
        if(this==PROCESS){
            put(body,"tools",arr(obj("type","web_search")));
            put(body,"tool_choice","required");
            put(body,"include",arr("web_search_call.action.sources","no_inline_citations"));
            put(body,"max_turns",3);
            if(model.matches("grok-4[.][3567]"))put(body,"reasoning",obj("effort","low"));
        }
        return body;
    }
    String parse(JSONObject response) throws java.io.IOException{
        if(!xai()){
            JSONObject message=o(at(a(response,"choices"),0),"message");
            if(!s(message,"refusal").isEmpty())throw new java.io.IOException("服务拒绝本次请求");
            return s(message,"content").trim();
        }
        if(!"completed".equals(s(response,"status")))throw new java.io.IOException("xAI 响应未完成，请检查模型与工具权限");
        JSONArray output=a(response,"output");
        boolean searched=false;
        StringBuilder content=new StringBuilder();
        for(int i=0;i<output.length();i++){
            JSONObject item=at(output,i);
            if("web_search_call".equals(s(item,"type"))&&"completed".equals(s(item,"status")))searched=true;
            if(!"message".equals(s(item,"type")))continue;
            if(!item.isNull("status")&&!"completed".equals(s(item,"status")))throw new java.io.IOException("xAI 正文未完整生成");
            JSONArray parts=a(item,"content");
            for(int j=0;j<parts.length();j++){
                JSONObject part=at(parts,j);
                if("refusal".equals(s(part,"type")))throw new java.io.IOException("xAI 拒绝本次请求");
                if("output_text".equals(s(part,"type")))content.append(s(part,"text"));
            }
        }
        if(this==PROCESS&&!searched)throw new java.io.IOException("未收到 xAI 已完成联网搜索的记录，未采用本次结果。请检查模型与搜索权限。");
        return content.toString().trim();
    }
}
