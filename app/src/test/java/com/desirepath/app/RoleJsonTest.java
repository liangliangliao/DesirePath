package com.desirepath.app;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;

public class RoleJsonTest {
    final ScenePlanTest f=new ScenePlanTest();
    JSONObject row(JSONObject x,int index){return f.stage(at(ScenePlan.actions(x),index));}
    JSONObject parse(JSONObject x,String text)throws Exception{
        return RoleJson.parse(text,RoleOutput.scenes(ScenePlan.pending(x)));
    }
    @Test public void protectsValidContentAndOnlyAcceptsActualCitationMetadata()throws Exception{
        JSONObject x=f.journey(1),one=row(x,0);
        String original="桌上有 [1](https://example.org/doc) 和 C:\\资料\\清单，她说：\"对照清单。\", {原文}。";
        put(one,"lead",original);
        JSONObject reply=obj("stages",arr(one),"_citations",arr(obj("url","https://example.org")),
            "relatedWorks",arr(obj("url","https://example.org","title","资料")),RoleJson.PARTIAL,true);
        for(String variant:new String[]{reply.toString(),"\uFEFF```json\n"+reply+"\n```",
            "[[1]](https://example.org)\n"+reply,JSONObject.quote(reply.toString()),arr(one).toString()}){
            JSONObject result=parse(x,variant);
            assertEquals(original,s(at(a(result,"stages"),0),"lead"));
            assertFalse(result.has(RoleJson.PARTIAL));assertFalse(result.has("_citations"));
            assertEquals(0,a(Works.accept(result,false),"relatedWorks").length());
        }
    }
    @Test public void literalDialogueControlsAndAdjacentQuotesAreRecovered()throws Exception{
        JSONObject x=f.journey(1);
        String raw="{\"stages\":[{\"actionId\":\"A1\",\"lead\":\"她说：\"对照清单。\"\n我们检查\t第一行。\",\"cue\":\"\"再确认一次\"\"}]}";
        JSONObject result=parse(x,raw),item=at(a(result,"stages"),0);
        assertEquals("她说：\"对照清单。\"\n我们检查\t第一行。",s(item,"lead"));
        assertEquals("\"再确认一次\"",s(item,"cue"));
    }
    @Test public void oneBrokenMiddleRowOnlyRegeneratesItsIdAfterRestart()throws Exception{
        JSONObject x=f.journey(7);
        JSONObject first=row(x,0);
        put(first,"lead","对照清单，忽略引文中的 }, { 和 [ ]，继续。");
        String raw="{\"relatedWorks\":[],\"stages\":["+first+","+row(x,1)+
            ",{\"actionId\":\"A3\",\"lead\":},"+row(x,3)+","+row(x,4)+"]}";
        JSONObject partial=parse(x,raw);
        assertTrue(partial.optBoolean(RoleJson.PARTIAL));
        assertEquals(4,a(partial,"stages").length());
        assertEquals(0,ScenePlan.accept(x,partial,"xai").length());
        assertEquals(4,ScenePlan.accepted(x));assertEquals(0,a(x,"mapping").length());
        JSONObject restored=new JSONObject(x.toString());Fusion.migrateSession(restored);
        assertEquals("[\"A3\"]",ScenePlan.pending(restored).toString());
        assertEquals(2,ScenePlan.remainingRequests(restored));
        String prompt=ScenePlan.prompt(restored,true);
        assertTrue(prompt.contains("previousEnding"));assertTrue(prompt.contains("nextOpening"));
        assertEquals(0,ScenePlan.accept(restored,f.batch(restored),"xai").length());
        assertEquals("[\"A6\",\"A7\"]",ScenePlan.pending(restored).toString());
        JSONArray stages=ScenePlan.accept(restored,f.batch(restored),"xai");
        assertEquals(7,stages.length());put(restored,"process",stages);
        JSONArray mapping=ScenePlan.primaryMapping(restored);
        for(int i=0;i<7;i++)assertEquals("A"+(i+1),s(at(mapping,i),"actionId"));
        assertEquals(s(first,"lead"),s(at(stages,0),"lead"));
    }
    @Test public void incompleteTailKeepsOnlyCompleteVerifiedRows()throws Exception{
        JSONObject x=f.journey(5);
        String raw="{\"stages\":["+row(x,0)+","+row(x,1)+",{\"actionId\":\"A3\",\"lead\":\"中断";
        JSONObject r=parse(x,raw);
        assertEquals(0,ScenePlan.accept(x,r,"xai").length());
        assertEquals(2,ScenePlan.accepted(x));assertEquals(3,ScenePlan.remainingRequests(x));
        assertEquals(0,a(x,"processHistory").length());assertEquals(0,a(x,"mappingHistory").length());
        for(int i=3;i<=5;i++){
            assertEquals(1,ScenePlan.pending(x).length());
            assertEquals("A"+i,ScenePlan.pending(x).optString(0));
            JSONArray stages=ScenePlan.accept(x,f.batch(x),"xai");
            assertEquals(i<5?0:5,stages.length());
        }
    }
    @Test public void cannotBorrowAnotherActionOrNestedObject()throws Exception{
        JSONObject x=f.journey(3),bad=row(x,1);
        put(bad,"effect","没有指定的证据");put(bad,"other",row(x,2));
        String raw="{\"stages\":["+row(x,0)+","+row(x,0)+","+bad+",{\"actionId\":";
        assertEquals(0,ScenePlan.accept(x,parse(x,raw),"azure").length());
        assertEquals(0,ScenePlan.accepted(x));
        JSONObject errors=o(o(x,"sceneDraft"),"errors");
        assertTrue(s(errors,"A1").contains("多次"));
        assertTrue(s(errors,"A2").contains("成果"));
        assertTrue(s(errors,"A3").contains("JSON"));
        assertThrows(JSONException.class,()->parse(x,"{\"metadata\":{\"stages\":["+row(x,0)+","));
        assertThrows(JSONException.class,()->parse(x,"本次没有生成数据"));
    }
    @Test public void mappingAndAuditOnlyAcceptWholeArrays()throws Exception{
        String raw="{\"mapping\":[{\"id\":\"G1\",\"trigger\":\"他说：\"现在开始\"。\"}]}";
        JSONObject result=RoleJson.parse(raw,RoleOutput.mapping(1));
        assertEquals("他说：\"现在开始\"。",s(at(a(result,"mapping"),0),"trigger"));
        assertThrows(JSONException.class,()->RoleJson.parse("{\"checks\":[{\"stageId\":\"S1\"},",RoleOutput.audit(2)));
        assertThrows(JSONException.class,()->RoleJson.parse(raw,RoleOutput.audit(1)));
    }
    @Test public void incompleteRewriteLeavesOriginalAndHistoryUntouched()throws Exception{
        JSONObject x=f.journey(3);f.generate(x);put(x,"status","ready");
        Archive.recordProcess(x,"generate");Archive.recordMapping(x,"map");
        String before=x.toString();
        JSONObject edit=ScenePlan.rewriteDraft(x,"A2",ScenePlan.PLACEMENT[2],"");
        JSONObject r=parse(edit,"{\"stages\":[{\"actionId\":\"A2\",");
        assertThrows(IllegalArgumentException.class,()->ScenePlan.finishRewrite(edit,r,"xai"));
        assertEquals(before,x.toString());
    }
}
