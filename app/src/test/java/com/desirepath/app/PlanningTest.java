package com.desirepath.app;
import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;

public class PlanningTest {
    @Test public void historyFiltersPrivateDataAndOtherGoals(){
        JSONObject root=Domain.initial(),g=at(a(root,"goals"),0);
        for(int i=0;i<8;i++)a(root,"sessions").put(obj("primary",s(g,"id"),"cursor",i,"process","PRIVATE",
            "review",obj("next","step"+i),"logs",arr("PRIVATE")));
        a(root,"sessions").put(obj("primary","other","cursor",1,"review",obj("next","OTHER")));
        JSONArray history=Planning.history(root,g);
        assertEquals(5,history.length());
        assertEquals("step7",s(at(history,0),"next"));
        assertFalse(history.toString().contains("PRIVATE"));
        assertFalse(history.toString().contains("OTHER"));
    }
    @Test public void preservesCompletedRows(){
        JSONObject old=obj("mapping",arr(obj("stageId","S1"),obj("stageId","S2")));
        JSONArray next=Planning.merged(old,1,arr(obj("stageId","S2","pace","new")));
        assertEquals("S1",s(at(next,0),"stageId"));
        assertEquals("new",s(at(next,1),"pace"));
        assertFalse(at(a(old,"mapping"),1).has("pace"));
    }
    JSONObject check(String id,boolean pass){return obj("checks",arr(obj("stageId",id,"pass",pass,"basis","specific evidence")));}
    @Test public void reviewExposesReasons(){
        JSONArray rows=arr(obj("stageId","S1"));
        assertTrue(Planning.check(rows,check("S1",false)).contains("specific evidence"));
        assertFalse(at(rows,0).has("auditBasis"));
        assertEquals("",Planning.check(rows,check("S1",true)));
        assertTrue(at(rows,0).has("auditBasis"));
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsMisalignedReview(){
        Planning.check(arr(obj("stageId","S1")),check("S2",true));
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsMissingReview(){
        Planning.check(arr(obj("stageId","S1")),obj());
    }
    @Test public void moodAndDifficulty(){
        JSONObject p=Domain.defaultParams();String normal=Planning.loadRule(p);
        put(p,"difficulty","挑战");assertNotEquals(normal,Planning.loadRule(p));
        put(p,"emotion","疲惫");assertTrue(Planning.loadRule(p).contains("休息"));
    }
    @Test public void selectedPathIncluded(){
        assertTrue(ProcessTemplate.render(obj("path",obj("title","UNIQUE_TITLE")),"{{路径}}").contains("UNIQUE_TITLE"));
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsEquivalentActionSets(){
        JSONArray paths=arr();
        for(int i=0;i<3;i++)paths.put(obj("title","t"+i,"strategy","s"+i,"reason","why","tradeoff","cost",
            "success","done","fit","fit","fallback","fallback","barrier","barrier",
            "actions",arr(obj("action","a","evidence","a","barrier","ba","capability","起步","doneState","da"),obj("action","b","evidence","b","barrier","bb","capability","坚持","doneState","db"),obj("action","c","evidence","c","barrier","bc","capability","复盘","doneState","dc"))));
        Planning.paths(obj("paths",paths));
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsMissingActionMechanism(){
        JSONArray paths=arr();
        for(int i=0;i<3;i++)paths.put(obj("title","t"+i,"strategy","s"+i,"reason","why","tradeoff","cost",
            "success","done","fit","fit","fallback","fallback","barrier","barrier",
            "actions",arr(obj("action","a"+i,"evidence","a"),obj("action","b"+i,"evidence","b"),obj("action","c"+i,"evidence","c"))));
        Planning.paths(obj("paths",paths));
    }
}
