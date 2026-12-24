package com.desirepath.app;
import java.io.*;
import org.junit.Test;
import org.json.*;
import okhttp3.Request;
import okhttp3.mockwebserver.*;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;

public class NetworkTest {
    static String event(JSONObject e){return "data: "+e+"\r\n\r\n";}
    String stream(){
        return ": ping\n\n"+event(obj("type","response.web_search_call.completed"))+
            event(obj("type","response.output_text.delta","delta","中文"))+
            event(obj("type","response.completed","response",obj("status","completed")));
    }
    @Test public void chunks()throws Exception{
        try(MockWebServer server=new MockWebServer()){
            server.enqueue(new MockResponse().setHeader("Content-Type","text/event-stream").setChunkedBody(stream(),3));
            JSONObject result=Transport.execute(new Request.Builder().url(server.url("/")).build(),true,false);
            assertEquals("中文",Route.PROCESS.parse(result));
        }
    }
    @Test public void truncatedResponse()throws Exception{
        try(MockWebServer server=new MockWebServer()){
            server.enqueue(new MockResponse().setHeader("Content-Type","text/event-stream").setBody(stream()).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY));
            try{Transport.execute(new Request.Builder().url(server.url("/")).build(),true,false);fail();}
            catch(InterruptedIOException expected){assertTrue(expected.getMessage().contains("读取响应"));}
            assertEquals(1,server.getRequestCount());
        }
    }
    @Test public void noHeaders()throws Exception{
        try(MockWebServer server=new MockWebServer()){
            server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START));
            try{Transport.execute(new Request.Builder().url(server.url("/")).build(),true,false);fail();}
            catch(InterruptedIOException expected){assertTrue(expected.getMessage().contains("等待响应头"));}
        }
    }
    @Test(expected=EOFException.class) public void noCompletion()throws Exception{
        Transport.events(new BufferedReader(new StringReader("data: [DONE]\n\n")));
    }
    @Test public void modelNames(){
        JSONObject deployment=obj("name","my-prod","type","ModelDeployment","modelName","claude","modelVersion","1");
        Catalog.Entry e=Catalog.parse(obj("value",arr(deployment)),true,"").get(0);
        assertEquals("my-prod",e.id);assertTrue(e.label.contains("claude"));
        assertEquals("grok-example",Catalog.parse(obj("data",arr(obj("id","grok-example"))),false,"").get(0).id);
    }
    @Test(expected=IllegalArgumentException.class) public void invalidResource(){
        Catalog.deploymentUrl("https://example.org/abc");
    }
    @Test public void deploymentRoute(){
        assertEquals("https://demo.services.ai.azure.com/api/projects/team/deployments?api-version=v1&deploymentType=ModelDeployment",Catalog.deploymentUrl("https://demo.services.ai.azure.com/api/projects/team/"));
    }
}
