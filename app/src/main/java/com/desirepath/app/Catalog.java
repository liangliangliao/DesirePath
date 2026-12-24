package com.desirepath.app;

import okhttp3.Request;
import java.net.URI;
import java.util.*;
import org.json.*;
import static com.desirepath.app.Jsons.*;

final class Catalog {
    static final String ARM="https://management.azure.com";
    static final String API="?api-version=2024-10-01";
    static final String XAI="https://api.grok.com/v1/models";
    static final class Entry {
        final String id,label,resource,model;
        Entry(String id,String label,String resource,String model){
            this.id=id;this.label=label;this.resource=resource;this.model=model;
        }
    }
    static String origin(String address){
        String raw=address.trim();
        if(!raw.contains("://"))raw="https://"+raw;
        URI u;
        try{u=URI.create(raw);}catch(Exception e){throw new IllegalArgumentException("请先填写有效的 Azure 资源地址");}
        if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null)
            throw new IllegalArgumentException("请先填写有效的 Azure 资源地址");
        return "https://"+u.getRawAuthority();
    }
    static String deploymentUrl(String id){
        String clean=id.trim().replaceAll("/+$","");
        if(!clean.matches("(?i)/subscriptions/[a-z0-9-]+/resourceGroups/[a-z0-9._()-]+/providers/Microsoft[.]CognitiveServices/accounts/[a-z0-9_-]+"))
            throw new IllegalArgumentException("请粘贴 Azure 资源 ID，从 /subscriptions/ 开始，到账户名结束");
        return ARM+clean+"/deployments"+API;
    }
    static String detail(String field,String value){
        return value.isEmpty()||"null".equals(value)?"":" · "+field+value;
    }
    static List<Entry> parse(JSONObject page,boolean deployed,String resource){
        List<Entry> list=new ArrayList<>();
        JSONArray rows=a(page,deployed?"value":page.has("models")?"models":"data");
        for(int i=0;i<rows.length();i++){
            JSONObject row=at(rows,i);
            String id=req(row,deployed?"name":"id");
            JSONObject properties=o(row,"properties"),model=o(properties,"model");
            String name=deployed?s(model,"name"):id;
            String version=s(deployed?model:row,"version");
            String type=deployed?s(model,"format"):s(row,"owned_by");
            String info=deployed?"实际部署 · "+name:page.has("models")?"语言模型":"模型";
            String label=id+"\n"+info+detail("",type)+detail("版本 ",version)
                +detail("",s(properties,"provisioningState"))+(resource.isEmpty()?"":"\n"+resource);
            list.add(new Entry(id,label,resource,name));
            if(!deployed){
                JSONArray aliases=a(row,"aliases");
                for(int k=0;k<aliases.length();k++){
                    String alias=aliases.optString(k,"").trim();
                    if(!alias.isEmpty()&&!alias.equals(id))
                        list.add(new Entry(alias,alias+"\n别名 → "+id+detail("版本 ",version),resource,name));
                }
            }
        }
        return list;
    }
    static List<Entry> combine(List<Entry> base,List<Entry> extended){
        Map<String,Entry> entries=new TreeMap<>();
        for(Entry entry:base)entries.put(entry.id,entry);
        for(Entry entry:extended)entries.put(entry.id,entry);
        return new ArrayList<>(entries.values());
    }
    static List<Entry> xai(String key)throws Exception{
        List<Entry> base=new ArrayList<>(),extended=new ArrayList<>();
        Exception failure=null;
        try{base=models(XAI,key,false,"");}catch(Exception e){failure=e;}
        try{extended=models("https://api.grok.com/v1/language-models",key,false,"");}
        catch(Exception e){if(base.isEmpty())throw e;failure=e;}
        List<Entry> result=combine(base,extended);
        if(failure!=null){
            if(result.isEmpty())throw failure;
            result.add(0,new Entry("","部分接口不可用，版本或模型可能不全","",""));
        }
        return result;
    }
    static String directory(String address,boolean azure){
        if(azure)return origin(address)+"/openai/v1/models";
        URI uri=URI.create(address);
        String path=uri.getRawPath();
        if(!path.endsWith("/chat/completions"))throw new IllegalArgumentException("此兼容地址不提供标准模型目录，请手动填写模型");
        return origin(address)+path.substring(0,path.length()-"/chat/completions".length())+"/models";
    }
    static List<JSONObject> pages(String first,String token)throws Exception{
        if(token.isEmpty())throw new IllegalArgumentException("请填写相应凭据");
        String url=first;Set<String> seen=new HashSet<>();List<JSONObject> out=new ArrayList<>();
        while(!url.isEmpty()){
            if(!origin(first).equals(origin(url))||!url.startsWith(origin(first)+"/")||!seen.add(url))
                throw new IllegalArgumentException("分页地址异常，已停止请求");
            Request request=new Request.Builder().url(url).header("Authorization","Bearer "+token).get().build();
            JSONObject page=Transport.execute(request,false,false);
            out.add(page);
            String next=page.isNull("nextLink")?"":s(page,"nextLink");
            if(next.isEmpty()&&!page.isNull("next"))next=s(page,"next");
            url=next.isEmpty()?"":URI.create(first).resolve(next).toString();
        }
        return out;
    }
    static List<Entry> models(String first,String key,boolean deployed,String resource)throws Exception{
        List<Entry> out=new ArrayList<>();
        for(JSONObject page:pages(first,key))out.addAll(parse(page,deployed,resource));
        return out;
    }
    static List<Entry> deployments(String id,String token)throws Exception{
        if(!id.isEmpty()){
            String url=deploymentUrl(id);
            String account=id.trim().replaceAll("/+$","");
            String resource=s(o(pages(ARM+account+API,token).get(0),"properties"),"endpoint");
            return models(url,token,true,resource);
        }
        List<Entry> out=new ArrayList<>();int skipped=0;
        for(JSONObject subs:pages(ARM+"/subscriptions?api-version=2022-12-01",token)){
            JSONArray subscriptions=a(subs,"value");
            for(int i=0;i<subscriptions.length();i++){
                JSONObject sub=at(subscriptions,i);
                if(!"Enabled".equalsIgnoreCase(s(sub,"state")))continue;
                String sid=req(sub,"subscriptionId");
                if(!sid.matches("[a-zA-Z0-9-]+"))continue;
                try{
                    for(JSONObject page:pages(ARM+"/subscriptions/"+sid+"/providers/Microsoft.CognitiveServices/accounts"+API,token)){
                        JSONArray accounts=a(page,"value");
                        for(int j=0;j<accounts.length();j++){
                            JSONObject account=at(accounts,j);
                            if(!Arrays.asList("OpenAI","AIServices","CognitiveServices").contains(s(account,"kind")))continue;
                            String endpoint=s(o(account,"properties"),"endpoint");
                            try{out.addAll(models(deploymentUrl(req(account,"id")),token,true,endpoint));}
                            catch(Exception e){skipped++;}
                        }
                    }
                }catch(Exception e){skipped++;}
            }
        }
        if(skipped>0)out.add(new Entry("","有 "+skipped+" 项读取失败，结果可能不完整。可指定资源 ID 重试。","",""));
        return out;
    }
}
