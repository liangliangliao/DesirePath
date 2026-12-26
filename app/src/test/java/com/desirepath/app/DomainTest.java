package com.desirepath.app;
import org.junit.Test;
import org.json.*;
import java.util.*;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;

public class DomainTest {
    JSONObject path(){
        JSONArray actions=arr(
            obj("action","确定阅读材料","evidence","书名","barrier","还没选定要读的书","capability","起步","doneState","已经写下书名"),
            obj("action","阅读第一节","evidence","摘要","barrier","容易只翻不读","capability","坚持","doneState","留下第一节摘要"),
            obj("action","复述核心观点","evidence","复述记录","barrier","读完却说不清","capability","复盘","doneState","完成复述记录"));
        JSONArray paths=arr(obj("title","持续阅读","reason","逐步推进","tradeoff","需要时间","success","完成阅读","actions",copy(actions)),obj("title","主题式阅读","reason","理解","tradeoff","重读","success","掌握主题","actions",copy(actions)),obj("title","伙伴式阅读","reason","外部反馈","tradeoff","协作","success","交流结果","actions",copy(actions)));
        return at(Domain.validatePaths(obj("paths",paths)),0);
    }
    JSONObject session(JSONObject root,boolean linked){
        JSONObject g=at(a(root,"goals"),0);JSONObject other=Domain.goal("记录学习成果","",5,Domain.defaultParams());a(root,"goals").put(other);
        JSONObject p=path();JSONObject session=Domain.session(g,p,Domain.defaultParams(),linked?arr(s(other,"id")):arr());
        JSONArray stages=arr(obj("title","准备","narrative","准备阶段","mechanism","准备"),obj("title","过程","narrative","过程阶段","mechanism","持续"),obj("title","收束","narrative","收束阶段","mechanism","反馈"));
        put(session,"process",Domain.validateProcess(obj("stages",stages),3));a(root,"sessions").put(session);
        JSONArray rows=arr();for(int i=1;i<=3;i++)rows.put(obj("stageId","S"+i,"actionId","A"+i,"reason","机制一致","instruction","现实行动 "+i,"evidence","完成记录","secondary",linked&&i==1?arr(obj("goalId",s(other,"id"),"action","共享行动","reason","有关","evidence","记录")):arr()));
        put(session,"mapping",Domain.validateMapping(obj("mapping",rows),session,0));put(session,"status","active");return session;
    }
    JSONObject mappedSession(JSONObject root,boolean linked){
        JSONObject session=session(root,linked);
        JSONArray actions=a(o(session,"path"),"actions"),stages=a(session,"process"),rows=arr();
        JSONObject other=a(root,"goals").length()>1?at(a(root,"goals"),1):null;
        for(int i=0;i<3;i++){
            JSONObject action=at(actions,i),stage=at(stages,i);
            put(stage,"mechanism",s(action,"capability")+s(action,"barrier")+s(action,"action"));
            put(stage,"narrative",s(stage,"narrative")+"："+s(action,"action")+"，克服"+s(action,"barrier"));
            rows.put(obj("id","G"+(i+1),"stageId",s(stage,"id"),"stageIds",arr(s(stage,"id")),"actionId",s(action,"id"),"actionIds",arr(s(action,"id")),
                "reason","阶段机制对应"+s(action,"capability")+"，克服"+s(action,"barrier")+"，达到"+s(action,"doneState")+"，执行"+s(action,"action"),
                "instruction",s(action,"action"),"evidence",s(action,"evidence"),
                "trigger","当阶段推进到必须克服"+s(action,"barrier")+"时开始"+s(action,"action"),
                "turn","场景转到训练"+s(action,"capability"),
                "record","完成后记录"+s(action,"doneState"),
                "adjust","遇到「"+s(action,"barrier")+"」时先降低起步负担，再继续"+s(action,"action"),
                "secondary",linked&&i==0&&other!=null?arr(obj("goalId",s(other,"id"),"action","共享行动","reason","有关","evidence","记录")):arr()));
        }
        put(session,"mapping",Planning.validate(obj("mapping",rows),session,0));
        return session;
    }
    @Test public void defaultsMatch(){JSONObject root=Domain.initial(),g=at(a(root,"goals"),0);assertEquals("阅读并真正读完一本书",s(g,"title"));assertEquals("JULIA",s(o(g,"params"),"role"));assertFalse(root.optBoolean("shareEnabled"));assertEquals(0,Domain.progress(g));}
    @Test public void threeToFivePaths(){assertEquals("A1",s(at(a(path(),"actions"),0),"id"));}
    @Test(expected=IllegalArgumentException.class) public void wrongPathCount(){Domain.validatePaths(obj("paths",arr()));}
    @Test public void duplicateMappingRejected(){JSONObject x=session(Domain.initial(),false);JSONArray rows=copy(a(x,"mapping"));put(at(rows,1),"actionId","A1");put(at(rows,1),"actionIds",arr("A1"));JSONArray repaired=Domain.validateMapping(obj("mapping",rows),x,0);assertEquals("A1",s(at(repaired,0),"actionId"));assertEquals("A2",s(at(repaired,1),"actionId"));assertEquals("A3",s(at(repaired,2),"actionId"));}
    @Test(expected=IllegalArgumentException.class) public void unrelatedGoalRejected(){JSONObject x=session(Domain.initial(),false);JSONArray rows=copy(a(x,"mapping"));put(at(rows,0),"secondary",arr(obj("goalId","unrelated","action","abc","evidence","record","reason","abc")));Domain.validateMapping(obj("mapping",rows),x,0);}
    @Test public void independentlyConfirmedGoals(){JSONObject root=Domain.initial(),x=session(root,true);JSONObject main=at(a(root,"goals"),0),other=at(a(root,"goals"),1);Domain.completeStage(root,x,"实际证据",Collections.emptySet());assertEquals(20,Domain.progress(main));assertEquals(0,Domain.progress(other));assertEquals(1,x.optInt("cursor"));}
    @Test public void sharedCompletionAndDedup(){JSONObject root=Domain.initial(),x=session(root,true),other=at(a(root,"goals"),1);Domain.completeStage(root,x,"证据",Collections.singleton(s(other,"id")));assertEquals(20,Domain.progress(other));Domain.addEvidence(other,s(x,"id"),"S1","重复","证据");assertEquals(1,a(other,"evidence").length());assertTrue(contains(a(root,"achievements"),"多目标协同"));}
    @Test public void noAutomaticGoalAchievement(){JSONObject root=Domain.initial(),x=session(root,false),g=at(a(root,"goals"),0);put(g,"target",1);Domain.completeStage(root,x,"证据",Collections.emptySet());assertEquals(99,Domain.progress(g));put(g,"achieved",true);assertEquals(100,Domain.progress(g));}
    @Test public void completedSession(){JSONObject root=Domain.initial(),x=session(root,false);for(int i=0;i<3;i++)Domain.completeStage(root,x,"实际证据 "+i,Collections.emptySet());assertEquals("completed",s(x,"status"));assertTrue(contains(a(root,"achievements"),"完整旅程"));}
    @Test(expected=IllegalArgumentException.class) public void noEvidenceNoProgress(){JSONObject root=Domain.initial();Domain.completeStage(root,session(root,false)," ",Collections.emptySet());}
    @Test public void dynamicDoesNotRewritePast(){JSONObject root=Domain.initial(),x=session(root,false);Domain.completeStage(root,x,"证据",Collections.emptySet());JSONArray rows=a(x,"mapping");JSONArray remainder=arr(copy(at(rows,1)),copy(at(rows,2)));put(at(remainder,0),"instruction","调整后的动作");JSONArray revised=Domain.validateMapping(obj("mapping",remainder),x,1);assertEquals(2,revised.length());assertEquals("现实行动 1",s(at(rows,0),"instruction"));}
}
