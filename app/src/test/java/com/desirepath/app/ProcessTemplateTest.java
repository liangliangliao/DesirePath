package com.desirepath.app;
import org.junit.Test;
import org.json.JSONObject;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;
public class ProcessTemplateTest {
    @Test public void custom(){
        String prompt=ProcessTemplate.render(obj("goalTitle","READ","params",obj("role","A$2","difficulty","挑战"),"path",obj("actions",arr("first","second"))),"Custom {{角色}} {{目标}} {{阶段数}} {{难度}}");
        assertTrue(prompt.contains("Custom A$2 READ 2 挑战"));
        assertFalse(prompt.contains(ProcessTemplate.DEFAULT));
        assertTrue(prompt.contains("web_search"));
        assertTrue(prompt.contains("mechanism"));
        assertTrue(prompt.contains("second"));
        assertTrue(prompt.contains("actionIds"));
        assertTrue(prompt.contains("前戏"));
        assertTrue(prompt.contains("余韵"));
        assertTrue(prompt.contains("从属于上方模板的写作要求"));
        assertTrue(prompt.contains("不得改写成对现实目标或现实行动的说明"));
        assertTrue(prompt.contains("角色扮演正文"));
    }
    @Test public void blankDefaults(){
        assertEquals(ProcessTemplate.DEFAULT,ProcessTemplate.resolve("  "));
        assertEquals(ProcessTemplate.DEFAULT,ProcessTemplate.resolve(null));
        assertEquals("custom {{角色}}",ProcessTemplate.resolve("custom {{角色}}"));
    }
    @Test public void originalSlotsAreExpanded(){
        JSONObject p=Domain.defaultParams();
        put(p,"role","Alex");put(p,"identity","职业甲");put(p,"types",arr("甲","乙"));
        put(p,"scene","场景测试");put(p,"foreplay","长");put(p,"positions",4);
        put(p,"positionNames","名称甲、名称乙");put(p,"extraRequirements","补充测试");
        String prompt=ProcessTemplate.render(obj("goalTitle","OLDGOAL","params",p),"");
        String body=prompt.substring(0,prompt.indexOf("\n角色与过程参数"));
        for(String text:new String[]{"角色：Alex","身份：职业甲","性爱类型：甲、乙","目标/场景：场景测试",
                "前戏时长：长","姿势数量：4","指定姿势：名称甲、名称乙","其他要求：补充测试"})
            assertTrue(text,body.contains(text));
        assertFalse(body.contains("{"));assertFalse(prompt.contains("OLDGOAL"));
    }
    @Test public void oldSessionUsesGoal(){
        String text=ProcessTemplate.render(obj("params",obj("role","JULIA"),"goalTitle","阅读目标"),null);
        assertTrue(text.contains("目标/场景：阅读目标"));
        assertTrue(text.contains("指定姿势：未指定"));
        assertTrue(text.contains("其他要求：无"));
    }
    @Test public void valuesAreNotRecursive(){
        JSONObject p=obj("role","A$2\\B","extraRequirements","{{角色}}","scene","XYZ");
        String result=ProcessTemplate.render(obj("params",p,"goalTitle","ABC"),"{{角色}} {{目标}} {{场景}} {{其他要求}} {unknown}");
        assertTrue(result.startsWith("A$2\\B ABC XYZ {{角色}} {unknown}"));
    }
    @Test public void stageCountIndependentOfPositions(){
        JSONObject x=obj("path",obj("actions",arr("a","b","c")),"params",obj("positions",8));
        assertTrue(ProcessTemplate.render(x,"{{姿势数量}} {{阶段数}}").startsWith("8 3"));
    }
}
