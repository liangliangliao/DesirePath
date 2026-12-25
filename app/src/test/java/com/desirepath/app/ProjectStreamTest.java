package com.desirepath.app;

import java.io.*;
import java.util.*;
import org.json.*;
import org.junit.Test;
import okhttp3.Request;
import okhttp3.mockwebserver.*;
import static com.desirepath.app.Jsons.*;
import static org.junit.Assert.*;
import static com.desirepath.app.NetworkTest.event;

public class ProjectStreamTest {
    final String project="https://demo.services.ai.azure.com/api/projects/p1";
    final String deploymentUrl=Catalog.deploymentUrl(project);
    final String search=event(obj("type","response.web_search_call.completed"));
    final String json=obj("stages",arr(obj("title","A","narrative","B","mechanism","C"))).toString();
    final String textDone=event(obj("type","response.output_text.done","text",json));
    JSONObject stream(String data)throws Exception{
        return Transport.events(new BufferedReader(new StringReader(data)));
    }
    @Test public void restrictProjectAndToken(){
        for(String bad:new String[]{"https://demo.services.ai.azure.com",project+"/../p2",project+"?key=1",
            project.replace("azure.com","azure.com.example.net"),project.replace("https","http"),project.replace("demo","user@demo")})
            assertThrows(IllegalArgumentException.class,()->Catalog.deploymentUrl(bad));
        assertEquals(deploymentUrl+"&page=2",Catalog.nextPage(deploymentUrl,deploymentUrl,deploymentUrl+"&page=2"));
        assertEquals(project+"/deployments?page=2",Catalog.nextPage(deploymentUrl,deploymentUrl,"?page=2"));
        for(String bad:new String[]{deploymentUrl.replace("p1","p2"),deploymentUrl.replace("demo","other"),"/openai/v1/models","https://example.org/"})
            assertThrows(IllegalArgumentException.class,()->Catalog.nextPage(deploymentUrl,deploymentUrl,bad));
    }
    @Test public void onlyModelDeployments(){
        JSONObject row=obj("type","ModelDeployment","name","prod-7","modelName","claude-test","modelVersion","2026","modelPublisher","Anthropic");
        List<Catalog.Entry> list=Catalog.parse(obj("value",arr(obj("name","unrelated","type","Other"),row)),true,project);
        assertEquals(1,list.size());
        Catalog.Entry e=list.get(0);
        assertTrue(e.label.contains("Anthropic"));assertTrue(e.label.contains("2026"));
        AzureConfig config=AzureWire.forDeployment("https://demo.openai.azure.com/openai/v1/chat/completions",0,e);
        assertEquals("prod-7",config.model);
        assertEquals("https://demo.services.ai.azure.com/anthropic/v1/messages",config.endpoint);
        assertEquals("https://demo.services.ai.azure.com/openai/v1/chat/completions",
            AzureWire.forDeployment(config.endpoint,0,new Catalog.Entry("test","test",project,"other")).endpoint);
        assertThrows(IllegalArgumentException.class,()->Catalog.inference(project,"https://other.openai.azure.com"));
    }
    @Test public void switchLegacyVersion(){
        String url="https://demo.openai.azure.com/openai/deployments/v1/chat/completions?api-version=2024-10-01";
        assertEquals(url.replace("/v1/","/v2/"),AzureWire.forDeployment(url,0,new Catalog.Entry("v2","",project,"model")).endpoint);
    }
    @Test public void processUsesBoundedToolTurns(){
        JSONObject body=Route.PROCESS.payload("grok-4.7","test");
        assertEquals("required",s(body,"tool_choice"));
        assertEquals(5,body.optInt("max_turns"));
        assertEquals("low",s(o(body,"reasoning"),"effort"));
        assertFalse(Route.PROCESS.payload("other","test").has("reasoning"));
        assertFalse(Route.MAPPING.payload("grok-4.7","test").has("max_turns"));
    }
    @Test public void textDoneWithoutEnvelope()throws Exception{
        String content=Route.PROCESS.parse(stream(search+textDone));
        assertEquals(1,Domain.validateProcess(new JSONObject(content),1).length());
        JSONArray repaired=Domain.validateProcess(new JSONObject(content),2);
        assertEquals(1,repaired.length());
        assertEquals(2,a(at(repaired,0),"actionIds").length());
        assertEquals("A1",a(at(repaired,0),"actionIds").optString(0));
        assertEquals("A2",a(at(repaired,0),"actionIds").optString(1));
        assertThrows(IOException.class,()->Route.PROCESS.parse(stream(textDone)));
    }
    @Test public void doneMarkerAndFullPayload()throws Exception{
        String delta=event(obj("type","response.output_text.delta","delta",json));
        assertEquals(json,Route.PROCESS.parse(stream(search+delta+"data: [DONE]\n\n")));
        assertThrows(EOFException.class,()->stream(search+delta));
        assertThrows(EOFException.class,()->stream(search+event(obj("type","response.output_text.delta","delta","{"))+"data: [DONE]\n\n"));
    }
    @Test public void failureBeatsCompletedText(){
        IOException e=assertThrows(IOException.class,()->stream(search+textDone+event(obj("type","response.incomplete",
            "response",obj("incomplete_details",obj("reason","max_output_tokens"))))));
        assertTrue(e.getMessage().contains("max_output_tokens"));
        assertThrows(IOException.class,()->stream(search+textDone+event(obj("type","response.failed"))));
    }
    @Test public void itemDoneWithoutEnvelope()throws Exception{
        JSONObject item=obj("type","message","status","completed","content",arr(obj("type","output_text","text",json)));
        assertEquals(json,Route.PROCESS.parse(stream(search+event(obj("type","response.output_item.done","item",item)))));
        put(item,"status","incomplete");
        assertThrows(IOException.class,()->stream(search+event(obj("type","response.output_item.done","item",item))));
    }
    @Test public void gatewayContentTypeAndNamedEvent()throws Exception{
        try(MockWebServer server=new MockWebServer()){
            String data="\r\n\n"+"event: response.web_search_call.completed\ndata: {}\n\n"+
                event(obj("type","response.output_text.delta","delta",json))+"event: response.completed\ndata: {}\n\n";
            server.enqueue(new MockResponse().setHeader("Content-Type","text/plain").setChunkedBody(data,2));
            Transport.Progress p=new Transport.Progress();
            JSONObject result=Transport.execute(new Request.Builder().url(server.url("/")).build(),true,false,p);
            assertEquals(json,Route.PROCESS.parse(result));assertEquals(json.length(),p.chars);
            assertNull(p.call);
        }
    }
    @Test public void cancelledBeforeStart()throws Exception{
        try(MockWebServer server=new MockWebServer()){
            Transport.Progress p=new Transport.Progress();p.cancel();
            Request request=new Request.Builder().url(server.url("/")).build();
            assertThrows(IOException.class,()->Transport.execute(request,true,false,p));
            assertEquals(0,server.getRequestCount());
        }
    }
    @Test public void expiredTokenHasSpecificMessage()throws Exception{
        try(MockWebServer server=new MockWebServer()){
            server.enqueue(new MockResponse().setResponseCode(401));
            Request request=new Request.Builder().url(server.url("/api/projects/p1/deployments")).build();
            IOException e=assertThrows(IOException.class,()->Transport.execute(request,false,false));
            assertTrue(e.getMessage().contains("令牌"));
        }
    }
}
