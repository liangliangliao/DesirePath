package com.desirepath.app;

import org.json.*;
import java.net.URI;
import java.util.*;
import static com.desirepath.app.Jsons.*;

final class Works {
    static final String SEARCHED="searched";
    static final String NONE="none";
    static final String NOT_SEARCHED="not_searched";
    static final String LEGACY="legacy";

    static String normalize(String raw){
        if(raw==null)return "";
        String url=raw.trim();
        if(url.isEmpty())return "";
        try{
            URI parsed=URI.create(url);
            if(!"https".equalsIgnoreCase(parsed.getScheme())||parsed.getHost()==null||parsed.getUserInfo()!=null)return "";
            String host=parsed.getHost().toLowerCase(Locale.ROOT);
            String path=parsed.getPath()==null?"":parsed.getPath();
            if(path.endsWith("/")&&path.length()>1)path=path.substring(0,path.length()-1);
            String query=parsed.getRawQuery();
            int port=parsed.getPort();
            return "https://"+host+(port>0&&port!=443?":"+port:"")+path+(query==null||query.isEmpty()?"":"?"+query);
        }catch(Exception e){return "";}
    }
    static JSONArray citations(JSONObject response){
        LinkedHashMap<String,JSONObject> found=new LinkedHashMap<>();
        if(response==null)return arr();
        collectCitations(response.opt("citations"),found);
        JSONArray output=a(response,"output");
        for(int i=0;i<output.length();i++){
            JSONObject item=output.optJSONObject(i);
            if(item==null)continue;
            if("web_search_call".equals(s(item,"type"))){
                collectSources(o(item,"action").opt("sources"),found);
                collectSources(item.opt("sources"),found);
                String opened=normalize(s(o(item,"action"),"url"));
                if(!opened.isEmpty())remember(found,opened,s(o(item,"action"),"title"));
            }
            if(!"message".equals(s(item,"type")))continue;
            JSONArray parts=a(item,"content");
            for(int j=0;j<parts.length();j++){
                JSONObject part=parts.optJSONObject(j);
                if(part==null)continue;
                JSONArray annotations=a(part,"annotations");
                for(int k=0;k<annotations.length();k++){
                    JSONObject annotation=annotations.optJSONObject(k);
                    if(annotation==null)continue;
                    String type=s(annotation,"type");
                    if(!"url_citation".equals(type)&&!"post_citation".equals(type))continue;
                    remember(found,s(annotation,"url"),s(annotation,"title"));
                }
            }
        }
        JSONArray rows=arr();
        for(JSONObject row:found.values())rows.put(row);
        return rows;
    }
    static void collectCitations(Object raw,LinkedHashMap<String,JSONObject> found){
        if(raw instanceof JSONArray){
            JSONArray list=(JSONArray)raw;
            for(int i=0;i<list.length();i++){
                Object item=list.opt(i);
                if(item instanceof String)remember(found,(String)item,"");
                else if(item instanceof JSONObject)remember(found,s((JSONObject)item,"url"),s((JSONObject)item,"title"));
            }
        }
    }
    static void collectSources(Object raw,LinkedHashMap<String,JSONObject> found){
        if(!(raw instanceof JSONArray))return;
        JSONArray list=(JSONArray)raw;
        for(int i=0;i<list.length();i++){
            Object item=list.opt(i);
            if(item instanceof String)remember(found,(String)item,"");
            else if(item instanceof JSONObject){
                JSONObject row=(JSONObject)item;
                remember(found,s(row,"url"),s(row,"title"));
            }
        }
    }
    static void remember(LinkedHashMap<String,JSONObject> found,String url,String title){
        String key=normalize(url);
        if(key.isEmpty())return;
        JSONObject existing=found.get(key);
        if(existing==null){
            found.put(key,obj("url",key,"title",cleanTitle(title,key)));
            return;
        }
        if(s(existing,"title").isEmpty()||s(existing,"title").equals(key))
            put(existing,"title",cleanTitle(title,key));
    }
    static String cleanTitle(String title,String url){
        String value=title==null?"":title.trim();
        return value.isEmpty()?url:value;
    }
    static JSONObject accept(JSONObject result,boolean azure){
        if(azure)return obj("relatedWorks",arr(),"worksStatus",NOT_SEARCHED);
        JSONArray citations=a(result,"_citations");
        Map<String,JSONObject> found=index(citations);
        JSONArray kept=arr();
        Set<String> used=new LinkedHashSet<>();
        JSONArray claimed=a(result,"relatedWorks");
        for(int i=0;i<claimed.length();i++){
            JSONObject row=claimed.optJSONObject(i);
            if(row==null)continue;
            String key=normalize(s(row,"url"));
            JSONObject citation=found.get(key);
            if(citation==null||!used.add(key))continue;
            String title=s(row,"title").trim();
            if(title.isEmpty())title=s(citation,"title");
            kept.put(obj("title",title.isEmpty()?key:title,"url",s(citation,"url")));
        }
        return obj("relatedWorks",kept,"worksStatus",kept.length()==0?NONE:SEARCHED);
    }
    static Map<String,JSONObject> index(JSONArray citations){
        LinkedHashMap<String,JSONObject> found=new LinkedHashMap<>();
        for(int i=0;i<citations.length();i++){
            JSONObject row=citations.optJSONObject(i);
            if(row==null)continue;
            remember(found,s(row,"url"),s(row,"title"));
        }
        return found;
    }
    static void attach(JSONObject session,JSONObject accepted){
        put(session,"relatedWorks",copy(a(accepted,"relatedWorks")));
        put(session,"worksStatus",s(accepted,"worksStatus"));
    }
    static void copyOnto(JSONObject target,JSONObject source){
        if(source!=null&&source.has("relatedWorks"))put(target,"relatedWorks",copy(a(source,"relatedWorks")));
        else target.remove("relatedWorks");
        if(source!=null&&!s(source,"worksStatus").isEmpty())put(target,"worksStatus",s(source,"worksStatus"));
        else target.remove("worksStatus");
    }
    static String statusOf(JSONObject holder){
        String status=s(holder,"worksStatus");
        if(!status.isEmpty())return status;
        return a(holder,"relatedWorks").length()>0?SEARCHED:LEGACY;
    }
    static String summary(JSONObject holder){
        String status=statusOf(holder);
        if(NOT_SEARCHED.equals(status))return "本次使用 Azure 生成，未联网搜索相关作品。";
        if(NONE.equals(status))return "未找到与当前主题相关、且能由本次搜索结果核对的公开作品，因此没有附上链接。";
        if(LEGACY.equals(status))return "这一版过程没有保存相关作品链接。";
        return "以下作品链接均来自本次联网搜索结果。正文是受公开资料启发的虚构角色扮演，不是该表演者的真实经历。";
    }
    static boolean same(JSONObject left,JSONObject right){
        return a(left,"relatedWorks").toString().equals(a(right,"relatedWorks").toString())
            &&statusOf(left).equals(statusOf(right));
    }
}
