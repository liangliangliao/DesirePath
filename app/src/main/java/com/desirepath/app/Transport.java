package com.desirepath.app;

import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.json.*;
import okhttp3.*;
import static com.desirepath.app.Jsons.*;

final class Transport {
    static final OkHttpClient CLIENT=new OkHttpClient.Builder()
        .connectionPool(new ConnectionPool(0,1,TimeUnit.SECONDS))
        .connectTimeout(25,TimeUnit.SECONDS).readTimeout(240,TimeUnit.SECONDS)
        .writeTimeout(60,TimeUnit.SECONDS).callTimeout(10,TimeUnit.MINUTES)
        .retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false).build();
    // Allow alternative DNS routes before upload. Only use this client with a non-replayable POST.
    static final OkHttpClient PLAN_CLIENT=CLIENT.newBuilder().retryOnConnectionFailure(true).build();
    static RequestBody oneShot(RequestBody body){
        return new RequestBody(){
            private boolean started;
            @Override public boolean isOneShot(){return true;}
            @Override public MediaType contentType(){return body.contentType();}
            @Override public long contentLength()throws IOException{return body.contentLength();}
            @Override public synchronized void writeTo(okio.BufferedSink sink)throws IOException{
                if(started)throw new java.net.ProtocolException("已提交过本段，请手动确认后重试");
                started=true;
                body.writeTo(sink);
            }
        };
    }
    static final int LIMIT=8*1024*1024;
    static final class Progress {
        final long start=System.nanoTime();
        volatile String phase="等待响应头";
        volatile int chars;
        volatile Call call;
        volatile boolean cancelled;
        void cancel(){
            cancelled=true;
            Call current=call;
            if(current!=null)current.cancel();
        }
        String summary(){
            return phase+" · "+TimeUnit.NANOSECONDS.toSeconds(System.nanoTime()-start)+" 秒"+
                (chars>0?" · 已接收 "+chars+" 字符":"");
        }
    }
    static JSONObject execute(Request request,boolean stream,boolean azure)throws Exception{
        return execute(request,stream,azure,new Progress());
    }
    static JSONObject execute(Request request,boolean stream,boolean azure,Progress progress)throws Exception{
        return execute(request,stream,azure,progress,null);
    }
    static JSONObject execute(Request request,boolean stream,boolean azure,Progress progress,AzureWire planWire)throws Exception{
        boolean planning=planWire!=null,receivedHeaders=false;
        String trace="";
        OkHttpClient client=CLIENT;
        if(planning){
            progress.phase="连接计划服务";
            if(request.body()==null||!request.body().isOneShot())throw new IllegalArgumentException("计划请求不能自动重发");
            client=PLAN_CLIENT.newBuilder().eventListener(new okhttp3.EventListener(){
                @Override public void requestBodyStart(Call call){progress.phase="发送计划条件";}
                @Override public void requestBodyEnd(Call call,long byteCount){progress.phase="等待响应头";}
            }).build();
        }
        Call call=client.newCall(request);
        progress.call=call;
        if(progress.cancelled)call.cancel();
        try(Response response=call.execute()){
            receivedHeaders=true;
            String id=response.header("x-request-id",response.header("x-ms-request-id",""));
            if(id!=null&&id.matches("[a-zA-Z0-9._-]{1,100}"))trace=" · 请求 ID "+id;
            if(!response.isSuccessful()){
                int code=response.code();
                String reason=azure?AzureConfig.error(code):"请检查服务权限、模型和额度";
                if(request.url().encodedPath().startsWith("/api/projects/")){
                    if(code==401)reason="项目令牌已过期或无效，请更新 ai.azure.com 的 Entra 令牌";
                    if(code==403)reason="请检查当前身份的项目部署读取权限和网络限制";
                    if(code==404)reason="请核对项目终结点和项目名称";
                }else if(planning){
                    if(code==429)reason="计划服务已限流，请稍后继续";
                    if(code>=500)reason="计划服务暂不可用，请稍后继续";
                    if(stream&&(code==400||code==406||code==422))reason+="。若接口不支持流式输出，关闭弹窗后可取消流式接收";
                }else if(stream){
                    if(code==429)reason="已限流或额度不足，请稍后再试";
                    if(code>=500)reason="xAI 服务暂不可用，请稍后再试";
                    if(code==400)reason="请检查模型是否支持当前工具和请求参数";
                }
                throw new IOException("HTTP "+code+" · "+reason+trace);
            }
            ResponseBody body=response.body();
            if(body==null)throw new EOFException();
            progress.phase=planning?"已连接，等待计划正文":"读取响应";
            BufferedReader reader=new BufferedReader(body.charStream());
            if(stream){
                // Some gateways omit text/event-stream or override it with text/plain.
                int first;
                do{
                    reader.mark(1);
                    first=reader.read();
                }while(first=='\n'||first=='\r'||first==' '||first=='\t');
                if(first==-1)throw new EOFException();
                reader.reset();
                if(first=='d'||first=='e'||first==':'||first=='i'||first=='r'||
                        (first!='{'&&response.header("Content-Type","").toLowerCase(Locale.ROOT).contains("text/event-stream")))
                    return events(reader,progress,planning?new PlanStream(planWire,progress):null);
            }
            StringBuilder buf=new StringBuilder();
            char[] part=new char[8192];int n;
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
                String reason=e instanceof InterruptedIOException?"请求超时":"连接中断";
                boolean waiting="等待响应头".equals(progress.phase);
                if(e instanceof EOFException&&stream&&receivedHeaders)reason="未收到完整结束事件";
                String phase=planning||waiting||"读取响应".equals(progress.phase)?"":"读取响应 · ";
                InterruptedIOException failure=new InterruptedIOException(reason+" · "+phase+progress.summary()+trace);
                failure.initCause(e);
                throw failure;
            }
            throw e;
        }finally{progress.call=null;}
    }
    static JSONObject events(BufferedReader in)throws Exception{return events(in,new Progress());}
    static JSONObject events(BufferedReader in,Progress progress)throws Exception{
        return events(in,progress,null);
    }
    static JSONObject events(BufferedReader in,Progress progress,PlanStream plan)throws Exception{
        StringBuilder pending=new StringBuilder(),delta=new StringBuilder();
        JSONArray items=arr();
        String eventName="",doneText="";
        int size=0;
        for(;;){
            String line;
            try{line=in.readLine();}
            catch(IOException e){
                if(plan!=null||progress.cancelled||pending.length()>0||!eventName.isEmpty())throw e;
                return recover(items,doneText,e);
            }
            if(line==null&&plan!=null&&pending.length()==0)throw new EOFException();
            if(line==null&&!eventName.isEmpty()&&pending.length()==0)throw new EOFException();
            if(line==null&&pending.length()==0)return recover(items,doneText,new EOFException());
            if(line!=null&&!line.isEmpty()){
                size+=line.length();
                if(size>LIMIT)throw new IOException("事件流超过读取上限");
                if(line.startsWith("event:"))eventName=line.substring(6).trim();
                if(line.startsWith("data:"))pending.append(line.substring(5).trim()).append('\n');
                continue;
            }
            String name=eventName;eventName="";
            String json=pending.toString().trim();pending.setLength(0);
            if(json.isEmpty())continue;
            if("[DONE]".equals(json))return plan!=null?plan.chatDone():recover(items,doneText.isEmpty()?delta.toString():doneText,new EOFException());
            JSONObject event;
            try{event=new JSONObject(json);}catch(JSONException e){
                if(line==null||!json.endsWith("}"))throw new EOFException();
                throw new IOException((plan!=null?"计划":"xAI")+"流事件格式异常 · "+progress.summary());
            }
            String type=event.optString("type",name);
            if(plan!=null){
                JSONObject complete=plan.event(type,event);
                if(complete!=null)return complete;
                continue;
            }
            switch(type){
                case "response.created":case "response.in_progress":progress.phase="已连接，等待模型";break;
                case "response.web_search_call.searching":case "response.web_search_call.in_progress":
                    progress.phase="正在联网搜索";break;
                case "response.output_item.added":
                    if("web_search_call".equals(s(o(event,"item"),"type")))progress.phase="正在联网搜索";
                    break;
                case "response.output_text.delta":
                    delta.append(s(event,"delta"));progress.chars=delta.length();progress.phase="接收正文";break;
                case "response.output_text.done":
                    doneText=s(event,"text");
                    if(!doneText.isEmpty())progress.chars=doneText.length();
                    progress.phase="核对响应";break;
                case "response.output_item.done":
                    JSONObject item=o(event,"item");
                    items.put(item);
                    if("web_search_call".equals(s(item,"type"))&&"completed".equals(s(item,"status")))progress.phase="搜索完成，等待正文";
                    break;
                case "response.web_search_call.completed":
                    progress.phase="搜索完成，等待正文";
                    items.put(obj("type","web_search_call","status","completed"));break;
                case "error":case "response.failed":case "response.incomplete":case "response.cancelled":
                    JSONObject response=o(event,"response");
                    String reason=s(o(response,"incomplete_details"),"reason");
                    if(reason.isEmpty())reason=s(o(response,"error"),"code");
                    if(reason.isEmpty())reason=s(o(event,"error"),"code");
                    if(reason.isEmpty())reason=s(event,"code");
                    if(!reason.matches("[a-zA-Z0-9_.-]{1,80}"))reason=type;
                    throw new IOException("xAI 返回错误 · "+reason+" · "+progress.summary());
                case "response.completed":
                    JSONObject result=o(event,"response");
                    String status=s(result,"status");
                    if((!status.isEmpty()&&!"completed".equals(status))||!result.isNull("error"))
                        throw new IOException("xAI 结束状态异常 · "+progress.summary());
                    put(result,"status","completed");
                    return assemble(result,items,doneText.isEmpty()?delta.toString():doneText);
            }
        }
    }
    // A closed connection after a final item can lose only the outer envelope.
    // Never promote deltas alone, errors, refusals, or an unfinished item to success.
    static JSONObject recover(JSONArray items,String doneText,IOException failure)throws IOException{
        for(int i=0;i<items.length();i++){
            JSONObject item=at(items,i);
            if("message".equals(s(item,"type"))&&!"completed".equals(s(item,"status")))throw failure;
        }
        JSONObject result=assemble(obj("status","completed"),items,doneText);
        String content=Route.MAPPING.parse(result);
        if(!content.startsWith("{")||!content.endsWith("}"))throw failure;
        try{new JSONObject(content);}catch(JSONException invalid){throw failure;}
        return result;
    }
    static JSONObject assemble(JSONObject result,JSONArray items,String text){
        JSONArray output=a(result,"output");
        boolean message=false;
        for(int i=0;i<output.length();i++)message|="message".equals(s(at(output,i),"type"));
        for(int i=0;i<items.length();i++){
            JSONObject item=at(items,i);
            if("web_search_call".equals(s(item,"type"))){
                if(!replaceSearch(output,item))output.put(item);
            }else if(!message&&"message".equals(s(item,"type")))output.put(item);
        }
        enrichMessages(output,items);
        for(int i=0;i<output.length();i++)message|="message".equals(s(at(output,i),"type"));
        if(!message&&!text.isEmpty())output.put(obj("type","message","content",arr(obj("type","output_text","text",text))));
        put(result,"output",output);
        return result;
    }
    static boolean replaceSearch(JSONArray output,JSONObject incoming){
        String id=s(incoming,"id");
        for(int i=0;i<output.length();i++){
            JSONObject current=output.optJSONObject(i);
            if(current==null||!"web_search_call".equals(s(current,"type")))continue;
            boolean same=!id.isEmpty()&&id.equals(s(current,"id"));
            boolean sparse=a(o(current,"action"),"sources").length()==0&&s(o(current,"action"),"url").isEmpty();
            boolean incomingRich=a(o(incoming,"action"),"sources").length()>0||!s(o(incoming,"action"),"url").isEmpty();
            if((same||(id.isEmpty()&&sparse))&&(incomingRich||sparse)){
                try{output.put(i,incoming);}catch(JSONException ignored){}
                return true;
            }
            if(same)return true;
        }
        return false;
    }
    static void enrichMessages(JSONArray output,JSONArray items){
        for(int i=0;i<items.length();i++){
            JSONObject item=items.optJSONObject(i);
            if(item==null||!"message".equals(s(item,"type")))continue;
            if(a(firstText(item),"annotations").length()==0)continue;
            boolean replaced=false;
            for(int j=0;j<output.length();j++){
                JSONObject current=output.optJSONObject(j);
                if(current==null||!"message".equals(s(current,"type")))continue;
                if(a(firstText(current),"annotations").length()==0){
                    try{output.put(j,item);}catch(JSONException ignored){}
                    replaced=true;break;
                }
            }
            if(!replaced&&!hasMessage(output))output.put(item);
        }
    }
    static JSONObject firstText(JSONObject message){
        JSONArray parts=a(message,"content");
        for(int i=0;i<parts.length();i++){
            JSONObject part=parts.optJSONObject(i);
            if(part!=null&&"output_text".equals(s(part,"type")))return part;
        }
        return new JSONObject();
    }
    static boolean hasMessage(JSONArray output){
        for(int i=0;i<output.length();i++)if("message".equals(s(at(output,i),"type")))return true;
        return false;
    }
}
