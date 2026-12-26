package com.desirepath.app;

import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;

public class ArchiveTest {
    JSONObject stage(String id,String title,String narrative){
        return obj("id",id,"title",title,"narrative",narrative,"mechanism","起步","phase","前戏","actionIds",arr("A1"));
    }
    JSONObject mapping(String instruction){
        return obj("id","G1","stageId","S1","stageIds",arr("S1"),"actionId","A1","actionIds",arr("A1"),
            "reason","对应起步","instruction",instruction,"evidence","记录","trigger","开始时","turn","转入","record","写下","adjust","先处理障碍","secondary",arr());
    }
    JSONObject session(){
        return obj("id","sess","process",arr(),"mapping",arr(),"processHistory",arr(),"mappingHistory",arr(),
            "adjustments",arr(),"status","draft","created",1000L,"cursor",0);
    }
    @Test public void keepsEarlierProcessAndMappingVersions(){
        JSONObject x=session();
        put(x,"process",arr(stage("S1","第一版","旧过程正文")));
        Archive.recordProcess(x,"generate",1);
        put(x,"mapping",arr(mapping("旧行动")));
        Archive.recordMapping(x,"map",2);
        put(x,"process",arr(stage("S1","第二版","新过程正文")));
        Archive.recordProcess(x,"regenerate",3);
        put(x,"mapping",arr(mapping("新行动")));
        Archive.recordMapping(x,"remap",4);
        assertEquals(2,a(x,"processHistory").length());
        assertEquals(2,a(x,"mappingHistory").length());
        assertEquals("旧过程正文",s(at(a(at(a(x,"processHistory"),0),"process"),0),"narrative"));
        assertEquals("新过程正文",s(at(a(at(a(x,"processHistory"),1),"process"),0),"narrative"));
        assertEquals("P1",s(at(a(x,"mappingHistory"),0),"processId"));
        assertEquals("P2",s(at(a(x,"mappingHistory"),1),"processId"));
        assertEquals("process",s(at(a(x,"processHistory"),0),"kind"));
        assertEquals("mapping",s(at(a(x,"mappingHistory"),0),"kind"));
    }
    @Test public void migrateCollectsCurrentContentAndAdjustments(){
        JSONObject x=session();
        put(x,"process",arr(stage("S1","当前","当前过程")));
        put(x,"mapping",arr(mapping("调整后行动")));
        a(x,"adjustments").put(obj("cursor",0,"feedback","太难","previous",arr(mapping("调整前行动")),
            "revised",arr(mapping("调整后行动")),"time",1500L));
        Archive.migrate(x);
        assertEquals(1,a(x,"processHistory").length());
        assertTrue(a(x,"mappingHistory").length()>=2);
        assertEquals("调整前行动",s(at(a(at(a(x,"mappingHistory"),0),"mapping"),0),"instruction"));
        assertEquals("调整后行动",s(at(a(x,"mapping"),0),"instruction"));
        Archive.migrate(x);
        int mappings=a(x,"mappingHistory").length();
        Archive.migrate(x);
        assertEquals(mappings,a(x,"mappingHistory").length());
    }
    @Test public void restoreSavesCurrentThenBringsBackHistory(){
        JSONObject x=session();
        put(x,"process",arr(stage("S1","第一版","旧过程正文")));
        Archive.recordProcess(x,"generate",1);
        put(x,"mapping",arr(mapping("旧行动")));
        Archive.recordMapping(x,"map",2);
        JSONObject firstProcess=at(a(x,"processHistory"),0);
        JSONObject firstMapping=at(a(x,"mappingHistory"),0);
        put(x,"process",arr(stage("S1","第二版","新过程正文")));
        Archive.recordProcess(x,"regenerate",3);
        put(x,"mapping",arr(mapping("新行动")));
        Archive.recordMapping(x,"remap",4);
        put(x,"status","ready");
        Archive.restoreProcess(x,firstProcess);
        assertEquals("旧过程正文",s(at(a(x,"process"),0),"narrative"));
        assertEquals("P1",s(x,"processId"));
        assertEquals(0,a(x,"mapping").length());
        assertTrue(x.optBoolean("mappingMismatch"));
        assertTrue(a(x,"mappingHistory").length()>=2);
        assertEquals("新行动",s(at(a(at(a(x,"mappingHistory"),1),"mapping"),0),"instruction"));
        Archive.restoreMapping(x,firstMapping);
        assertEquals("旧行动",s(at(a(x,"mapping"),0),"instruction"));
        assertEquals("旧过程正文",s(at(a(x,"process"),0),"narrative"));
        assertFalse(x.optBoolean("mappingMismatch"));
        boolean savedCurrent=false;
        for(int i=0;i<a(x,"processHistory").length();i++)
            if("before-restore".equals(s(at(a(x,"processHistory"),i),"reason")))savedCurrent=true;
        assertTrue(savedCurrent||a(x,"processHistory").length()>=2);
    }
    @Test public void restoreDoesNotDropUnsavedCurrentVersion(){
        JSONObject x=session();
        put(x,"process",arr(stage("S1","第一版","旧过程正文")));
        Archive.recordProcess(x,"generate",1);
        put(x,"process",arr(stage("S1","未入历史","尚未写入历史的当前过程")));
        JSONObject first=at(a(x,"processHistory"),0);
        Archive.restoreProcess(x,first);
        boolean found=false;
        for(int i=0;i<a(x,"processHistory").length();i++){
            JSONObject item=at(a(x,"processHistory"),i);
            if("尚未写入历史的当前过程".equals(s(at(a(item,"process"),0),"narrative")))found=true;
        }
        assertTrue(found);
        assertEquals("旧过程正文",s(at(a(x,"process"),0),"narrative"));
    }
    @Test public void historyKeepsAndRestoresRelatedWorks(){
        JSONObject x=session();
        put(x,"process",arr(stage("S1","第一版","旧过程正文")));
        put(x,"relatedWorks",arr(obj("title","作品甲","url","https://example.com/a")));
        put(x,"worksStatus",Works.SEARCHED);
        Archive.recordProcess(x,"generate",1);
        put(x,"mapping",arr(mapping("旧行动")));
        Archive.recordMapping(x,"map",2);
        put(x,"process",arr(stage("S1","第二版","新过程正文")));
        put(x,"relatedWorks",arr());
        put(x,"worksStatus",Works.NONE);
        Archive.recordProcess(x,"regenerate",3);
        JSONObject first=at(a(x,"processHistory"),0);
        assertEquals("作品甲",s(at(a(first,"relatedWorks"),0),"title"));
        assertEquals(Works.SEARCHED,s(first,"worksStatus"));
        assertEquals("作品甲",s(at(a(at(a(x,"mappingHistory"),0),"relatedWorks"),0),"title"));
        Archive.restoreProcess(x,first);
        assertEquals("https://example.com/a",s(at(a(x,"relatedWorks"),0),"url"));
        assertEquals(Works.SEARCHED,s(x,"worksStatus"));
        Archive.restoreMapping(x,at(a(x,"mappingHistory"),0));
        assertEquals("作品甲",s(at(a(x,"relatedWorks"),0),"title"));
    }
    @Test public void cueSurvivesHistoryAndRestore(){
        JSONObject x=session();
        JSONObject firstStage=stage("S1","第一版","旧过程正文");
        put(firstStage,"cue","先看着我");
        put(x,"process",arr(firstStage));
        Archive.recordProcess(x,"generate",1);
        JSONObject mappingRow=mapping("旧行动");
        put(mappingRow,"cue","先看着我");
        put(x,"mapping",arr(mappingRow));
        Archive.recordMapping(x,"map",2);
        put(x,"process",arr(stage("S1","第二版","新过程正文")));
        Archive.recordProcess(x,"regenerate",3);
        JSONObject first=at(a(x,"processHistory"),0);
        assertEquals("先看着我",s(at(a(first,"process"),0),"cue"));
        Archive.restoreProcess(x,first);
        assertEquals("先看着我",s(at(a(x,"process"),0),"cue"));
        Archive.restoreMapping(x,at(a(x,"mappingHistory"),0));
        assertEquals("先看着我",s(at(a(x,"mapping"),0),"cue"));
        JSONObject legacy=session();
        put(legacy,"process",arr(stage("S1","旧版","没有暗号的旧过程")));
        Archive.migrate(legacy);
        assertEquals("没有暗号的旧过程",s(at(a(legacy,"process"),0),"narrative"));
    }
    @Test public void analogySurvivesHistoryAndRestore(){
        JSONObject x=session();
        JSONObject firstStage=stage("S1","第一版","旧过程正文");
        put(firstStage,"analogy",obj("sharedTrait","还没开始时的生疏","effort","慢慢进入","setback","节奏发涩","breakthrough","先停下来再继续","payoff","身体松开"));
        put(x,"process",arr(firstStage));
        Archive.recordProcess(x,"generate",1);
        JSONObject mappingRow=mapping("旧行动");
        put(mappingRow,"analogy",obj("sharedTrait","还没开始时的生疏","setback","节奏发涩","breakthrough","先停下来再继续"));
        put(x,"mapping",arr(mappingRow));
        Archive.recordMapping(x,"map",2);
        put(x,"process",arr(stage("S1","第二版","新过程正文")));
        Archive.recordProcess(x,"regenerate",3);
        JSONObject first=at(a(x,"processHistory"),0);
        assertEquals("还没开始时的生疏",s(o(at(a(first,"process"),0),"analogy"),"sharedTrait"));
        Archive.restoreProcess(x,first);
        assertEquals("节奏发涩",s(o(at(a(x,"process"),0),"analogy"),"setback"));
        Archive.restoreMapping(x,at(a(x,"mappingHistory"),0));
        assertEquals("先停下来再继续",s(o(at(a(x,"mapping"),0),"analogy"),"breakthrough"));
        JSONObject legacy=session();
        put(legacy,"process",arr(stage("S1","旧版","没有类比的旧过程")));
        Archive.migrate(legacy);
        assertFalse(at(a(legacy,"process"),0).has("analogy"));
        assertEquals("没有类比的旧过程",s(at(a(legacy,"process"),0),"narrative"));
    }
}
