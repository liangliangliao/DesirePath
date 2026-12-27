package com.desirepath.app;

import java.io.*;
import org.json.*;
import static com.desirepath.app.Jsons.*;

/** Decoder for one planning request. It never promotes a partial JSON fragment on disconnect. */
final class PlanStream {
    enum Mode { STREAM, BUFFERED }
    final AzureWire wire;
    final Transport.Progress progress;
    final StringBuilder text=new StringBuilder();
    final JSONArray items=arr();
    String stop="";
    PlanStream(AzureWire wire,Transport.Progress progress){
        this.wire=wire;
        this.progress=progress;
    }
    void append(String part){
        if(part.isEmpty())return;
        text.append(part);
        progress.phase="正在接收计划";
        progress.chars=text.length();
    }
    static void finish(String reason,String normal)throws IOException{
        if(reason.isEmpty()||normal.equals(reason))return;
        if("length".equals(reason)||"max_tokens".equals(reason))
            throw new IOException("本段达到模型输出上限，尚未完成");
        throw new IOException("模型提前结束了本段生成");
    }
    static void validate(JSONObject result,AzureWire wire)throws IOException{
        if(!result.isNull("error"))throw new IOException("服务返回生成错误");
        if(wire==AzureWire.RESPONSES){
            finish(s(result,"status"),"completed");
            JSONArray out=a(result,"output");
            for(int i=0;i<out.length();i++){
                JSONObject item=at(out,i);
                if(!"message".equals(s(item,"type")))continue;
                finish(s(item,"status"),"completed");
                JSONArray parts=a(item,"content");
                for(int j=0;j<parts.length();j++)if("refusal".equals(s(at(parts,j),"type")))
                    throw new IOException("服务拒绝本次请求");
            }
        }else if(wire==AzureWire.CLAUDE){
            finish(s(result,"stop_reason"),"end_turn");
        }else{
            if(a(result,"choices").length()==0)throw new IOException("未返回计划正文，请核对接口类型");
            finish(s(at(a(result,"choices"),0),"finish_reason"),"stop");
        }
    }
    JSONObject chatDone()throws IOException{
        if(wire==AzureWire.RESPONSES||wire==AzureWire.CLAUDE||text.length()==0)throw new EOFException();
        return obj("choices",arr(obj("finish_reason","stop","message",obj("content",text.toString()))));
    }
    JSONObject event(String type,JSONObject data)throws IOException{
        if(!data.isNull("error")||"error".equals(type))throw new IOException("计划服务返回流式错误");
        if(wire==AzureWire.CLAUDE){
            if("content_block_start".equals(type)){
                JSONObject block=o(data,"content_block");
                if("text".equals(s(block,"type")))append(s(block,"text"));
            }else if("content_block_delta".equals(type)){
                JSONObject delta=o(data,"delta");
                if("text_delta".equals(s(delta,"type")))append(s(delta,"text"));
            }else if("message_delta".equals(type)){
                JSONObject delta=o(data,"delta");
                if(!delta.isNull("stop_reason"))stop=s(delta,"stop_reason");
                finish(stop,"end_turn");
            }else if("message_stop".equals(type)){
                if(stop.isEmpty()||text.length()==0)throw new EOFException();
                return obj("stop_reason",stop,"content",arr(obj("type","text","text",text.toString())));
            }
        }else if(wire==AzureWire.RESPONSES){
            switch(type){
                case "response.output_text.delta":append(s(data,"delta"));break;
                case "response.output_text.done":
                    if(text.length()==0)append(s(data,"text"));
                    break;
                case "response.output_item.done":items.put(o(data,"item"));break;
                case "response.completed":
                    return Transport.assemble(o(data,"response"),items,text.toString());
                case "response.refusal.delta":case "response.refusal.done":
                case "response.failed":case "response.incomplete":case "response.cancelled":
                    throw new IOException("计划服务未完成本段生成");
            }
        }else{
            // Azure may send prompt annotations (empty choices) or role-only chunks first.
            JSONArray choices=a(data,"choices");
            for(int i=0;i<choices.length();i++){
                JSONObject choice=at(choices,i);
                if(choice.optInt("index",0)!=0)continue;
                JSONObject delta=o(choice,"delta");
                if(!delta.isNull("refusal")&&!s(delta,"refusal").isEmpty())throw new IOException("服务拒绝本次请求");
                if(delta.opt("content") instanceof String)append(s(delta,"content"));
                if(!choice.isNull("finish_reason")){
                    String reason=s(choice,"finish_reason");
                    finish(reason,"stop");
                    if("stop".equals(reason))return chatDone();
                }
            }
        }
        return null;
    }
}
