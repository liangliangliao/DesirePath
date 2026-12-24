package com.desirepath.app;

import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;

public class WorksTest {
    JSONObject response(){
        return obj("citations",arr("https://example.com/found"),
            "output",arr(
                obj("type","web_search_call","status","completed","action",obj("type","search","sources",arr(obj("url","https://Example.com/work/","title","检索到的作品")))),
                obj("type","message","content",arr(obj("type","output_text","text","{}","annotations",arr(obj("type","url_citation","url","https://example.com/cite","title","引用作品")))))));
    }
    @Test public void collectsSearchCitationsAndSources(){
        JSONArray citations=Works.citations(response());
        assertEquals(3,citations.length());
        assertEquals("https://example.com/found",s(at(citations,0),"url"));
        assertEquals("https://example.com/work",s(at(citations,1),"url"));
        assertEquals("检索到的作品",s(at(citations,1),"title"));
        assertEquals("https://example.com/cite",s(at(citations,2),"url"));
    }
    @Test public void keepsOnlyLinksFoundBySearch(){
        JSONObject result=obj("relatedWorks",arr(
            obj("title","保留作品","url","https://example.com/work"),
            obj("title","编造作品","url","https://invented.example/nope"),
            obj("title","引用作品","url","https://example.com/cite/")),
            "_citations",Works.citations(response()));
        JSONObject accepted=Works.accept(result,false);
        assertEquals(Works.SEARCHED,s(accepted,"worksStatus"));
        assertEquals(2,a(accepted,"relatedWorks").length());
        assertEquals("https://example.com/work",s(at(a(accepted,"relatedWorks"),0),"url"));
        assertEquals("https://example.com/cite",s(at(a(accepted,"relatedWorks"),1),"url"));
    }
    @Test public void emptyWhenNoVerifiedWorks(){
        JSONObject accepted=Works.accept(obj("relatedWorks",arr(obj("title","编造","url","https://invented.example/x")),"_citations",arr()),false);
        assertEquals(Works.NONE,s(accepted,"worksStatus"));
        assertEquals(0,a(accepted,"relatedWorks").length());
        assertTrue(Works.summary(accepted).contains("未找到"));
    }
    @Test public void azureDoesNotKeepInventedLinks(){
        JSONObject accepted=Works.accept(obj("relatedWorks",arr(obj("title","编造","url","https://example.com/work")),"_citations",Works.citations(response())),true);
        assertEquals(Works.NOT_SEARCHED,s(accepted,"worksStatus"));
        assertEquals(0,a(accepted,"relatedWorks").length());
        assertTrue(Works.summary(accepted).contains("Azure"));
        assertTrue(Works.summary(accepted).contains("未联网搜索"));
    }
    @Test public void rejectsNonHttpsLinks(){
        assertEquals("",Works.normalize("http://example.com/work"));
        assertEquals("",Works.normalize("javascript:alert(1)"));
        assertEquals("https://example.com/work",Works.normalize("https://Example.com/work/"));
    }
}
