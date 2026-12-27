package com.desirepath.app;

import java.io.*;
import java.net.InetAddress;
import java.util.Arrays;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;
import static com.desirepath.app.PlanStream.Mode.*;
import okhttp3.Request;
import okhttp3.mockwebserver.*;
import okio.Buffer;

public class PlanNetworkTest {
    static final String CHAT="/openai/v1/chat/completions",RESPONSES="/openai/v1/responses",CLAUDE="/anthropic/v1/messages";
    static final String MODEL="custom-plan-deployment",KEY="not-a-real-key";
    String event(JSONObject data){return "data: "+data+"\r\n\r\n";}
    String delta(String text,String reason){
        return event(obj("choices",arr(obj("index",0,"delta",obj("content",text),"finish_reason",reason))));
    }
    String chat(JSONObject json){
        String text=json.toString();
        return ": ping\n\n"+event(obj("choices",arr()))+event(obj("choices",arr(obj("delta",obj("role","assistant")))))+
            delta(text.substring(0,3),null)+delta(text.substring(3),null)+delta("","stop")+"data: [DONE]\n\n";
    }
    MockResponse chunks(String body){
        return new MockResponse().setHeader("Content-Type","text/event-stream").setChunkedBody(body,3);
    }
    Request request(Route route,String path,String prompt,PlanStream.Mode mode)throws Exception{
        return Ai.request(route,"https://example.org"+path,KEY,MODEL,prompt,false,mode);
    }
    JSONObject post(MockWebServer server,Route route,String path,String prompt,Transport.Progress p,PlanStream.Mode mode)throws Exception{
        Request local=request(route,path,prompt,mode).newBuilder().url(server.url(path)).build();
        return Ai.receive(route,local,KEY,false,p,mode);
    }
    @Test public void lostHeadersAfterUploadThenExplicitResumeFromDisk()throws Exception{
        GoalPlanTest fixture=new GoalPlanTest();
        JSONObject g=fixture.goal;
        put(g,"title","参加自学考试考取会计毕业证书");
        JSONObject draft=PlanDraft.start(g,obj("deadline","2年"),"",false,true);
        JSONObject outline=fixture.raw(fixture.group("报考",arr()),fixture.group("获证",arr()));
        JSONObject first=obj("milestoneIndex",1,"actions",arr(fixture.task("核对专业计划","清单","准备")));
        JSONObject last=obj("milestoneIndex",2,"actions",arr(fixture.task("核实已领取毕业证","毕业证书","检验")));
        try(MockWebServer server=new MockWebServer()){
            server.enqueue(chunks(chat(outline)));
            server.enqueue(chunks(chat(first)));
            server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));
            server.enqueue(chunks(chat(last)));
            for(int i=0;i<2;i++){
                String prompt=PlanDraft.prompt(fixture.root,g,draft);
                draft=PlanDraft.accept(draft,post(server,Route.AZURE,CHAT,prompt,new Transport.Progress(),STREAM));
                put(g,PlanDraft.KEY,draft);
            }
            String step=PlanDraft.prompt(fixture.root,g,draft);
            Transport.Progress p=new Transport.Progress();
            InterruptedIOException failure=assertThrows(InterruptedIOException.class,
                ()->post(server,Route.AZURE,CHAT,step,p,STREAM));
            assertTrue(failure.getMessage(),failure.getMessage().contains("等待响应头"));
            assertEquals(0,p.chars);assertNull(p.call);
            assertEquals(3,server.getRequestCount());
            JSONObject restored=new JSONObject(g.toString()),saved=o(restored,PlanDraft.KEY);
            assertEquals(1,PlanDraft.next(saved));assertFalse(restored.has("proposal"));
            assertEquals("2年",s(o(saved,"inputs"),"deadline"));assertFalse(o(saved,"inputs").has("budgetMinutes"));
            String resume=PlanDraft.prompt(fixture.root,restored,saved);
            assertTrue(resume.contains("第 2 个里程碑"));assertTrue(resume.contains("核对专业计划"));
            assertFalse(resume.contains("对照清单逐项检查，记录差异"));
            JSONObject completed=PlanDraft.accept(saved,post(server,Route.AZURE,CHAT,resume,new Transport.Progress(),STREAM));
            JSONObject plan=PlanDraft.finish(restored,completed);
            assertEquals(2,a(plan,"actions").length());assertEquals("毕业证书",s(plan,"proof"));
            assertEquals("A1",s(at(a(plan,"actions"),1),"after"));
            assertEquals(4,server.getRequestCount());
            RecordedRequest firstRequest=server.takeRequest();
            assertEquals("text/event-stream",firstRequest.getHeader("Accept"));
            JSONObject body=new JSONObject(firstRequest.getBody().readUtf8());
            assertTrue(body.getBoolean("stream"));assertEquals(MODEL,s(body,"model"));
            assertTrue(body.toString().contains("2年"));assertFalse(body.toString().contains("doneState"));
            assertFalse(saved.toString().contains(KEY));
        }
    }
    @Test public void generalChatTracksUnicodeAndHonorsDone()throws Exception{
        try(MockWebServer server=new MockWebServer()){
            String json=obj("title","会计自考").toString();
            server.enqueue(new MockResponse().setHeader("Content-Type","text/plain")
                .setChunkedBody(": hello\n\n"+delta(json,null)+"data: [DONE]\n\n",1));
            Transport.Progress p=new Transport.Progress();
            assertEquals("会计自考",s(post(server,Route.GENERAL,CHAT,"计划",p,STREAM),"title"));
            assertEquals(json.length(),p.chars);
        }
    }
    @Test public void responsesUsesCompletedEventAndRejectsIncomplete()throws Exception{
        try(MockWebServer server=new MockWebServer()){
            String text=event(obj("type","response.output_text.delta","delta",obj("ok",true).toString()));
            server.enqueue(chunks(text+event(obj("type","response.completed","response",obj("status","completed")))));
            server.enqueue(chunks(text+event(obj("type","response.incomplete"))));
            assertTrue(post(server,Route.AZURE,RESPONSES,"总纲",new Transport.Progress(),STREAM).getBoolean("ok"));
            assertThrows(IOException.class,()->post(server,Route.AZURE,RESPONSES,"总纲",new Transport.Progress(),STREAM));
            assertTrue(new JSONObject(server.takeRequest().getBody().readUtf8()).has("input"));
        }
    }
    @Test public void claudeTextOnlyAndNoMaxTokensPartial()throws Exception{
        try(MockWebServer server=new MockWebServer()){
            String start="event: message_start\n"+event(obj("message",obj()))+event(obj("type","ping"))+
                event(obj("type","content_block_delta","delta",obj("type","thinking_delta","thinking","ignore")))+
                event(obj("type","content_block_delta","delta",obj("type","text_delta","text",obj("value","目标").toString())));
            String end=event(obj("type","message_stop"));
            for(String reason:new String[]{"end_turn","max_tokens"})
                server.enqueue(chunks(start+event(obj("type","message_delta","delta",obj("stop_reason",reason)))+end));
            assertEquals("目标",s(post(server,Route.AZURE,CLAUDE,"总纲",new Transport.Progress(),STREAM),"value"));
            assertThrows(IOException.class,()->post(server,Route.AZURE,CLAUDE,"总纲",new Transport.Progress(),STREAM));
            assertEquals(KEY,server.takeRequest().getHeader("x-api-key"));
        }
    }
    @Test public void acceptsBufferedGatewayAndManualNonStreaming()throws Exception{
        try(MockWebServer server=new MockWebServer()){
            String body=obj("choices",arr(obj("message",obj("content",obj("ok",true).toString()),"finish_reason","stop"))).toString();
            for(PlanStream.Mode mode:new PlanStream.Mode[]{STREAM,BUFFERED}){
                server.enqueue(new MockResponse().setBody(body));
                assertTrue(post(server,Route.GENERAL,CHAT,"计划",new Transport.Progress(),mode).getBoolean("ok"));
                RecordedRequest sent=server.takeRequest();
                assertEquals(mode==STREAM,new JSONObject(sent.getBody().readUtf8()).has("stream"));
            }
            assertEquals(2,server.getRequestCount());
        }
    }
    @Test public void neverPromoteDeltasOnEofLengthOrError()throws Exception{
        try(MockWebServer server=new MockWebServer()){
            String valid=delta(obj("ok",true).toString(),null);
            for(String tail:new String[]{"",delta("","length"),event(obj("error",obj("message",KEY))),"data: {\"choices\":"}){
                server.enqueue(chunks(valid+tail));
                IOException error=assertThrows(IOException.class,
                    ()->post(server,Route.AZURE,CHAT,"计划",new Transport.Progress(),STREAM));
                assertFalse(error.getMessage().contains(KEY));
            }
            assertEquals(4,server.getRequestCount());
        }
    }
    @Test public void unsupportedStreamingDoesNotResubmitOrExposeErrorBody()throws Exception{
        try(MockWebServer server=new MockWebServer()){
            server.enqueue(new MockResponse().setResponseCode(400).setBody(KEY));
            IOException e=assertThrows(IOException.class,()->post(server,Route.AZURE,CHAT,"总纲",new Transport.Progress(),STREAM));
            assertTrue(e.getMessage().contains("取消流式"));assertFalse(e.getMessage().contains(KEY));
            assertEquals(1,server.getRequestCount());
        }
    }
    @Test public void connectCanTryAnotherAddressBeforePostingButBodyCannotReplay()throws Exception{
        try(MockWebServer server=new MockWebServer()){
            InetAddress listening=InetAddress.getByName("127.0.0.1");
            server.start(listening,0);
            server.enqueue(new MockResponse().setBody("ok"));
            okhttp3.OkHttpClient client=Transport.PLAN_CLIENT.newBuilder()
                .proxy(java.net.Proxy.NO_PROXY)
                .dns(host->Arrays.asList(InetAddress.getByName("127.0.0.2"),listening)).build();
            Request req=request(Route.GENERAL,CHAT,"总纲",STREAM).newBuilder()
                .url(server.url(CHAT).newBuilder().host("plan.test").build()).build();
            assertTrue(req.body().isOneShot());
            try(okhttp3.Response response=client.newCall(req).execute()){
                assertEquals("ok",response.body().string());
            }
            assertEquals(1,server.getRequestCount());
            assertThrows(java.net.ProtocolException.class,()->req.body().writeTo(new Buffer()));
        }
    }
    @Test public void serverRetryHintDoesNotReplayPaidPost()throws Exception{
        try(MockWebServer server=new MockWebServer()){
            server.enqueue(new MockResponse().setResponseCode(503).setHeader("Retry-After","0"));
            server.enqueue(chunks(chat(obj("ok",true))));
            IOException e=assertThrows(IOException.class,()->post(server,Route.AZURE,CHAT,"计划",new Transport.Progress(),STREAM));
            assertTrue(e.getMessage().contains("503"));
            assertEquals(1,server.getRequestCount());
        }
    }
    @Test public void leavesOrdinaryProbesAloneAndStreamsAllChatPaths()throws Exception{
        for(String path:new String[]{CHAT,"/models/chat/completions","/openai/deployments/custom-plan-deployment/chat/completions?api-version=2024-10-21"}){
            Request normal=Ai.request(Route.AZURE,"https://example.org"+path,KEY,MODEL,"test",true,null);
            assertNull(normal.header("Accept"));
            Request streaming=request(Route.AZURE,path,"计划",STREAM);
            Buffer b=new Buffer();streaming.body().writeTo(b);
            assertTrue(new JSONObject(b.readUtf8()).getBoolean("stream"));
            assertEquals("text/event-stream",streaming.header("Accept"));
        }
    }
}
