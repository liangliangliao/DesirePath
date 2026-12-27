package com.desirepath.app;

import java.io.*;
import org.json.*;
import org.junit.Test;
import okhttp3.Request;
import okhttp3.mockwebserver.*;
import okio.Buffer;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;

public class RoleOutputTest {
    final ScenePlanTest f=new ScenePlanTest();
    final String key="fake-unit-test-key";
    Request request(Route route,RoleOutput role)throws Exception{
        return Ai.request(route,"https://example.org/openai/v1/chat/completions",key,
            route.xai()?"grok-4.6":"custom-deployment","自定义模板原文",false,null,role);
    }
    JSONObject body(Route route,RoleOutput role)throws Exception{
        Buffer b=new Buffer();request(route,role).body().writeTo(b);
        return new JSONObject(b.readUtf8());
    }
    JSONObject schema(JSONObject payload){
        JSONObject format=o(o(payload,"text"),"format");
        assertEquals("json_schema",s(format,"type"));
        return o(o(format,"schema"),"properties");
    }
    @Test public void fiveSceneRequestBindsIdsAndPreservesSearchAndTemplate()throws Exception{
        JSONArray ids=arr("A1","A2","A3","A4","A5");
        JSONObject payload=body(Route.PROCESS,RoleOutput.scenes(ids)),properties=schema(payload);
        assertTrue(payload.getBoolean("stream"));assertFalse(payload.getBoolean("store"));
        assertEquals("required",s(payload,"tool_choice"));
        assertEquals("web_search",s(at(a(payload,"tools"),0),"type"));
        assertEquals("自定义模板原文",s(at(a(payload,"input"),0),"content"));
        JSONObject rows=o(properties,"stages"),item=o(rows,"items"),fields=o(item,"properties");
        assertEquals(5,rows.getInt("minItems"));assertEquals(5,rows.getInt("maxItems"));
        assertEquals(ids.toString(),a(o(fields,"actionId"),"enum").toString());
        assertTrue(contains(a(item,"required"),"effect"));assertTrue(contains(a(item,"required"),"cue"));
        assertFalse(item.getBoolean("additionalProperties"));
        assertTrue(contains(a(o(fields,"analogy"),"required"),"breakthrough"));
        assertTrue(properties.has("relatedWorks"));
    }
    @Test public void mappingAndAuditHaveSeparateSchemas()throws Exception{
        JSONObject map=body(Route.MAPPING,RoleOutput.mapping(3));
        JSONObject checks=body(Route.MAPPING,RoleOutput.audit(2));
        assertFalse(map.has("tools"));assertFalse(checks.has("tools"));
        JSONObject rows=o(schema(map),"mapping"),fields=o(o(rows,"items"),"properties");
        assertEquals(3,rows.getInt("minItems"));
        assertTrue(fields.has("transfers"));assertTrue(fields.has("actionIds"));assertTrue(fields.has("stageIds"));
        JSONObject audit=o(schema(checks),"checks");
        assertEquals(2,audit.getInt("maxItems"));
        assertEquals("boolean",s(o(o(o(audit,"items"),"properties"),"pass"),"type"));
        assertThrows(IllegalArgumentException.class,()->request(Route.PROCESS,RoleOutput.mapping(2)));
    }
    @Test public void compatibilityRetainsSearchAndAzurePayloadIsUnchanged()throws Exception{
        RoleOutput scene=RoleOutput.scenes(arr("A2"));
        JSONObject legacy=body(Route.PROCESS,scene.compatible());
        assertFalse(legacy.has("text"));assertEquals("required",s(legacy,"tool_choice"));
        assertFalse(body(Route.PROCESS,null).has("text"));
        JSONObject azure=body(Route.AZURE,scene);
        assertTrue(azure.has("messages"));assertFalse(azure.has("text"));assertFalse(azure.has("tools"));
    }
    String event(JSONObject data){return "data: "+data+"\r\n\r\n";}
    MockResponse completed(String raw,boolean searched){
        String web=searched?event(obj("type","response.web_search_call.completed")):"";
        return new MockResponse().setHeader("Content-Type","text/event-stream").setChunkedBody(web+
            event(obj("type","response.output_text.delta","delta",raw))+
            event(obj("type","response.output_text.done","text",raw))+
            event(obj("type","response.completed","response",obj("status","completed"))),7);
    }
    JSONObject receive(MockWebServer server,Route route,RoleOutput role,Transport.Progress progress)throws Exception{
        Request local=request(route,role).newBuilder().url(server.url("/v1/responses")).build();
        return Ai.receive(route,local,key,false,progress,null);
    }
    @Test public void completedSearchAnd3176CharactersWithBrokenDialogueStillMapAllFive()throws Exception{
        JSONObject x=f.journey(5),reply=f.batch(x);
        JSONObject item=at(a(reply,"stages"),0);
        put(item,"cue","她说：\"现在核对科目4，好吗？\"");
        String raw=reply.toString().replace("\\\"","\"");
        assertThrows(JSONException.class,()->new JSONObject(raw));
        String content=raw.replaceFirst("对照清单","对照清单"+"甲".repeat(3176-raw.length()));
        assertEquals(3176,content.length());
        try(MockWebServer server=new MockWebServer()){
            server.enqueue(completed(content,true));
            Transport.Progress p=new Transport.Progress();
            JSONObject result=receive(server,Route.PROCESS,RoleOutput.scenes(ScenePlan.pending(x)),p);
            assertEquals(3176,p.chars);assertEquals(1,server.getRequestCount());
            JSONArray stages=ScenePlan.accept(x,result,Providers.XAI);
            assertEquals(5,stages.length());assertEquals(s(item,"cue"),s(at(stages,4),"cue"));
            put(x,"process",stages);
            JSONArray mapping=ScenePlan.primaryMapping(x);
            assertEquals(5,mapping.length());assertEquals("A5",s(at(mapping,4),"actionId"));
        }
    }
    @Test public void missingSearchAndFailedStreamCannotBeRescued()throws Exception{
        JSONObject x=f.journey(1);RoleOutput expected=RoleOutput.scenes(ScenePlan.pending(x));
        String json=f.batch(x).toString();
        try(MockWebServer server=new MockWebServer()){
            server.enqueue(completed(json,false));
            server.enqueue(new MockResponse().setBody(event(obj("type","response.web_search_call.completed"))+
                event(obj("type","response.output_text.done","text",json))+event(obj("type","response.incomplete"))));
            for(int i=0;i<2;i++)assertThrows(IOException.class,()->receive(server,Route.PROCESS,expected,new Transport.Progress()));
            assertEquals(0,ScenePlan.accepted(x));assertEquals(2,server.getRequestCount());
        }
    }
    @Test public void partialMappingCannotOverwriteSavedRows()throws Exception{
        JSONObject x=f.journey(2);f.generate(x);
        String old=a(x,"mapping").toString();
        RoleOutput role=RoleOutput.mapping(2);
        try(MockWebServer server=new MockWebServer()){
            server.enqueue(completed("{\"mapping\":[{\"id\":\"G1\"},",false));
            assertThrows(IOException.class,()->receive(server,Route.MAPPING,role,new Transport.Progress()));
            assertEquals(old,a(x,"mapping").toString());
        }
    }
}
