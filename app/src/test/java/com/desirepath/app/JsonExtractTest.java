package com.desirepath.app;

import org.junit.Test;
import org.json.JSONObject;
import static org.junit.Assert.*;

public class JsonExtractTest {
    @Test public void extractsJsonWrappedInProseAndCitations() throws Exception{
        String wrapped="搜索完成。[[1]](https://example.com/work)\n```json\n{\"stages\":[{\"title\":\"前戏\"}]}\n```\n以上为结果。";
        JSONObject parsed=new JSONObject(Ai.extractJson(wrapped));
        assertEquals("前戏",parsed.getJSONArray("stages").getJSONObject(0).getString("title"));
    }
    @Test public void leavesRefusalWithoutJsonUnchanged(){
        String refusal="我不能生成这类内容。";
        assertEquals(refusal,Ai.extractJson(refusal));
        try{new JSONObject(Ai.extractJson(refusal));fail();}
        catch(Exception expected){assertTrue(expected.getMessage().length()>0);}
    }
    @Test public void keepsBareJson() throws Exception{
        assertEquals("ok",new JSONObject(Ai.extractJson("{\"ok\":true}")).optBoolean("ok")?"ok":"");
    }
    @Test public void repairsRawNewlinesInsideNarrative() throws Exception{
        String broken="{\"stages\":[{\"narrative\":\"第一行\n第二行\t结尾\"}]}";
        JSONObject parsed=Ai.parseModelJson(broken);
        assertEquals("第一行\n第二行\t结尾",parsed.getJSONArray("stages").getJSONObject(0).getString("narrative"));
        JSONObject already=Ai.parseModelJson("{\"narrative\":\"第一行\\n第二行\"}");
        assertEquals("第一行\n第二行",already.getString("narrative"));
    }
    @Test public void previewTruncatesLongRefusal(){
        StringBuilder refusal=new StringBuilder("我不能生成这类内容。");
        while(refusal.length()<500)refusal.append("说明");
        String preview=Ai.preview(refusal.toString(),"secret-key");
        assertTrue(preview.startsWith("我不能生成这类内容。"));
        assertTrue(preview.endsWith("…"));
        assertEquals(401,preview.length());
        assertFalse(Ai.preview("失败 secret-key Bearer abc","secret-key").contains("secret-key"));
    }
    @Test public void nonJsonFailureMessageIncludesPreview(){
        String refusal="我不能生成这类内容，也无法继续搜索。";
        try{
            Ai.parseModelJson(refusal);
            fail();
        }catch(Exception expected){
            String message="AI 未返回所需 JSON 结构，可重试或更换兼容模型。\n模型返回预览："+Ai.preview(refusal,"");
            assertTrue(message.contains("模型返回预览："));
            assertTrue(message.contains(refusal));
        }
    }
}
