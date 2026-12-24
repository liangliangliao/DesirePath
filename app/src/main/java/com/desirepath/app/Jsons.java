package com.desirepath.app;

import org.json.*;
import java.util.*;

final class Jsons {
    static JSONObject obj(Object... pairs) {
        JSONObject o = new JSONObject();
        for (int i=0;i<pairs.length;i+=2) put(o, (String)pairs[i], pairs[i+1]);
        return o;
    }
    static void put(JSONObject o,String k,Object v) {
        try { o.put(k,v == null ? JSONObject.NULL : v); } catch(JSONException e){ throw new IllegalArgumentException(e); }
    }
    static JSONArray arr(Object... values) { JSONArray a=new JSONArray(); for(Object v:values) a.put(v); return a; }
    static JSONArray a(JSONObject o,String k){ JSONArray a=o.optJSONArray(k); return a==null?new JSONArray():a; }
    static JSONObject o(JSONObject o,String k){ JSONObject n=o.optJSONObject(k); return n==null?new JSONObject():n; }
    static JSONObject at(JSONArray a,int i){ JSONObject n=a.optJSONObject(i); if(n==null) throw new IllegalArgumentException("数据格式错误："+i); return n; }
    static JSONObject copy(JSONObject o){ try{return new JSONObject(o.toString());}catch(JSONException e){throw new IllegalArgumentException(e);} }
    static JSONArray copy(JSONArray a){ try{return new JSONArray(a.toString());}catch(JSONException e){throw new IllegalArgumentException(e);} }
    static String s(JSONObject o,String k){return o.optString(k,"");}
    static String req(JSONObject o,String k){Object raw=o.opt(k); String v=raw instanceof String?((String)raw).trim():""; if(v.isEmpty()) throw new IllegalArgumentException("AI 缺少字段："+k); return v;}
    static String id(){return UUID.randomUUID().toString();}
    static JSONObject find(JSONArray array,String id){for(int i=0;i<array.length();i++){JSONObject v=array.optJSONObject(i); if(v!=null&&id.equals(s(v,"id")))return v;}return null;}
    static boolean contains(JSONArray a,String value){for(int i=0;i<a.length();i++)if(value.equals(a.optString(i)))return true;return false;}
    static void bounded(JSONArray a,int min,int max,String name){if(a.length()<min||a.length()>max)throw new IllegalArgumentException(name+"数量应为 "+min+"–"+max);}
}
