package com.desirepath.app;

import java.net.URI;
import java.io.IOException;
import org.json.*;
import static com.desirepath.app.Jsons.*;

enum AzureWire {
    CHAT, RESPONSES, CLAUDE, INFERENCE, CLASSIC;
    static final String[] LABELS={"自动识别完整地址 · 根地址用 v1 聊天","Claude · Anthropic Messages","Foundry · 模型推理聊天","OpenAI 兼容 · v1 聊天","Responses · v1"};
    static AzureWire type(String endpoint){
        String path=URI.create(endpoint).getPath();
        if(path.endsWith("/messages"))return CLAUDE;
        if(path.endsWith("/responses"))return RESPONSES;
        if(path.startsWith("/models/")||path.equals("/chat/completions"))return INFERENCE;
        return AzureConfig.legacy(endpoint)?CLASSIC:CHAT;
    }
    static String select(String input,int index){
        if(index==0)return input;
        String base=input.trim().replaceAll("/+$","");
        if(!base.contains("://"))base="https://"+base;
        URI u;
        try{u=URI.create(base);}catch(Exception e){throw new IllegalArgumentException("请核对 Azure 地址");}
        if(u.getHost()==null||!"https".equalsIgnoreCase(u.getScheme())||u.getUserInfo()!=null||u.getFragment()!=null)
            throw new IllegalArgumentException("请提供有效 HTTPS 资源地址");
        if(u.getQuery()!=null)throw new IllegalArgumentException("带版本参数的完整地址请选择自动识别");
        return "https://"+u.getRawAuthority()+new String[]{"","/anthropic/v1/messages","/models/chat/completions","/openai/v1/chat/completions","/openai/v1/responses"}[index];
    }
    static AzureConfig forDeployment(String saved,int protocol,Catalog.Entry entry){
        String url=Catalog.inference(entry.resource,saved);
        if(entry.model.toLowerCase(java.util.Locale.ROOT).contains("claude")){
            url=Catalog.origin(entry.resource);
            protocol=1;
        }else if(protocol==1||url.contains("/anthropic/")){
            url=Catalog.origin(url);
            protocol=0;
        }else if(AzureConfig.legacy(url)){
            if(!entry.id.matches("[A-Za-z0-9._-]+"))throw new IllegalArgumentException("部署名称不适用于此旧版接口");
            url=url.replaceFirst("/openai/deployments/[^/?]+","/openai/deployments/"+entry.id);
        }
        return new AzureConfig(select(url,protocol),entry.id);
    }
    String header(){return this==CLAUDE?"x-api-key":this==INFERENCE||this==CLASSIC?"api-key":"Authorization";}
    JSONObject body(String model,String prompt,boolean probe){
        String input=probe?"Reply briefly with OK.":Ai.SYSTEM+"\n"+prompt;
        JSONArray messages=arr(obj("role","user","content",input));
        if(this==CLAUDE)return obj("model",model,"messages",messages,"max_tokens",probe?64:8192);
        if(this==RESPONSES)return obj("model",model,"input",input,"store",false);
        return obj("model",model,"messages",messages);
    }
    String read(JSONObject response)throws IOException{
        if(this==CHAT||this==INFERENCE||this==CLASSIC){
            if(a(response,"choices").length()==0)throw new IOException("未返回聊天结果，请核对接口类型");
            return Route.AZURE.parse(response);
        }
        StringBuilder text=new StringBuilder();
        if(this==CLAUDE)collect(a(response,"content"),"text",text);
        else {
            if("incomplete".equals(s(response,"status")))throw new IOException("模型输出未完成");
            JSONArray output=a(response,"output");
            for(int i=0;i<output.length();i++)collect(a(at(output,i),"content"),"output_text",text);
        }
        return text.toString().trim();
    }
    static void collect(JSONArray parts,String type,StringBuilder text){
        for(int j=0;j<parts.length();j++){
            JSONObject part=at(parts,j);
            if(type.equals(s(part,"type")))text.append(s(part,"text"));
        }
    }
}
