package com.desirepath.app;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;

public class PlanDraftTest {
    final GoalPlanTest f=new GoalPlanTest();
    final JSONObject goal=f.goal;
    final JSONObject start=PlanDraft.start(goal,obj("deadline","2年","budgetMinutes",120),"晚上学习",false,true);
    JSONObject outline(){return f.raw(f.group("准备",arr()),f.group("验收",arr()));}
    JSONObject first(){return f.task("确认课程","课程清单","准备");}
    JSONObject last(){return f.task("完成考核","合格记录","检验");}
    @Test public void invalidResultLeavesCheckpointAndExistingPlansUntouched(){
        JSONObject previous=f.plan(1);
        put(goal,"plan",previous);put(goal,"proposal",f.plan(2));
        JSONObject draft=PlanDraft.accept(start,outline());
        JSONObject first=PlanDraft.accept(draft,obj("actions",arr(first())));
        put(goal,PlanDraft.KEY,first);
        String saved=goal.toString();
        assertThrows(IllegalArgumentException.class,()->PlanDraft.accept(first,obj("actions",arr(last(),first()))));
        assertThrows(IllegalArgumentException.class,()->PlanDraft.accept(first,obj("actions",arr())));
        assertThrows(IllegalArgumentException.class,()->PlanDraft.accept(first,obj("milestoneIndex",1,"actions",arr(last()))));
        assertThrows(IllegalArgumentException.class,()->PlanDraft.finish(goal,first));
        assertEquals(saved,goal.toString());
        JSONObject finished=PlanDraft.accept(first,obj("actions",arr(last())));
        assertTrue(PlanDraft.complete(finished));
        assertEquals(1,PlanDraft.next(first));assertEquals(0,PlanDraft.next(draft));
        JSONObject plan=PlanDraft.finish(goal,finished);
        assertTrue(a(plan,"gaps").toString().contains("60 分钟"));
        assertEquals(saved,goal.toString());
        assertThrows(IllegalArgumentException.class,()->PlanDraft.prompt(f.root,goal,finished));
    }
    @Test public void validInlinePlanDoesNotNeedAdditionalCalls(){
        JSONObject full=f.raw(f.group("准备",arr(first())),f.group("验收",arr(last())));
        put(o(full,"plan"),"unknown","secret");
        put(at(a(o(full,"plan"),"milestones"),0),"scene","secret");
        JSONObject result=PlanDraft.accept(start,full);
        assertTrue(PlanDraft.complete(result));
        assertEquals(2,a(PlanDraft.finish(goal,result),"actions").length());
        assertFalse(result.toString().contains("secret"));
    }
    @Test public void validatesEntireOutlineBeforeAnyStage(){
        JSONObject outline=outline();
        at(a(o(outline,"plan"),"milestones"),1).remove("gate");
        assertThrows(IllegalArgumentException.class,()->PlanDraft.accept(start,outline));
        put(o(outline,"plan"),"weeklyMinutes",0);
        assertThrows(IllegalArgumentException.class,()->PlanDraft.accept(start,outline));
        assertFalse(start.has("outline"));
    }
    @Test public void goalChangeAndCrossGoalResumeAreBlocked(){
        JSONObject other=copy(goal);put(other,"id",id());
        assertFalse(PlanDraft.current(other,start));
        put(goal,"details","情况已变化");
        assertThrows(IllegalArgumentException.class,()->PlanDraft.prompt(f.root,goal,start));
        assertFalse(PlanDraft.current(goal,start));
    }
    @Test public void onlySendsChosenHistoryAndCurrentRealityContext(){
        put(o(goal,"params"),"scene","PRIVATE_SCENE");
        a(f.root,"sessions").put(obj("primary",s(goal,"id"),"cursor",1,"review",obj("effective","PRIVATE_HISTORY")));
        String prompt=PlanDraft.prompt(f.root,goal,start);
        assertFalse(prompt.contains("PRIVATE_"));
        assertTrue(prompt.contains("晚上学习"));
        JSONObject draft=PlanDraft.accept(start,outline());
        put(goal,"personal",false);
        String actions=PlanDraft.prompt(f.root,goal,draft);
        assertTrue(actions.contains("2年"));assertTrue(actions.contains("晚上学习"));
        assertTrue(actions.contains("doneState"));assertFalse(actions.contains("PRIVATE_"));
        assertFalse(actions.contains("difficultyName"));
        put(start,"history",true);
        assertTrue(PlanDraft.prompt(f.root,goal,start).contains("PRIVATE_HISTORY"));
    }
}
