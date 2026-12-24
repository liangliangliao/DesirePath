package com.desirepath.app;

import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.json.*;
import okhttp3.*;
import static com.desirepath.app.Jsons.*;

final class Transport {
    // No pooled idle connections between expensive sequential generation / review calls.
    static final OkHttpClient CLIENT=new OkHttpClient.Builder()
        .connectionPool(new ConnectionPool(0,1,TimeUnit.SECONDS))
        .connectTimeout(25,TimeUnit.SECONDS).readTimeout(240,TimeUnit.SECONDS)
        .writeTimeout(60,TimeUnit.SECONDS).callTimeout(10,TimeUnit.MINUTES)
        .retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false).build();
    static final int LIMIT=8*1024*1024;
    static JSONObject execute(Request request,boolean stream,boolean azure) throws Exception{
        long start=System.nanoTime();
        String phase="等待响应头";
        String trace="";
        try(Response response=CLIENT.newCall(request).execute()){
            String id=response.header("x-request-id","");
            if(id.matches("[a-zA-Z0-9._-]{1,100}"))trace=" · 请求 ID "+id;
            if(!response.isSuccessful())throw new IOException("HTTP "+response.code()+" · "+
                (azure?AzureConfig.error(response.code()):"请检查服务权限、模型和额度")+trace);
            ResponseBody body=response.body();
            if(body==null)throw new EOFException();
            phase="读取响应";
            if(stream&&response.header("Content-Type","").toLowerCase(Locale.ROOT).contains("text/event-stream"))
                return events(new BufferedReader(body.charStream()));
            StringBuilder buf=new StringBuilder();
            Reader reader=body.charStream();char[] part=new char[8192];int n;
            while((n=reader.read(part))!=-1){
                if(buf.length()+n>LIMIT)throw new IOException("响应超过读取上限");
                buf.append(part,0,n);
            }
            if(buf.length()==0)throw new EOFException();
            try{return new JSONObject(buf.toString());}
            catch(JSONException e){throw new IOException("未收到完整 JSON 数据"+trace);}
        }catch(IOException e){
            String error=String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT);
            if(e instanceof EOFException||e instanceof InterruptedIOException||e instanceof java.net.SocketException||
                error.contains("end of stream")||error.contains("stream was reset")||error.contains("closed")){
                throw new InterruptedIOException(phase+"时连接中断或超时 · "+TimeUnit.NANOSECONDS.toSeconds(System.nanoTime()-start)+" 秒"+trace);
            }
            throw e;
        }
    }
    static JSONObject events(BufferedReader in)throws Exception{
        StringBuilder pending=new StringBuilder(),delta=new StringBuilder();
        JSONArray items=arr();int size=0;
        for(;;){
            String line=in.readLine();
            if(line==null&&pending.length()==0)throw new EOFException();
            if(line!=null&&!line.isEmpty()){
                size+=line.length();
                if(size>LIMIT)throw new IOException("事件流超过读取上限");
                if(line.startsWith("data:"))pending.append(line.substring(5).trim()).append('\n');
                continue;
            }
            if(pending.length()==0)continue;
            String json=pending.toString().trim();pending.setLength(0);
            if("[DONE]".equals(json))throw new EOFException();
            JSONObject event;
            try{event=new JSONObject(json);}catch(JSONException e){throw new EOFException();}
            switch(s(event,"type")){
                case "response.output_text.delta":delta.append(s(event,"delta"));break;
                case "response.output_item.done":items.put(o(event,"item"));break;
                case "response.web_search_call.completed":
                    items.put(obj("type","web_search_call","status","completed"));break;
                case "error":case "response.failed":case "response.incomplete":
                    JSONObject response=o(event,"response");
                    String reason=s(o(response,"incomplete_details"),"reason");
                    if(reason.isEmpty())reason=s(o(response,"error"),"code");
                    if(reason.isEmpty())reason=s(o(event,"error"),"code");
                    if(reason.isEmpty())reason=s(event,"code");
                    if(!reason.matches("[a-zA-Z0-9_.-]{1,80}"))reason=s(event,"type");
                    throw new IOException("xAI 未完整返回 · "+reason);
                case "response.completed":
                    JSONObject result=o(event,"response");
                    if(!"completed".equals(s(result,"status")))throw new EOFException();
                    JSONArray output=a(result,"output");
                    boolean message=false;
                    for(int i=0;i<output.length();i++)message|="message".equals(s(at(output,i),"type"));
                    for(int i=0;i<items.length();i++){
                        JSONObject item=at(items,i);
                        if("web_search_call".equals(s(item,"type"))||(!message&&"message".equals(s(item,"type"))))output.put(item);
                    }
                    for(int i=0;i<output.length();i++)message|="message".equals(s(at(output,i),"type"));
                    if(!message&&delta.length()>0)output.put(obj("type","message","content",arr(obj("type","output_text","text",delta.toString()))));
                    put(result,"output",output);
                    return result;
            }
        }
    }
}
