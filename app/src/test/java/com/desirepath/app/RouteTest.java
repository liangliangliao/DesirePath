package com.desirepath.app;

import org.junit.Test;
import org.json.JSONObject;
import static com.desirepath.app.Jsons.*;
import static org.junit.Assert.*;

public class RouteTest {
    @Test public void azureDeployment(){
        String base="https://example.openai.azure.com";
        for(String suffix:new String[]{"","/","/openai/v1/","/openai/v1/chat/completions"})
            assertEquals(base+"/openai/v1/chat/completions",Route.AZURE.endpoint(base+suffix));
        assertEquals("my-deployment",s(Route.AZURE.payload("my-deployment","test"),"model"));
    }
    @Test public void profileIsolation(){
        assertNotEquals(Route.GENERAL.slot(),Route.AZURE.slot());
        assertNotEquals(Route.PROCESS.slot(),Route.AZURE.slot());
        assertEquals(Route.PROCESS.slot(),Route.MAPPING.slot());
        assertEquals("https://api.grok.com/v1/responses",Route.PROCESS.endpoint("https://example.org"));
        assertEquals(Route.GROK,Route.MAPPING.endpoint("https://example.org"));
    }
    @Test public void onlyGenerationSearches(){
        JSONObject body=Route.PROCESS.payload("grok","hello");
        assertEquals("required",s(body,"tool_choice"));
        assertEquals("web_search",s(at(a(body,"tools"),0),"type"));
        assertEquals("web_search_call.action.sources",a(body,"include").optString(0));
        assertEquals("no_inline_citations",a(body,"include").optString(1));
        assertFalse(body.optBoolean("store",true));
        assertEquals(5,body.optInt("max_turns"));
        assertFalse(Route.MAPPING.payload("grok","hello").has("tools"));
    }
    JSONObject mock(String status){
        return obj("status","completed","output",arr(obj("type","web_search_call","status",status),obj("type","message","content",arr(obj("type","output_text","text","{}")))));
    }
    @Test public void searchSuccess() throws Exception{assertEquals("{}",Route.PROCESS.parse(mock("completed")));}
    @Test(expected=java.io.IOException.class) public void searchFailed() throws Exception{Route.PROCESS.parse(mock("failed"));}
    @Test(expected=java.io.IOException.class) public void noSearch() throws Exception{JSONObject result=mock("completed");a(result,"output").remove(0);Route.PROCESS.parse(result);}
    @Test public void reviewExcludesPrivateMapping(){
        JSONObject session=obj("process",arr("SECRET"),"adjustments",arr(obj("previous","SECRET")));
        assertFalse(Ai.reviewPrompt(session,"").contains("SECRET"));
    }
    @Test(expected=IllegalArgumentException.class) public void rejectHttp(){Route.AZURE.endpoint("http://example.org");}
}
