package com.desirepath.app;

import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;

public class UpgradeTest {
    @Test public void noImplicitPlanner(){
        JSONObject session=new DomainTest().session(Domain.initial(),false);
        String rendered=ProcessTemplate.render(session,"custom {{角色}}");
        assertTrue(rendered.contains("custom JULIA"));
        assertTrue(rendered.contains("确定阅读材料"));
        assertTrue(rendered.contains("行动与机制"));
        assertFalse(rendered.contains(Planning.loadRule(o(session,"params"))));
        JSONArray input=a(Route.PROCESS.payload("test",rendered),"input");
        assertEquals(1,input.length());
        assertEquals("user",s(at(input,0),"role"));
        assertEquals(rendered,s(at(input,0),"content"));
    }
    @Test public void auditIsIndependent(){
        JSONObject x=new DomainTest().mappedSession(Domain.initial(),false);
        JSONArray rows=copy(a(x,"mapping"));
        String review=Planning.audit(x,arr(),0,"",rows);
        assertTrue(review.contains("checks"));
        assertTrue(review.contains("反事实"));
        assertTrue(review.contains("准备阶段"));
        assertFalse(review.contains("返回单个 JSON 对象"));
        assertFalse(Planning.draft(x,arr(),0,"").contains("checks"));
        assertTrue(Planning.draft(x,arr(),0,"").contains("trigger"));
    }
    @Test public void failedAuditCannotMutateSavedMapping(){
        JSONObject x=new DomainTest().session(Domain.initial(),false);
        String before=x.toString();
        JSONArray rows=copy(a(x,"mapping"));
        try{Planning.check(rows,obj("checks",arr(obj("stageId","S1","pass",false,"basis","fix"),obj(),obj())));fail();}
        catch(IllegalArgumentException ok){assertEquals(before,x.toString());}
    }
    @Test public void reorderedRowsPreserveActionBindings(){
        JSONObject x=new DomainTest().mappedSession(Domain.initial(),false);
        JSONArray rows=a(x,"mapping");
        JSONArray ordered=Planning.validate(obj("mapping",arr(at(rows,1),at(rows,2),at(rows,0))),x,0);
        assertEquals("A1",s(at(ordered,0),"actionId"));
        assertEquals(3,ordered.length());
    }
    @Test(expected=IllegalArgumentException.class) public void duplicateStillRejected(){
        JSONObject x=new DomainTest().mappedSession(Domain.initial(),false);
        JSONArray rows=a(x,"mapping");
        Planning.validate(obj("mapping",arr(at(rows,1),at(rows,1),at(rows,0))),x,0);
    }
    @Test public void versionsAndAliases(){
        List<Catalog.Entry> models=Catalog.parse(obj("data",arr(obj("id","first"),obj("id","second"))),false,"");
        List<Catalog.Entry> ext=Catalog.parse(obj("models",arr(obj("id","first","version","2026.1","aliases",arr("latest")))),false,"");
        List<Catalog.Entry> all=Catalog.combine(models,ext);
        assertEquals(3,all.size());assertEquals("latest",all.get(1).id);
        assertTrue(all.get(0).label.contains("2026.1"));
        assertTrue(all.get(1).label.contains("别名"));
    }
    @Test public void distinctAzureDeployments(){
        JSONArray values=arr();
        for(String v:new String[]{"2025","2026"})values.put(obj("name","app-"+v,"type","ModelDeployment","modelName","example","modelVersion",v));
        List<Catalog.Entry> rows=Catalog.parse(obj("value",values),true,"");
        assertEquals(2,rows.size());
        assertEquals("app-2026",rows.get(1).id);
        assertTrue(rows.get(0).label.contains("版本 2025"));
    }
    @Test public void directoryDoesNotCopyQuerySecrets(){
        assertEquals("https://example.org/v1/models",Catalog.directory("https://example.org/v1/chat/completions?secret=xyz"));
    }
}
