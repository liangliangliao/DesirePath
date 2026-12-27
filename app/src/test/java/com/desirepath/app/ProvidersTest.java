package com.desirepath.app;

import org.junit.Test;
import org.json.JSONObject;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;

public class ProvidersTest {
    @Test public void defaultIsXai(){
        assertEquals(Providers.XAI,Providers.normalize(null));
        assertEquals(Providers.XAI,Providers.normalize(""));
        assertEquals(Providers.XAI,Providers.normalize("other"));
        assertEquals(Route.PROCESS,Providers.processRoute(null));
        assertEquals(Route.MAPPING,Providers.mappingRoute(""));
        assertFalse(Providers.processUsesAzure(null));
    }
    @Test public void azureChoiceRoutesProcessAndMapping(){
        assertEquals(Route.AZURE,Providers.processRoute("azure"));
        assertEquals(Route.AZURE,Providers.mappingRoute("azure"));
        assertEquals("Azure 部署模型",Providers.label("azure"));
    }
    @Test public void pathReviewChoiceStaysIndependent(){
        assertEquals(Route.GENERAL,Providers.pathRoute(false));
        assertEquals(Route.AZURE,Providers.pathRoute(true));
        assertEquals(Route.PROCESS,Providers.processRoute("xai"));
        assertEquals(Route.AZURE,Providers.pathRoute(true));
        assertEquals(Route.AZURE,Providers.processRoute("azure"));
        assertEquals(Route.GENERAL,Providers.pathRoute(false));
    }
    @Test public void azureProcessDoesNotRequireSearchRecord() throws Exception{
        JSONObject azure=obj("choices",arr(obj("message",obj("content","{\"stages\":[]}"))));
        assertEquals("{\"stages\":[]}",Route.AZURE.parse(azure));
        JSONObject xai=obj("status","completed","output",arr(obj("type","message","content",arr(obj("type","output_text","text","{}")))));
        try{Route.PROCESS.parse(xai);fail();}
        catch(java.io.IOException expected){assertTrue(expected.getMessage().contains("联网搜索"));}
    }
    @Test public void consentIsSeparateFromOlderAzureConsent(){
        assertFalse(Providers.processConsent(true,true,false));
        assertTrue(Providers.processConsent(true,false,true));
        assertTrue(Providers.processConsent(false,true,false));
        assertFalse(Providers.processConsent(false,false,true));
        assertTrue(Providers.pathConsent(true,true,false));
        assertFalse(Providers.pathConsent(true,false,true));
    }
    @Test public void missingAzureDoesNotFallBack(){
        assertFalse(Providers.azureReady("","dep",true));
        assertFalse(Providers.azureReady("https://example.openai.azure.com","",true));
        assertFalse(Providers.azureReady("https://example.openai.azure.com","dep",false));
        assertTrue(Providers.azureReady("https://example.openai.azure.com","dep",true));
        assertTrue(Providers.missingAzureMessage().contains("不会改用 xAI"));
    }
    @Test public void xaiMappingDoesNotRequireSearchWhileProcessDoes() throws Exception{
        assertEquals(Route.PROCESS,Providers.processRoute("xai"));
        assertEquals(Route.MAPPING,Providers.mappingRoute("xai"));
        assertEquals(Route.MAPPING,Providers.mappingRoute(null));
        assertFalse(Route.MAPPING.payload("grok","hello").has("tools"));
        JSONObject xai=obj("status","completed","output",arr(obj("type","message","content",arr(obj("type","output_text","text","{}")))));
        assertEquals("{}",Route.MAPPING.parse(xai));
        try{Route.PROCESS.parse(xai);fail();}
        catch(java.io.IOException expected){assertTrue(expected.getMessage().contains("联网搜索"));}
    }
    @Test public void oldProcessStatusRequiresSearchVerified(){
        assertEquals("xAI · 已确认联网搜索",Providers.processStatus(true,"",true,"xai"));
        assertEquals("生成使用 xAI 联网搜索，映射仅发送给 xAI",Providers.processStatus(true,"",false,"xai"));
        assertFalse(Providers.processStatus(true,"",false,"xai").contains("已确认"));
        assertEquals("本次过程由 Azure 部署模型生成",Providers.processStatus(true,"azure",false,"azure"));
    }
    @Test public void oldPrefsMigrateToXai(){
        assertEquals(Providers.XAI,Providers.normalize(null));
        assertEquals(Route.MAPPING,Providers.mappingRoute(null));
        JSONObject session=obj("process",arr(obj("id","S1","title","准备","narrative","场面","mechanism","起步")),"processProviderUsed","azure");
        Archive.recordProcess(session,"generate",1);
        assertEquals("azure",s(at(a(session,"processHistory"),0),"provider"));
    }
}
