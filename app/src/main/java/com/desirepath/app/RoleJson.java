package com.desirepath.app;

import org.json.*;
import static com.desirepath.app.Jsons.*;

/** Local decoding happens only after provider status, refusal and tool checks. */
final class RoleJson {
    static final String PARTIAL="_partialStages";
    static JSONObject parse(String raw,RoleOutput expected)throws JSONException{
        String text=raw.trim();
        if(text.startsWith("\uFEFF"))text=text.substring(1).trim();
        if(text.startsWith("```")){
            int nl=text.indexOf('\n'),end=text.lastIndexOf("```");
            if(nl>=0&&end>nl)text=text.substring(nl+1,end).trim();
        }
        if(text.startsWith("\"")){
            try{
                Object inner=new JSONTokener(text).nextValue();
                if(inner instanceof String)text=((String)inner).trim();
            }catch(JSONException invalid){/* Retain the original text for a possible wrapper. */}
        }
        // Do not run repair heuristics over valid dialogue, URLs, or literal backslashes.
        JSONObject result=read(text,expected);
        if(result!=null)return result;
        String fixed=Ai.escapeControlsInStrings(escapeDialogue(text));
        result=read(fixed,expected);
        if(result!=null)return result;
        if(expected.scenes()){
            JSONObject partial=salvage(fixed);
            if(partial!=null)return partial;
        }
        throw new JSONException("缺少可解析的 "+expected.root+" 数组");
    }
    private static JSONObject read(String text,RoleOutput expected){
        try{
            if(bareArray(text)){
                JSONTokener tokens=new JSONTokener(text);
                Object array=tokens.nextValue();
                if(array instanceof JSONArray&&tokens.nextClean()==0)return obj(expected.root,array);
            }
            int start=text.indexOf('{');
            if(start<0)return null;
            JSONObject value=new JSONObject(text.substring(start));
            JSONArray rows=value.optJSONArray(expected.root);
            if(rows==null)return null;
            JSONObject clean=obj(expected.root,rows);
            if(expected.scenes())put(clean,"relatedWorks",a(value,"relatedWorks"));
            return clean;
        }catch(JSONException malformed){return null;}
    }
    // Double quotes inside a string value are sometimes emitted literally around dialogue.
    // Only escape a quote that cannot terminate a value. Leave valid escapes untouched.
    static String escapeDialogue(String text){
        StringBuilder out=new StringBuilder(text.length());
        boolean quoted=false,value=false,escaped=false;
        char previous=0;
        for(int i=0;i<text.length();i++){
            char c=text.charAt(i);
            if(!quoted){
                if(c=='"'){quoted=true;value=previous==':';}
                if(!Character.isWhitespace(c))previous=c;
            }else if(escaped)escaped=false;
            else if(c=='\\')escaped=true;
            else if(c=='"'){
                if(value&&!endsValue(text,i+1))out.append('\\');
                else {quoted=false;previous=c;}
            }
            out.append(c);
        }
        return out.toString();
    }
    private static boolean bareArray(String text){
        if(!text.startsWith("["))return false;
        int start=spaces(text,1);
        return start<text.length()&&(text.charAt(start)=='{'||text.charAt(start)==']');
    }
    static int spaces(String text,int i){
        while(i<text.length()&&Character.isWhitespace(text.charAt(i)))i++;
        return i;
    }
    static boolean endsValue(String text,int i){
        int n=spaces(text,i);
        if(n==text.length())return true;
        char next=text.charAt(n);
        if(next=='}'||next==']')return true;
        if(next!=',')return false;
        int key=spaces(text,n+1);
        return key==text.length()||text.charAt(key)=='"'||text.charAt(key)=='}';
    }
    // Locate only the root stages property, even when relatedWorks precedes it.
    private static int arrayStart(String text){
        if(bareArray(text))return 1;
        int start=text.indexOf('{');
        if(start<0)return -1;
        boolean quoted=false,escape=false;
        int depth=1;
        for(int i=start+1;i<text.length();i++){
            char c=text.charAt(i);
            if(quoted){
                if(escape)escape=false;
                else if(c=='\\')escape=true;
                else if(c=='"')quoted=false;
            }else if(c=='"'){
                if(depth==1&&text.startsWith("\"stages\"",i)){
                    int colon=spaces(text,i+8);
                    if(colon<text.length()&&text.charAt(colon)==':'){
                        int open=spaces(text,colon+1);
                        if(open<text.length()&&text.charAt(open)=='[')return open+1;
                    }
                }
                quoted=true;
            }else if(c=='{'||c=='[')depth++;
            else if((c=='}'||c==']')&&--depth==0)break;
        }
        return -1;
    }
    // Never synthesize a missing field, bracket or ID. Ignore nested objects and braces
    // in quoted text. A broken last row cannot invalidate earlier, fully framed rows.
    private static JSONObject salvage(String text){
        int index=arrayStart(text);
        if(index<0)return null;
        JSONArray rows=arr();
        boolean quoted=false,escape=false;
        int depth=0,begin=index;
        for(int i=index;i<text.length();i++){
            char c=text.charAt(i);
            if(quoted){
                if(escape)escape=false;
                else if(c=='\\')escape=true;
                else if(c=='"')quoted=false;
                continue;
            }
            if(c=='"'){quoted=true;continue;}
            if(c=='{'||c=='['){depth++;continue;}
            if(depth==0&&(c==']'||c==',')){
                keep(rows,text.substring(begin,i));
                if(c==']')break;
                begin=i+1;
            }else if(c=='}'||c==']'){
                if(--depth<0)break;
                if(depth==0&&i+1==text.length())keep(rows,text.substring(begin));
            }
        }
        return obj("stages",rows,PARTIAL,true);
    }
    private static void keep(JSONArray rows,String raw){
        String item=raw.trim();
        if(!item.startsWith("{")||!item.endsWith("}"))return;
        try{
            JSONTokener in=new JSONTokener(item);
            JSONObject row=new JSONObject(in);
            if(in.nextClean()==0&&row.opt("actionId") instanceof String)rows.put(row);
        }catch(JSONException malformed){/* Only this element remains pending. */}
    }
}
