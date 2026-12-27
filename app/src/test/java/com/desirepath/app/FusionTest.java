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
        return phased(title,narrative,mechanism,"持续推进",actionIds);
    }
    JSONObject phased(String title,String narrative,String mechanism,String phase,String... actionIds){
        JSONArray ids=arr();for(String id:actionIds)ids.put(id);
        JSONObject stage=obj("title",title,"narrative","我把她拉近，呼吸和触碰都还停在这一段场面里，她主动回应，声音和身体都没有离开当下。"+narrative,"mechanism",mechanism,"actionIds",ids,"phase",phase);
        if("阻力出现".equals(phase)||"进入与适应".equals(phase)||"接近高潮".equals(phase))
            put(stage,"resistance","过程中出现紧绷或节奏不对，对应"+mechanism);
        return stage;
    }
    JSONObject row(String group,String stageId,String actionId,JSONObject action){
        return obj("id",group,"stageId",stageId,"stageIds",arr(stageId),"actionId",actionId,"actionIds",arr(actionId),
            "reason","阶段机制就是"+s(action,"capability")+"，要克服"+s(action,"barrier")+"，完成后达到"+s(action,"doneState"),
            "instruction",s(action,"action"),"evidence",s(action,"evidence"),
            "trigger","当阶段写到"+s(action,"barrier")+"被正面碰到的那一刻，开始做"+s(action,"action"),
            "turn","场景从回避转到必须亲手完成"+s(action,"capability"),
            "record","立刻写下"+s(action,"doneState"),
            "adjust","若出现与「"+s(action,"barrier")+"」相同的紧绷或节奏不对，先把行动拆回可开始的一步再继续"+s(action,"action"),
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
        assertEquals("前戏",s(at(a(migrated,"process"),0),"phase"));
        assertEquals("准备与起步",s(at(a(migrated,"process"),0),"goalPhase"));
        assertEquals("余韵",s(at(a(migrated,"process"),2),"phase"));
        assertFalse(s(at(a(migrated,"mapping"),0),"adjust").isEmpty());
    }
    @Test public void schema2JourneysGainProgressionFields(){
        JSONObject root=Domain.initial();
        JSONObject path=obj("title","机制阅读","actions",sampleActions());
        JSONArray stages=arr(
            obj("id","S1","title","打开","narrative","还没开始阅读","mechanism","起步还没开始阅读","actionIds",arr("A1")),
            obj("id","S2","title","坚持","narrative","连续阅读二十分钟","mechanism","坚持二十分钟","actionIds",arr("A2")),
            obj("id","S3","title","复盘","narrative","写下三个要点","mechanism","复盘三个要点","actionIds",arr("A3")));
        JSONObject session=obj("path",path,"process",stages,"mapping",arr(
            obj("id","G1","stageId","S1","actionId","A1","reason","起步","instruction","打开书并读第一页","evidence","已经读完第一页","trigger","开始时","turn","转入行动","record","记下第一页","secondary",arr()),
            obj("id","G2","stageId","S2","actionId","A2","reason","坚持","instruction","连续阅读二十分钟","evidence","完成二十分钟阅读","trigger","继续时","turn","稳住","record","记下时长","secondary",arr()),
            obj("id","G3","stageId","S3","actionId","A3","reason","复盘","instruction","写下三个要点","evidence","留下三条要点记录","trigger","收束时","turn","回顾","record","记下要点","secondary",arr())),
            "cursor",0,"logs",arr());
        a(root,"sessions").put(session);
        put(root,"schema",2);
        Fusion.migrate(root);
        assertEquals(Fusion.SCHEMA,root.optInt("schema"));
        JSONObject migrated=at(a(root,"sessions"),0);
        assertTrue(a(migrated,"processHistory").length()>0);
        assertTrue(a(migrated,"mappingHistory").length()>0);
        assertEquals("前戏",s(at(a(migrated,"process"),0),"phase"));
        assertEquals("阻力出现",s(at(a(migrated,"process"),1),"phase"));
        assertFalse(s(at(a(migrated,"process"),1),"resistance").isEmpty());
        assertFalse(s(at(a(migrated,"mapping"),1),"adjust").isEmpty());
        assertEquals(0,migrated.optInt("cursor"));
    }
    @Test(expected=IllegalArgumentException.class) public void phaseCannotGoBackwards(){
        Domain.validateProcess(obj("stages",arr(
            phased("打开","还没开始阅读，先起步","起步还没开始阅读","前戏","A1"),
            phased("复盘","写下三个要点","复盘三个要点","余韵","A2"),
            phased("坚持","连续阅读二十分钟","坚持二十分钟","持续推进","A3"))),sampleActions());
    }
    @Test public void resistanceMustBindToRealBarrier(){
        JSONArray stages=Domain.validateProcess(obj("stages",arr(
            phased("打开","还没开始阅读，先起步","起步还没开始阅读","前戏","A1"),
            phased("坚持","连续阅读二十分钟","坚持二十分钟","阻力出现","A2"),
            phased("复盘","写下三个要点","复盘三个要点","余韵","A3"))),sampleActions());
        JSONObject session=sessionWith(stages,arr());
        JSONArray rows=arr();
        for(int i=0;i<3;i++)rows.put(row("G"+(i+1),"S"+(i+1),"A"+(i+1),at(sampleActions(),i)));
        put(at(rows,1),"adjust","先深呼吸一下就好");
        try{Planning.validate(obj("mapping",rows),session,0);fail();}
        catch(IllegalArgumentException expected){assertTrue(expected.getMessage().contains("调整")||expected.getMessage().contains("阻力")||expected.getMessage().contains("机制"));}
    }
    @Test public void spanningAndPairedStagesBecomeGroups(){
        JSONArray stages=Domain.validateProcess(obj("stages",arr(
            phased("尚未打开","还没开始阅读，需要先起步打开书","起步克服还没开始阅读","前戏","A1"),
            phased("第一页之后","已经读完第一页，起步完成","起步完成并读完第一页","进入与适应","A1"),
            phased("两件小事","连续阅读二十分钟并写下三个要点，坚持与复盘一起完成","坚持二十分钟阅读并复盘三个要点","余韵","A2","A3"))),sampleActions());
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
            phased("尚未打开","还没开始阅读，需要先起步打开书","起步克服还没开始阅读","前戏","A1"),
            phased("第一页之后","已经读完第一页，起步完成","起步完成并读完第一页","进入与适应","A1"),
            phased("两件小事","连续阅读二十分钟并写下三个要点，坚持与复盘一起完成","坚持二十分钟阅读并复盘三个要点","余韵","A2","A3"))),sampleActions());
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
            phased("打开","还没开始阅读，先起步","起步还没开始阅读","前戏","A1"),
            phased("坚持","连续阅读二十分钟","坚持二十分钟","阻力出现","A2"),
            phased("复盘","写下三个要点","复盘三个要点","余韵","A3"))),sampleActions());
        JSONObject session=sessionWith(stages,arr());
        JSONArray rows=arr();
        for(int i=0;i<3;i++)rows.put(row("G"+(i+1),"S"+(i+1),"A"+(i+1),at(sampleActions(),i)));
        put(at(rows,0),"reason","这一阶段很适合做一件现实中的事");
        put(at(rows,0),"trigger","阶段进行到某个时刻");
        put(at(rows,0),"turn","气氛变化");
        put(at(rows,0),"instruction","去做点什么");
        put(at(rows,0),"record","记下来");
        put(at(rows,0),"evidence","有记录");
        put(at(rows,0),"adjust","遇到困难就先停一下");
        try{Planning.validate(obj("mapping",rows),session,0);fail();}
        catch(IllegalArgumentException expected){assertTrue(expected.getMessage().contains("表面")||expected.getMessage().contains("空泛")||expected.getMessage().contains("机制"));}
    }
    @Test public void swappedReasonRejected() throws Exception{
        JSONArray stages=Domain.validateProcess(obj("stages",arr(
            phased("打开","还没开始阅读，先起步","起步还没开始阅读","前戏","A1"),
            phased("坚持","连续阅读二十分钟","坚持二十分钟","阻力出现","A2"),
            phased("复盘","写下三个要点","复盘三个要点","余韵","A3"))),sampleActions());
        JSONObject session=sessionWith(stages,arr());
        JSONArray rows=arr();
        for(int i=0;i<3;i++)rows.put(row("G"+(i+1),"S"+(i+1),"A"+(i+1),at(sampleActions(),i)));
        JSONObject stolen=row("G1","S1","A1",at(sampleActions(),1));
        put(stolen,"actionId","A1");put(stolen,"actionIds",arr("A1"));
        rows.put(0,stolen);
        try{Planning.validate(obj("mapping",rows),session,0);fail();}
        catch(IllegalArgumentException expected){assertTrue(expected.getMessage().length()>0);}
    }
    @Test public void unknownActionIdsAreReboundInPathOrder(){
        JSONArray stages=Domain.validateProcess(obj("stages",arr(
            phased("打开","还没开始阅读，先起步","起步还没开始阅读","前戏","A9"),
            phased("坚持","连续阅读二十分钟","坚持二十分钟","阻力出现","A2"),
            phased("复盘","写下三个要点","复盘三个要点","余韵","A3"))),sampleActions());
        assertEquals("A1",a(at(stages,0),"actionIds").optString(0));
        assertEquals("A2",a(at(stages,1),"actionIds").optString(0));
        assertEquals("A3",a(at(stages,2),"actionIds").optString(0));
    }
    @Test public void skippedAndReversedActionLinksAreRepaired(){
        JSONArray skipped=Domain.validateProcess(obj("stages",arr(
            phased("打开","还没开始阅读，先起步","起步还没开始阅读","前戏","A2"),
            phased("坚持","连续阅读二十分钟","坚持二十分钟","阻力出现","A3"),
            phased("复盘","写下三个要点","复盘三个要点","余韵","A1"))),sampleActions());
        assertEquals("A1",a(at(skipped,0),"actionIds").optString(0));
        assertEquals("A3",a(at(skipped,2),"actionIds").optString(0));
        JSONArray reversed=Domain.validateProcess(obj("stages",arr(
            phased("打开","还没开始阅读，先起步","起步还没开始阅读","前戏","A1"),
            phased("两件小事","连续阅读并复盘","坚持二十分钟并复盘三个要点","余韵","A3","A2"))),sampleActions());
        assertEquals("A1",a(at(reversed,0),"actionIds").optString(0));
        assertEquals("A2",a(at(reversed,1),"actionIds").optString(0));
        assertEquals("A3",a(at(reversed,1),"actionIds").optString(1));
        JSONArray overflow=Domain.validateProcess(obj("stages",arr(
            phased("前两步","还没开始阅读并坚持","起步还没开始阅读并坚持二十分钟","前戏","A1","A2"),
            phased("收束","写下三个要点","复盘三个要点","余韵","A2","A3"))),sampleActions());
        assertEquals(1,a(at(overflow,1),"actionIds").length());
        assertEquals("A3",a(at(overflow,1),"actionIds").optString(0));
    }
    @Test public void repairPrefersOverlapOverPositionalPairing(){
        JSONArray stages=Domain.validateProcess(obj("stages",arr(
            phased("打开","还没开始阅读，先起步读第一页","起步还没开始阅读","前戏","A3"),
            phased("收束","连续阅读二十分钟并写下三个要点","坚持二十分钟并复盘三个要点","余韵","A1","A2"))),sampleActions());
        assertEquals(1,a(at(stages,0),"actionIds").length());
        assertEquals("A1",a(at(stages,0),"actionIds").optString(0));
        assertEquals("A2",a(at(stages,1),"actionIds").optString(0));
        assertEquals("A3",a(at(stages,1),"actionIds").optString(1));
    }
    @Test public void missingCueIsAcceptedAndCopiedToMapping(){
        JSONObject withCue=phased("打开","还没开始阅读，先起步","起步还没开始阅读","前戏","A1");
        put(withCue,"cue","先看着我");
        JSONArray stages=Domain.validateProcess(obj("stages",arr(
            withCue,
            phased("坚持","连续阅读二十分钟","坚持二十分钟","阻力出现","A2"),
            phased("复盘","写下三个要点","复盘三个要点","余韵","A3"))),sampleActions());
        assertEquals("先看着我",s(at(stages,0),"cue"));
        assertEquals("",s(at(stages,1),"cue"));
        JSONObject session=sessionWith(stages,arr());
        JSONArray rows=arr();
        for(int i=0;i<3;i++)rows.put(row("G"+(i+1),"S"+(i+1),"A"+(i+1),at(sampleActions(),i)));
        JSONArray mapped=Planning.validate(obj("mapping",rows),session,0);
        assertEquals("先看着我",s(at(mapped,0),"cue"));
        assertTrue(Ai.mappingPrompt(session,arr(),0,"").contains("场景暗号"));
        assertTrue(Ai.mappingPrompt(session,arr(),0,"").contains("从整段旅程把握联系"));
        assertTrue(Ai.mappingPrompt(session,arr(),0,"").contains("已定机制分组"));
    }
    JSONObject analogy(String trait,String setback,String breakthrough){
        return obj("sharedTrait",trait,"effort","现实起步对应慢慢进入","setback",setback,"breakthrough",breakthrough,"payoff","读完第一页对应身体松开");
    }
    @Test public void analogyIsOptionalAndKeptWhenPresent(){
        JSONObject withAnalogy=phased("打开","还没开始阅读，先起步","起步还没开始阅读","前戏","A1");
        put(withAnalogy,"analogy",obj("sharedTrait","还没开始时的生疏","effort","","setback","还没开始阅读，节奏发涩","breakthrough","先停下来重新适应再继续起步","payoff",""));
        JSONArray stages=Domain.validateProcess(obj("stages",arr(
            withAnalogy,
            phased("坚持","连续阅读二十分钟","坚持二十分钟","阻力出现","A2"),
            phased("复盘","写下三个要点","复盘三个要点","余韵","A3"))),sampleActions());
        JSONObject kept=o(at(stages,0),"analogy");
        assertEquals("还没开始时的生疏",s(kept,"sharedTrait"));
        assertEquals("还没开始阅读，节奏发涩",s(kept,"setback"));
        assertFalse(kept.has("effort"));
        assertFalse(at(stages,1).has("analogy"));
        JSONObject session=sessionWith(stages,arr());
        JSONArray rows=arr();
        for(int i=0;i<3;i++)rows.put(row("G"+(i+1),"S"+(i+1),"A"+(i+1),at(sampleActions(),i)));
        JSONArray mapped=Planning.validate(obj("mapping",rows),session,0);
        assertEquals("还没开始时的生疏",s(o(at(mapped,0),"analogy"),"sharedTrait"));
        String prompt=Ai.mappingPrompt(session,arr(),0,"");
        assertTrue(prompt.contains("sharedTrait"));
        assertTrue(prompt.contains("还没开始时的生疏"));
        assertTrue(prompt.contains("setback 如何转到 breakthrough"));
    }
    @Test public void analogyHelpsRepairActionLinks(){
        JSONObject first=phased("场面甲","场面还停在进入之前","场面推进","前戏","A3");
        put(first,"analogy",analogy("还没开始阅读所以要先起步","还没开始阅读","先打开书并读第一页"));
        JSONObject second=phased("场面乙","场面继续往前","场面推进","余韵","A1","A2");
        put(second,"analogy",obj("sharedTrait","坚持二十分钟并写下三个要点","effort","连续阅读二十分钟","setback","容易中途放下","breakthrough","读完却没有留下理解时先写下要点","payoff","完成二十分钟阅读并留下三条要点记录"));
        JSONArray stages=Domain.validateProcess(obj("stages",arr(first,second)),sampleActions());
        assertEquals("A1",a(at(stages,0),"actionIds").optString(0));
        assertEquals("A2",a(at(stages,1),"actionIds").optString(0));
        assertEquals("A3",a(at(stages,1),"actionIds").optString(1));
    }
    @Test public void legacySessionWithoutAnalogyStillMigrates(){
        JSONObject root=Domain.initial();
        JSONObject path=obj("title","旧路径","actions",arr(obj("id","A1","action","读书","evidence","笔记"),obj("id","A2","action","复述","evidence","口述"),obj("id","A3","action","检查","evidence","清单")));
        JSONObject session=obj("path",path,"process",arr(
            obj("id","S1","title","准备","narrative","准备阶段","mechanism","准备"),
            obj("id","S2","title","过程","narrative","过程阶段","mechanism","持续"),
            obj("id","S3","title","收束","narrative","收束阶段","mechanism","反馈")),
            "mapping",arr(),"cursor",0,"logs",arr());
        a(root,"sessions").put(session);
        Fusion.migrate(root);
        JSONObject migrated=at(a(root,"sessions"),0);
        assertFalse(at(a(migrated,"process"),0).has("analogy"));
        assertEquals("准备阶段",s(at(a(migrated,"process"),0),"narrative"));
    }
    @Test public void mappingAcceptsLooseStageAndActionIds(){
        JSONArray stages=Domain.validateProcess(obj("stages",arr(
            phased("打开","还没开始阅读，先起步","起步还没开始阅读","前戏","A1"),
            phased("坚持","连续阅读二十分钟","坚持二十分钟","阻力出现","A2"),
            phased("复盘","写下三个要点","复盘三个要点","余韵","A3"))),sampleActions());
        JSONObject session=sessionWith(stages,arr());
        JSONArray rows=arr();
        for(int i=0;i<3;i++)rows.put(row("G"+(i+1),"S"+(i+1),"A"+(i+1),at(sampleActions(),i)));
        put(at(rows,0),"stageId","s1");put(at(rows,0),"stageIds",arr("s1"));
        put(at(rows,0),"actionId","a1");put(at(rows,0),"actionIds",arr("1"));
        put(at(rows,1),"stageId","2");put(at(rows,1),"stageIds",arr("2"));
        put(at(rows,1),"actionId","连续阅读二十分钟");put(at(rows,1),"actionIds",arr("连续阅读二十分钟"));
        JSONArray mapped=Planning.validate(obj("mapping",arr(at(rows,2),at(rows,0),at(rows,1))),session,0);
        assertEquals("S1",s(at(mapped,0),"stageId"));
        assertEquals("A1",s(at(mapped,0),"actionId"));
        assertEquals("S2",s(at(mapped,1),"stageId"));
        assertEquals("A2",s(at(mapped,1),"actionId"));
        assertEquals("G3",s(at(mapped,2),"id"));
        JSONArray spanning=Domain.validateProcess(obj("stages",arr(
            phased("尚未打开","还没开始阅读，需要先起步打开书","起步克服还没开始阅读","前戏","A1"),
            phased("第一页之后","已经读完第一页，起步完成","起步完成并读完第一页","进入与适应","A1"),
            phased("两件小事","连续阅读二十分钟并写下三个要点，坚持与复盘一起完成","坚持二十分钟阅读并复盘三个要点","余韵","A2","A3"))),sampleActions());
        JSONObject spanSession=sessionWith(spanning,arr());
        JSONObject first=row("g1","s2","a1",at(sampleActions(),0));
        put(first,"stageIds",arr("S2","S1"));
        JSONObject second=row("g2","s3","a2",at(sampleActions(),1));
        put(second,"actionIds",arr("A3","A2"));
        put(second,"reason",s(second,"reason")+"，同时训练"+s(at(sampleActions(),2),"capability")+"并克服"+s(at(sampleActions(),2),"barrier")+"，达到"+s(at(sampleActions(),2),"doneState"));
        put(second,"instruction",s(at(sampleActions(),1),"action")+"，然后"+s(at(sampleActions(),2),"action"));
        JSONArray spanMapped=Planning.validate(obj("mapping",arr(second,first)),spanSession,0);
        assertEquals("S1",a(at(spanMapped,0),"stageIds").optString(0));
        assertEquals("S2",a(at(spanMapped,0),"stageIds").optString(1));
        assertEquals("A2",a(at(spanMapped,1),"actionIds").optString(0));
        assertEquals("A3",a(at(spanMapped,1),"actionIds").optString(1));
        JSONArray mismatched=arr();
        for(int i=0;i<3;i++)mismatched.put(row("","S"+(i+1),"A"+(i+1),at(sampleActions(),i)));
        put(at(mismatched,0),"stageIds",arr("S9"));put(at(mismatched,0),"stageId","S9");
        put(at(mismatched,0),"actionIds",arr("A9"));put(at(mismatched,0),"actionId","A9");
        JSONArray repaired=Fusion.validateMapping(obj("mapping",mismatched),session,0);
        assertEquals("S1",s(at(repaired,0),"stageId"));
        assertEquals("A1",s(at(repaired,0),"actionId"));
    }
    @Test public void processPromptIncludesMechanisms(){
        JSONObject session=obj("goalTitle","阅读","params",Domain.defaultParams(),"path",obj("title","机制阅读","actions",sampleActions()));
        String prompt=ProcessTemplate.render(session,ProcessTemplate.DEFAULT);
        assertTrue(prompt.contains("还没开始阅读"));
        assertTrue(prompt.contains("起步"));
        assertTrue(prompt.contains("actionIds"));
        assertTrue(prompt.contains("跨越两个连续阶段"));
        assertTrue(prompt.contains("前戏"));
        assertTrue(prompt.contains("准备与起步"));
        assertTrue(prompt.contains("不能回退"));
        assertTrue(prompt.contains("从属于上方模板的写作要求"));
        assertTrue(prompt.contains("不得改写成对现实目标或现实行动的说明"));
    }
    @Test public void explanationNarrativeRejected(){
        try{
            Domain.validateProcess(obj("stages",arr(
                phased("打开","本阶段对应现实行动：打开书并读第一页。用户需要去做这一步。","起步还没开始阅读","前戏","A1"),
                phased("坚持","连续阅读二十分钟","坚持二十分钟","阻力出现","A2"),
                phased("复盘","写下三个要点","复盘三个要点","余韵","A3"))),sampleActions());
            fail();
        }catch(IllegalArgumentException expected){
            assertTrue(expected.getMessage().contains("解释现实行动")||expected.getMessage().contains("角色扮演"));
        }
    }
    @Test public void roleplayNarrativeAccepted(){
        JSONArray stages=Domain.validateProcess(obj("stages",arr(
            phased("打开","她把书推到我手里，却先吻上来，前戏还没结束。","起步还没开始阅读","前戏","A1"),
            phased("坚持","她收紧节奏，不许我中途离开。","坚持二十分钟","阻力出现","A2"),
            phased("复盘","余韵里她靠着我，要我把刚才的感觉说清楚。","复盘三个要点","余韵","A3"))),sampleActions());
        assertEquals(3,stages.length());
        assertFalse(Fusion.looksLikeActionExplanation(s(at(stages,0),"narrative"),sampleActions(),arr("A1")));
    }
    @Test public void auditAsksCounterfactual(){
        JSONArray stages=Domain.validateProcess(obj("stages",arr(
            phased("打开","还没开始阅读，先起步","起步还没开始阅读","前戏","A1"),
            phased("坚持","连续阅读二十分钟","坚持二十分钟","阻力出现","A2"),
            phased("复盘","写下三个要点","复盘三个要点","余韵","A3"))),sampleActions());
        JSONObject session=sessionWith(stages,arr());
        JSONArray rows=arr();
        for(int i=0;i<3;i++)rows.put(row("G"+(i+1),"S"+(i+1),"A"+(i+1),at(sampleActions(),i)));
        String audit=Planning.audit(session,arr(),0,"",rows);
        assertTrue(audit.contains("反事实"));
        assertTrue(audit.contains("otherActions"));
        assertTrue(audit.contains("trigger"));
    }
}
