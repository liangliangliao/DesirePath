package com.desirepath.app;

import okhttp3.Request;
import java.net.URI;
import java.util.*;
import org.json.*;
import static com.desirepath.app.Jsons.*;

final class Catalog {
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
    static String project(String raw){
        String value=raw.trim().replaceAll("/+$","");
        if(!value.matches("https://[A-Za-z0-9-]+[.]services[.]ai[.]azure[.]com/api/projects/[A-Za-z0-9_-][A-Za-z0-9_.-]*"))
            throw new IllegalArgumentException("请粘贴 Foundry 项目终结点，含 /api/projects/项目名");
        return value;
    }
    static String deploymentUrl(String endpoint){
        return project(endpoint)+"/deployments?api-version=v1&deploymentType=ModelDeployment";
    }
    static String inference(String endpoint,String address){
        if(endpoint.isEmpty())return address;
        String base=origin(project(endpoint));
        if(address.isEmpty()||address.equals(endpoint)||address.equals(endpoint+"/"))return base;
        String resource=origin(address);
        if(resource.equalsIgnoreCase(base))return address;
        if(resource.equalsIgnoreCase(base.replace(".services.ai.",".openai.")))return address;
        throw new IllegalArgumentException("项目与推理资源不匹配，请留空推理地址以使用项目所属资源");
    }
    static String nextPage(String first,String current,String next){
        URI candidate=next.startsWith("?")?URI.create(current.split("[?]",2)[0]+next):URI.create(current).resolve(next);
        URI root=URI.create(first);
        if(!origin(first).equalsIgnoreCase(origin(candidate.toString()))||candidate.getRawFragment()!=null||
                !root.getRawPath().equals(candidate.getRawPath()))
            throw new IllegalArgumentException("分页超出当前接口范围，已停止请求");
        return candidate.toString();
    }
    static String detail(String field,String value){
        return value.isEmpty()||"null".equals(value)?"":" · "+field+value;
    }
    static List<Entry> parse(JSONObject page,boolean deployed,String resource){
        List<Entry> list=new ArrayList<>();
        JSONArray rows=a(page,deployed?"value":page.has("models")?"models":"data");
        for(int i=0;i<rows.length();i++){
            JSONObject row=at(rows,i);
            if(deployed){
                if(!"ModelDeployment".equals(s(row,"type")))continue;
                String id=req(row,"name"),name=req(row,"modelName");
                String version=s(row,"modelVersion");
                String label=id+"\n"+name+detail("",s(row,"modelPublisher"))
                    +detail("版本 ",version.isEmpty()?"未提供":version)+detail("连接 ",s(row,"connectionName"));
                list.add(new Entry(id,label,resource,name));
                continue;
            }
            String id=req(row,"id"),name=id,version=s(row,"version");
            String label=id+"\n"+(page.has("models")?"语言模型":"模型")+detail("",s(row,"owned_by"))+detail("版本 ",version);
            list.add(new Entry(id,label,resource,name));
                JSONArray aliases=a(row,"aliases");
                for(int k=0;k<aliases.length();k++){
                    String alias=aliases.optString(k,"").trim();
                    if(!alias.isEmpty()&&!alias.equals(id))
                        list.add(new Entry(alias,alias+"\n别名 → "+id+detail("版本 ",version),resource,name));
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
    static String directory(String address){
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
            url=next.isEmpty()?"":nextPage(first,url,next);
        }
        return out;
    }
    static List<Entry> models(String first,String key,boolean deployed,String resource)throws Exception{
        List<Entry> out=new ArrayList<>();
        for(JSONObject page:pages(first,key))out.addAll(parse(page,deployed,resource));
        return out;
    }
    static List<Entry> deployments(String endpoint,String token)throws Exception{
        if(token.isEmpty())throw new IllegalArgumentException("请填写 Foundry 项目访问令牌");
        Map<String,Entry> rows=new TreeMap<>();
        for(JSONObject page:pages(deploymentUrl(endpoint),token)){
            if(page.optJSONArray("value")==null)throw new java.io.IOException("项目部署响应格式异常");
            for(Entry item:parse(page,true,endpoint))rows.put(item.id,item);
        }
        return new ArrayList<>(rows.values());
    }
}
