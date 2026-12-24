package com.desirepath.app;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;
public class AzureWireTest {
    String root="https://test.services.ai.azure.com";
    @Test public void roundTrip(){
        AzureWire[] expected={AzureWire.CHAT,AzureWire.CLAUDE,AzureWire.INFERENCE,AzureWire.CHAT,AzureWire.RESPONSES};
        for(int i=0;i<expected.length;i++){
            AzureConfig c=new AzureConfig(AzureWire.select(root,i),"custom-deployment");
            assertEquals(c.endpoint,Route.AZURE.endpoint(c.endpoint));
            assertEquals(expected[i],AzureWire.type(c.endpoint));
        }
    }
    @Test public void claude()throws Exception{
        AzureWire w=AzureWire.CLAUDE;
        assertEquals("x-api-key",w.header());
        assertEquals("my-sonnet",s(w.body("my-sonnet","abc",false),"model"));
        assertTrue(w.body("my-sonnet","abc",false).has("max_tokens"));
        assertEquals("answer",w.read(obj("content",arr(obj("type","thinking","text","ignore"),obj("type","text","text","answer")))));
    }
    @Test public void responses()throws Exception{
        assertEquals("text",AzureWire.RESPONSES.read(obj("output",arr(obj("content",arr(obj("type","output_text","text","text")))))));
    }
    @Test public void foundry()throws Exception{
        AzureWire w=AzureWire.INFERENCE;
        assertEquals("api-key",w.header());
        assertFalse(w.body("my-model","PRIVATE",true).toString().contains("PRIVATE"));
        assertEquals("OK",w.read(obj("choices",arr(obj("message",obj("content","OK"))))));
    }
}
