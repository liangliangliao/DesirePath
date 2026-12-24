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
}
