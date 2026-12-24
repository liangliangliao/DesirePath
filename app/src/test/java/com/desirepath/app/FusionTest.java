package com.desirepath.app;

import org.junit.Test;
import org.json.*;
import java.util.*;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;

public class FusionTest {
    JSONObject action(String id,String text,String barrier,String capability,String done){
        return obj("id",id,"action",text,"evidence",done,"barrier",barrier,"capability",capability,"doneState",done);
    }
    JSONArray sampleActions(){
        return arr(
            action("A1","打开书并读第一页","还没开始阅读","起步","已经读完第一页"),
            action("A2","连续阅读二十分钟","容易中途放下","坚持","完成二十分钟阅读"),
            action("A3","写下三个要点","读完却没有留下理解","复盘","留下三条要点记录"));
    }
    JSONObject stage(String title,String narrative,String mechanism,String... actionIds){
        JSONArray ids=arr();for(String id:actionIds)ids.put(id);
        return obj("title",title,"narrative",narrative,"mechanism",mechanism,"actionIds",ids);
    }
    JSONObject row(String group,String stageId,String actionId,JSONObject action){
        return obj("id",group,"stageId",stageId,"stageIds",arr(stageId),"actionId",actionId,"actionIds",arr(actionId),
            "reason","阶段机制就是"+s(action,"capability")+"，要克服"+s(action,"barrier")+"，完成后达到"+s(action,"doneState"),
            "instruction",s(action,"action"),"evidence",s(action,"evidence"),
            "trigger","当阶段写到"+s(action,"barrier")+"被正面碰到的那一刻，开始做"+s(action,"action"),
            "turn","场景从回避转到必须亲手完成"+s(action,"capability"),
            "record","立刻写下"+s(action,"doneState"),
            "secondary",arr());
    }
    JSONObject sessionWith(JSONArray stages,JSONArray mapping){
        JSONObject path=obj("title","机制阅读","actions",sampleActions());
        JSONObject session=obj("primary","g1","links",arr(),"path",path,"process",stages,"mapping",mapping,"cursor",0,"logs",arr(),"status","active");
        return session;
    }
    @Test public void migrateFillsMissingMechanismsAndLegacyMapping(){
        JSONObject root=Domain.initial();
        JSONObject path=obj("title","旧路径","actions",arr(obj("id","A1","action","读书","evidence","笔记"),obj("id","A2","action","复述","evidence","口述"),obj("id","A3","action","检查","evidence","清单")));
        JSONObject session=obj("path",path,"process",arr(
            obj("id","S1","title","准备","narrative","准备阶段","mechanism","准备"),
            obj("id","S2","title","过程","narrative","过程阶段","mechanism","持续"),
            obj("id","S3","title","收束","narrative","收束阶段","mechanism","反馈")),
            "mapping",arr(
                obj("stageId","S1","actionId","A1","reason","对应","instruction","读书","evidence","笔记","secondary",arr()),
                obj("stageId","S2","actionId","A2","reason","对应","instruction","复述","evidence","口述","secondary",arr()),
                obj("stageId","S3","actionId","A3","reason","对应","instruction","检查","evidence","清单","secondary",arr())),
            "cursor",1,"logs",arr(obj("stageId","S1","actionId","A1","instruction","读书","note","ok","secondary",arr())));
        a(root,"sessions").put(session);
        put(root,"schema",1);
        Fusion.migrate(root);
        assertEquals(Fusion.SCHEMA,root.optInt("schema"));
        JSONObject migrated=at(a(root,"sessions"),0);
        assertFalse(s(at(a(o(migrated,"path"),"actions"),0),"barrier").isEmpty());
        assertEquals("A1",a(at(a(migrated,"process"),0),"actionIds").optString(0));
        JSONObject mapped=at(a(migrated,"mapping"),0);
        assertEquals("S1",a(mapped,"stageIds").optString(0));
        assertFalse(s(mapped,"trigger").isEmpty());
        assertFalse(s(mapped,"record").isEmpty());
        assertEquals(1,migrated.optInt("cursor"));
        assertEquals("A1",a(at(a(migrated,"logs"),0),"actionIds").optString(0));
    }
    @Test public void spanningAndPairedStagesBecomeGroups(){
        JSONArray stages=Domain.validateProcess(obj("stages",arr(
            stage("尚未打开","还没开始阅读，需要先起步打开书","起步克服还没开始阅读","A1"),
            stage("第一页之后","已经读完第一页，起步完成","起步完成并读完第一页","A1"),
            stage("两件小事","连续阅读二十分钟并写下三个要点，坚持与复盘一起完成","坚持二十分钟阅读并复盘三个要点","A2","A3"))),sampleActions());
        JSONArray beats=Fusion.beatsFromStages(stages,sampleActions());
        assertEquals(2,beats.length());
        assertEquals(2,a(at(beats,0),"stageIds").length());
        assertEquals("A1",a(at(beats,0),"actionIds").optString(0));
        assertEquals(2,a(at(beats,1),"actionIds").length());
        assertEquals("A2",a(at(beats,1),"actionIds").optString(0));
        assertEquals("A3",a(at(beats,1),"actionIds").optString(1));
    }
    @Test public void mappingFollowsMechanismGroups(){
        JSONArray stages=Domain.validateProcess(obj("stages",arr(
            stage("尚未打开","还没开始阅读，需要先起步打开书","起步克服还没开始阅读","A1"),
            stage("第一页之后","已经读完第一页，起步完成","起步完成并读完第一页","A1"),
            stage("两件小事","连续阅读二十分钟并写下三个要点，坚持与复盘一起完成","坚持二十分钟阅读并复盘三个要点","A2","A3"))),sampleActions());
        JSONObject session=sessionWith(stages,arr());
        JSONObject first=row("G1","S1","A1",at(sampleActions(),0));
        put(first,"stageIds",arr("S1","S2"));
        JSONObject second=row("G2","S3","A2",at(sampleActions(),1));
        put(second,"actionIds",arr("A2","A3"));
        put(second,"reason",s(second,"reason")+"，同时训练"+s(at(sampleActions(),2),"capability")+"并克服"+s(at(sampleActions(),2),"barrier")+"，达到"+s(at(sampleActions(),2),"doneState"));
        put(second,"instruction",s(at(sampleActions(),1),"action")+"，然后"+s(at(sampleActions(),2),"action"));
        JSONArray mapped=Planning.validate(obj("mapping",arr(first,second)),session,0);
        assertEquals(2,mapped.length());
        put(session,"mapping",mapped);
        JSONObject root=Domain.initial();
        JSONObject goal=at(a(root,"goals"),0);put(session,"primary",s(goal,"id"));
        a(root,"sessions").put(session);
        Domain.completeStage(root,session,"完成起步并读完第一页",Collections.emptySet());
        assertEquals(1,session.optInt("cursor"));
        assertEquals(1,a(goal,"evidence").length());
        Domain.completeStage(root,session,"完成二十分钟并写下要点",Collections.emptySet());
        assertEquals("completed",s(session,"status"));
        assertEquals(3,a(goal,"evidence").length());
    }
    @Test public void superficialLinkRejected(){
        JSONArray stages=Domain.validateProcess(obj("stages",arr(
            stage("打开","还没开始阅读，先起步","起步还没开始阅读","A1"),
            stage("坚持","连续阅读二十分钟","坚持二十分钟","A2"),
            stage("复盘","写下三个要点","复盘三个要点","A3"))),sampleActions());
        JSONObject session=sessionWith(stages,arr());
        JSONArray rows=arr();
        for(int i=0;i<3;i++)rows.put(row("G"+(i+1),"S"+(i+1),"A"+(i+1),at(sampleActions(),i)));
        put(at(rows,0),"reason","这一阶段很适合做一件现实中的事");
        put(at(rows,0),"trigger","阶段进行到某个时刻");
        put(at(rows,0),"turn","气氛变化");
        put(at(rows,0),"instruction","去做点什么");
        put(at(rows,0),"record","记下来");
        put(at(rows,0),"evidence","有记录");
        try{Planning.validate(obj("mapping",rows),session,0);fail();}
        catch(IllegalArgumentException expected){assertTrue(expected.getMessage().contains("表面")||expected.getMessage().contains("空泛")||expected.getMessage().contains("机制"));}
    }
    @Test public void swappedReasonRejected() throws Exception{
        JSONArray stages=Domain.validateProcess(obj("stages",arr(
            stage("打开","还没开始阅读，先起步","起步还没开始阅读","A1"),
            stage("坚持","连续阅读二十分钟","坚持二十分钟","A2"),
            stage("复盘","写下三个要点","复盘三个要点","A3"))),sampleActions());
        JSONObject session=sessionWith(stages,arr());
        JSONArray rows=arr();
        for(int i=0;i<3;i++)rows.put(row("G"+(i+1),"S"+(i+1),"A"+(i+1),at(sampleActions(),i)));
        JSONObject stolen=row("G1","S1","A1",at(sampleActions(),1));
        put(stolen,"actionId","A1");put(stolen,"actionIds",arr("A1"));
        rows.put(0,stolen);
        try{Planning.validate(obj("mapping",rows),session,0);fail();}
        catch(IllegalArgumentException expected){assertTrue(expected.getMessage().length()>0);}
    }
    @Test(expected=IllegalArgumentException.class) public void stageMustNameActions(){
        Domain.validateProcess(obj("stages",arr(
            obj("title","打开","narrative","阅读","mechanism","起步","actionIds",arr("A9")),
            stage("坚持","连续阅读二十分钟","坚持二十分钟","A2"),
            stage("复盘","写下三个要点","复盘三个要点","A3"))),sampleActions());
    }
    @Test public void processPromptIncludesMechanisms(){
        JSONObject session=obj("goalTitle","阅读","params",Domain.defaultParams(),"path",obj("title","机制阅读","actions",sampleActions()));
        String prompt=ProcessTemplate.render(session,ProcessTemplate.DEFAULT);
        assertTrue(prompt.contains("还没开始阅读"));
        assertTrue(prompt.contains("起步"));
        assertTrue(prompt.contains("actionIds"));
        assertTrue(prompt.contains("跨越两个连续阶段"));
    }
    @Test public void auditAsksCounterfactual(){
        JSONArray stages=Domain.validateProcess(obj("stages",arr(
            stage("打开","还没开始阅读，先起步","起步还没开始阅读","A1"),
            stage("坚持","连续阅读二十分钟","坚持二十分钟","A2"),
            stage("复盘","写下三个要点","复盘三个要点","A3"))),sampleActions());
        JSONObject session=sessionWith(stages,arr());
        JSONArray rows=arr();
        for(int i=0;i<3;i++)rows.put(row("G"+(i+1),"S"+(i+1),"A"+(i+1),at(sampleActions(),i)));
        String audit=Planning.audit(session,arr(),0,"",rows);
        assertTrue(audit.contains("反事实"));
        assertTrue(audit.contains("otherActions"));
        assertTrue(audit.contains("trigger"));
    }
}
