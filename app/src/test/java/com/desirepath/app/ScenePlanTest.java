package com.desirepath.app;

import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;

public class ScenePlanTest {
    final GoalPlanTest samples=new GoalPlanTest();
    JSONObject journey(int n){
        JSONObject p=samples.plan(n);put(samples.goal,"plan",p);
        JSONObject x=Domain.session(samples.goal,p,Domain.defaultParams(),arr());
        a(samples.root,"sessions").put(x);return x;
    }
    JSONObject stage(JSONObject act){
        return obj("actionId",s(act,"id"),"title","转折","lead","我们走到桌边，对照清单。",
            "cue","她问我：“现在一起"+s(act,"action")+"，好吗？”","effect","我展开"+s(act,"evidence")+"，她会意地点头。",
            "mechanism","这里需要"+s(act,"capability")+"，逐项确认才能继续。","adjust","卡住时先核对第一项","analogy",obj("sharedTrait","配合确认","breakthrough","逐项核对"));
    }
    JSONObject batch(JSONObject x){
        JSONArray ids=ScenePlan.pending(x),rows=arr();
        for(int i=ids.length()-1;i>=0;i--)rows.put(stage(find(ScenePlan.actions(x),ids.optString(i))));
        return obj("stages",rows);
    }
    void generate(JSONObject x){
        JSONArray stages=arr();
        for(int attempt=0;attempt<8&&stages.length()==0;attempt++)stages=ScenePlan.accept(x,batch(x),"xai");
        assertEquals(ScenePlan.actions(x).length(),stages.length());
        put(x,"process",stages);x.remove("sceneDraft");put(x,"mapping",ScenePlan.primaryMapping(x));put(x,"status","active");
    }
    @Test public void outOfOrderAndMissingStaysPendingAcrossRestart()throws Exception{
        JSONObject x=journey(7),first=batch(x);
        JSONArray rows=a(first,"stages");rows.remove(2);
        put(at(rows,0),"actionId","A1");
        assertEquals(0,ScenePlan.accept(x,first,"xai").length());
        assertEquals(2,ScenePlan.accepted(x)); // A2, A4 only
        JSONObject restored=new JSONObject(x.toString());Fusion.migrateSession(restored);
        assertEquals("[\"A1\",\"A3\",\"A5\",\"A6\",\"A7\"]",ScenePlan.pending(restored).toString());
        assertThrows(IllegalArgumentException.class,()->ScenePlan.accept(restored,batch(restored),"azure"));
        String prompt=ProcessTemplate.render(restored,"自定义 {{目标}}",true);
        assertTrue(prompt.contains("自定义"));assertTrue(prompt.contains("同一编号出现多次"));
        assertTrue(prompt.contains("web_search"));assertTrue(prompt.contains("previousEnding"));
        JSONArray completed=ScenePlan.accept(restored,batch(restored),"xai");
        assertEquals(7,completed.length());assertEquals("A7",s(at(completed,6),"actionId"));
        ScenePlan.verify(restored,completed);
    }
    @Test public void doesNotCreditMetadataOrAnotherActionsEvidence(){
        JSONObject x=journey(3);JSONObject wrong=batch(x);
        JSONArray rows=a(wrong,"stages");
        put(at(rows,0),"cue","只在说明栏提及");put(at(rows,0),"mechanism","核对科目2 查漏");
        put(at(rows,1),"effect","展示核对表0。");put(at(rows,2),"lead","毫无关联的开头");
        assertEquals(0,ScenePlan.accept(x,wrong,"azure").length());
        assertEquals(0,ScenePlan.accepted(x));assertEquals(3,o(o(x,"sceneDraft"),"errors").length());
        assertEquals(0,a(x,"process").length());assertEquals(0,a(x,"mapping").length());
    }
    @Test public void phaseFollowsIntentAndNeverRewinds(){
        JSONObject x=journey(6);JSONArray all=ScenePlan.actions(x);
        String[] roles={"准备","初试","练习","纠错","检验","交付"};
        for(int i=0;i<all.length();i++)put(at(all,i),"moment",roles[i]);
        int[] early=ScenePlan.phases(all);assertEquals(3,early[3]);
        put(at(all,2),"moment","检验");put(at(all,3),"moment","检验");
        int[] changed=ScenePlan.phases(all);assertTrue(changed[2]>early[2]);
        put(at(all,3),"moment","初试");
        int[] adjusted=ScenePlan.phases(all);
        for(int i=1;i<all.length();i++)assertTrue(adjusted[i]>=adjusted[i-1]);
        assertTrue(ScenePlan.prompt(x,false).contains("第一次尝试"));
    }
    @Test public void longPlanMapsAllActionsAndKeepsSource(){
        JSONObject x=journey(26);generate(x);JSONArray actions=ScenePlan.actions(x);
        assertEquals(26,a(x,"mapping").length());
        for(int i=0;i<26;i++){
            JSONObject act=at(actions,i),st=at(a(x,"process"),i),row=at(a(x,"mapping"),i);
            assertTrue(s(st,"narrative").contains(s(act,"action")));assertTrue(s(st,"effect").contains(s(act,"evidence")));
            assertTrue(s(row,"trigger").contains(s(st,"cue")));assertTrue(s(row,"instruction").contains(s(act,"how")));
            assertEquals(s(act,"id"),s(row,"actionId"));assertEquals(s(st,"id"),s(row,"stageId"));
        }
        put(at(a(x,"process"),4),"narrative","篡改后的内容");
        assertThrows(IllegalArgumentException.class,()->ScenePlan.primaryMapping(x));
    }
    @Test public void noCreditForGenerationOrUnverifiedGate()throws Exception{
        JSONObject x=journey(2);generate(x);JSONObject root=samples.root,g=samples.goal;
        assertEquals(0,Domain.progress(g));
        Domain.completeStage(root,x,"第一份实物",Collections.emptySet());
        assertEquals(50,Domain.progress(g));
        assertThrows(IllegalArgumentException.class,()->Domain.completeStage(root,x,"第二份实物",Collections.emptySet()));
        assertEquals(1,x.optInt("cursor"));assertEquals(1,a(g,"evidence").length());
        Domain.completeStage(root,x,"第二份实物",Collections.emptySet(),true);
        assertEquals(99,Domain.progress(g));assertEquals("completed",s(x,"status"));
        assertTrue(at(a(x,"logs"),1).optBoolean("gatePassed"));
        assertFalse(Ai.reviewPrompt(x,"").contains("她问我"));
        JSONObject again=copy(x);put(again,"id",id());put(again,"cursor",0);put(again,"status","active");
        Domain.completeStage(root,again,"重复行动",Collections.emptySet());
        assertEquals(2,GoalPlan.done(g,o(g,"plan")).size());
        put(g,"plan",samples.plan(4));assertEquals(0,Domain.progress(g));
        put(g,"achieved",true);assertEquals(100,Domain.progress(g));
    }
    @Test public void aSwappedRevisionCannotSilentlyOverwriteMapping(){
        JSONObject x=journey(2);generate(x);JSONArray rows=copy(a(x,"mapping"));
        put(at(rows,0),"actionIds",arr("A2"));
        assertThrows(IllegalArgumentException.class,()->Planning.validate(obj("mapping",rows),x,0));
        assertEquals("A1",s(at(a(x,"mapping"),0),"actionId"));
    }
    @Test public void historyAndPersonalTrialsUseTheSameCue()throws Exception{
        JSONObject x=journey(2);
        put(samples.goal,"focus",obj("difficulty","start","strength","test"));
        put(x,"personalPlan",Traits.plan(samples.root,samples.goal,o(x,"path"),""));
        generate(x);Archive.recordProcess(x,"generate");Archive.recordMapping(x,"map");
        JSONObject loaded=new JSONObject(x.toString());Fusion.migrateSession(loaded);
        Archive.restoreMapping(loaded,Archive.findMapping(loaded,"M1"));
        JSONObject row=at(a(loaded,"mapping"),0);
        assertEquals(s(at(a(loaded,"process"),0),"cue"),s(at(a(row,"transfers"),0),"quote"));
        ScenePlan.verify(loaded,a(loaded,"process"));
    }
    @Test public void individualRewriteIsBoundedAndVersioned(){
        JSONObject x=journey(3);generate(x);put(x,"status","ready");
        put(at(a(x,"mapping"),2),"auditBasis","保留其他行动的复核");
        Archive.recordProcess(x,"generate");Archive.recordMapping(x,"map");
        JSONObject next=ScenePlan.rewriteDraft(x,"A2",ScenePlan.PLACEMENT[3],"找漏项");
        assertEquals(1,ScenePlan.pending(next).length());
        String prompt=ScenePlan.prompt(next,true);
        assertTrue(prompt.contains("找漏项"));assertTrue(prompt.contains("nextOpening"));assertTrue(prompt.contains("previousEnding"));
        JSONObject result=batch(next);put(at(a(result,"stages"),0),"lead","我们对照清单，发现了遗漏。");
        ScenePlan.finishRewrite(next,result,"xai");
        assertEquals("M2",s(next,"mappingId"));assertEquals("P2",s(next,"processId"));
        assertEquals("保留其他行动的复核",s(at(a(next,"mapping"),2),"auditBasis"));
        assertEquals(ScenePlan.PLACEMENT[3],s(at(a(next,"process"),1),"placement"));
        assertNotEquals(s(at(a(x,"process"),1),"lead"),s(at(a(next,"process"),1),"lead"));
        Archive.restoreMapping(next,Archive.findMapping(next,"M1"));
        assertEquals(s(at(a(x,"process"),1),"lead"),s(at(a(next,"process"),1),"lead"));
    }
    @Test public void oldPathsCanUseStrictGenerationWithoutEditingOldHistory(){
        JSONObject x=new DomainTest().mappedSession(samples.root,false);
        Archive.recordProcess(x,"generate");String old=a(x,"processHistory").toString();
        assertTrue(ProcessTemplate.render(x,"原模板",false,true).contains("只返回本批指定"));
        generate(x);assertTrue(ScenePlan.enabled(x));assertEquals(old,a(x,"processHistory").toString());
    }
}
