package com.desirepath.app;
import org.junit.Test;
import static org.junit.Assert.*;

public class AzureConfigTest {
    static final String ROOT="https://my-resource.openai.azure.com";
    static final String OLD=ROOT+"/openai/deployments/demo-1/chat/completions?api-version=2024-10-21";
    @Test public void legacyRoundTrip(){
        AzureConfig c=new AzureConfig(OLD,"");
        assertEquals("demo-1",c.model);
        assertEquals(OLD,c.endpoint);
        assertEquals(OLD,Route.AZURE.endpoint(c.endpoint));
        assertTrue(AzureConfig.legacy(c.endpoint));
    }
    @Test public void v1RoundTrip(){
        AzureConfig c=new AzureConfig(" my-resource.openai.azure.com/openai/v1/ "," demo ");
        assertEquals("demo",c.model);
        assertEquals(ROOT+"/openai/v1/chat/completions",c.endpoint);
        assertFalse(AzureConfig.legacy(c.endpoint));
    }
    @Test public void versionOnResource(){
        assertEquals(OLD,new AzureConfig(ROOT+"?api-version=2024-10-21","demo-1").endpoint);
    }
    @Test(expected=IllegalArgumentException.class) public void conflict(){new AzureConfig(OLD,"other");}
    @Test(expected=IllegalArgumentException.class) public void rejectKeyInUrl(){new AzureConfig(ROOT+"?api-key=secret","demo");}
    @Test(expected=IllegalArgumentException.class) public void rejectHttp(){new AzureConfig("http://example.org","demo");}
    @Test public void helpfulErrors(){assertTrue(AzureConfig.error(404).contains("部署"));assertTrue(AzureConfig.error(401).contains("密钥"));}
}
