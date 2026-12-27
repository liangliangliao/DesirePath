package com.desirepath.app;

import org.json.*;
import org.junit.Test;
import static com.desirepath.app.Jsons.*;
import static org.junit.Assert.*;

public class TraitsTest {
    final JSONObject root=Domain.initial(),g=at(a(root,"goals"),0);
    JSONObject journey(){
        JSONObject x=new DomainTest().mappedSession(root,false);
        put(x,"personalPlan",Traits.plan(root,g,o(x,"path"),""));
        return x;
    }
    JSONObject response(){
        return obj("actionId","A1","stageId","S1","quote","准备阶段","parallel","先选定再推进",
            "ifThen","如果迟疑就选手边的书","useStrength","与同伴约好发书名","check","留下书名");
    }
    @Test public void editableDefaultsAreIndependent(){
        assertEquals(6,Traits.enabled(root,Traits.RISK).length());
        assertEquals(6,Traits.enabled(root,Traits.ASSET).length());
        JSONArray list=Traits.all(root);
        JSONObject replacement=copy(at(list,0));
        put(replacement,"name","新名称");Traits.saveEntry(list,replacement);
        assertEquals(12,list.length());assertEquals("新名称",s(at(list,0),"name"));
        assertNotEquals("新名称",s(at(Traits.defaults(),0),"name"));
        put(root,"traits",arr());
        assertEquals(0,Traits.all(root).length());assertEquals("",Traits.pathContext(root,g));
        assertThrows(IllegalArgumentException.class,()->Traits.saveEntry(list,obj("name","empty")));
    }
    @Test public void customPinAndOptOut()throws Exception{
        JSONArray entries=Traits.all(root);
        JSONObject custom=Traits.entry("custom",Traits.ASSET,"倒计时","磨蹭","私人场景办法","设倒计时","晨跑，训练");
        Traits.saveEntry(entries,custom);put(root,"traits",entries);
        put(g,"focus",obj(Traits.RISK,"retry",Traits.ASSET,"custom"));
        JSONObject restored=new JSONObject(root.toString());
        JSONArray plan=Traits.plan(restored,g,new DomainTest().path(),"");
        assertEquals(3,plan.length());
        assertEquals("retry",s(o(at(plan,0),Traits.RISK),"id"));
        assertEquals("custom",s(o(at(plan,2),Traits.ASSET),"id"));
        String context=Traits.pathContext(root,g);
        assertTrue(context.contains("设倒计时"));assertFalse(context.contains("私人场景办法"));
        assertFalse(context.contains("在意别人的评价"));
        put(find(entries,"custom"),"enabled",false);
        assertFalse(Traits.pathContext(root,g).contains("设倒计时"));
        assertEquals("custom",s(o(at(plan,2),Traits.ASSET),"id"));
        put(g,"personal",false);
        assertEquals("",Traits.pathContext(root,g));
        assertEquals(0,Traits.plan(root,g,new DomainTest().path(),"").length());
    }
    @Test public void matchUsesSignalsNotStagePosition(){
        JSONObject act=obj("action","抵达面试地点","barrier","害怕别人的评价");
        assertEquals("audience",s(Traits.choose(root,g,act,Traits.RISK,""),"id"));
        put(act,"strengthName","用测试验证结果");
        assertEquals("test",s(Traits.choose(root,g,act,Traits.ASSET,""),"id"));
        put(act,"strengthName","虚构特点");
        assertNotEquals("虚构特点",s(Traits.choose(root,g,act,Traits.ASSET,""),"name"));
    }
    @Test public void plansTravelThroughPromptAndMapper(){
        JSONObject x=journey();
        assertTrue(ProcessTemplate.render(x,"{{目标}}").contains("个人预案"));
        String request=Planning.draft(x,arr(),0,"");
        assertTrue(request.contains("准备阶段"));assertTrue(request.contains("personalPlan"));
        assertTrue(request.contains("确定阅读材料"));
        JSONArray rows=copy(a(x,"mapping"));
        put(at(rows,0),"transfers",arr(response()));
        JSONArray mapped=Planning.validate(obj("mapping",rows),x,0);
        JSONObject link=at(a(at(mapped,0),"transfers"),0);
        assertFalse(link.optBoolean("local"));assertEquals("准备阶段",s(link,"quote"));
        assertTrue(at(a(at(mapped,1),"transfers"),0).optBoolean("local"));
    }
    @Test public void rejectInventedOrCrossStageQuotes(){
        JSONObject x=journey(),row=at(a(x,"mapping"),0);
        for(String key:new String[]{"stageId","actionId","quote","check"}){
            JSONObject fake=response();put(fake,key,"check".equals(key)?"":"S9");
            put(row,"transfers",arr(fake));Traits.bind(x,row);
            JSONObject t=at(a(row,"transfers"),0);
            assertTrue(t.optBoolean("local"));assertFalse(t.has("quote"));
            assertEquals("确定阅读材料",s(t,"action"));
        }
    }
    @Test public void respectsGroupedStagesAndActions(){
        JSONObject x=journey(),item=response();
        put(item,"stageId","S2");put(item,"quote","过程阶段");
        JSONObject row=obj("stageIds",arr("S1","S2"),"actionIds",arr("A1"),"transfers",arr(item));
        Traits.bind(x,row);
        assertEquals("S2",s(at(a(row,"transfers"),0),"stageId"));
        row=obj("stageIds",arr("S1"),"actionIds",arr("A1","A2"),"transfers",arr(response()));
        Traits.bind(x,row);assertEquals(2,a(row,"transfers").length());
        assertTrue(at(a(row,"transfers"),1).optBoolean("local"));
    }
    @Test public void trialsDoNotAdvanceOrLeakNotes()throws Exception{
        JSONObject x=journey(),row=at(a(x,"mapping"),0);
        Traits.bind(x,row);
        Traits.record(x,row,at(a(row,"transfers"),0),"没帮助","LOCAL_ONLY");
        assertEquals(0,x.optInt("cursor"));assertEquals(0,Domain.progress(g));assertEquals(0,a(x,"logs").length());
        JSONObject restored=new JSONObject(root.toString());Fusion.migrate(restored);
        assertEquals("LOCAL_ONLY",s(at(a(at(a(restored,"sessions"),0),"trials"),0),"note"));
        for(String text:new String[]{Ai.reviewPrompt(x,""),Planning.history(root,g).toString(),Planning.draft(x,arr(),0,"")}){
            assertTrue(text.contains("没帮助"));assertFalse(text.contains("LOCAL_ONLY"));
        }
        assertFalse(Planning.history(root,g).toString().contains("准备阶段"));
        put(g,"personal",false);assertEquals(0,Planning.history(root,g).length());
    }
    @Test public void snapshotsSurviveEditsAndRestore(){
        JSONObject x=journey(),row=at(a(x,"mapping"),0);
        Traits.bind(x,row);Archive.recordProcess(x,"generate");Archive.recordMapping(x,"map");
        String plan=a(x,"personalPlan").toString();
        put(x,"personalPlan",arr());put(row,"transfers",arr());
        Archive.restoreMapping(x,Archive.findMapping(x,"M1"));
        assertEquals(plan,a(x,"personalPlan").toString());
        assertEquals(1,a(at(a(x,"mapping"),0),"transfers").length());
        put(x,"personalPlan",arr());Archive.restoreProcess(x,Archive.findProcess(x,"P1"));
        assertEquals(plan,a(x,"personalPlan").toString());
    }
    @Test public void legacyJourneyDoesNotInventTrials(){
        JSONObject x=new DomainTest().mappedSession(root,false);
        Fusion.migrate(root);
        assertFalse(x.has("personalPlan"));assertFalse(x.has("trials"));
        assertFalse(Planning.draft(x,arr(),0,"").contains("personalPlan"));
        assertFalse(ProcessTemplate.render(x,"custom").contains("个人预案"));
    }
}
