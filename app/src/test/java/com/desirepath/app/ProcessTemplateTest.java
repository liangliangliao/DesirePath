package com.desirepath.app;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;
public class ProcessTemplateTest {
    @Test public void custom(){
        String prompt=ProcessTemplate.render(obj("goalTitle","READ","params",obj("role","A$2","difficulty","挑战"),"path",obj("actions",arr("first","second"))),"Custom {{角色}} {{目标}} {{阶段数}} {{难度}}");
        assertTrue(prompt.contains("Custom A$2 READ 2 挑战"));
        assertFalse(prompt.contains(ProcessTemplate.DEFAULT));
        assertTrue(prompt.contains("web_search"));
        assertTrue(prompt.contains("mechanism"));
        assertFalse(prompt.contains("second"));
    }
    @Test public void blankDefaults(){assertTrue(ProcessTemplate.render(obj(),"  ").contains(ProcessTemplate.DEFAULT));}
}
