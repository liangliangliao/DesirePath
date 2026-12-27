package com.desirepath.app;

import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.desirepath.app.Jsons.*;

public class GoalPlanTest {
    final JSONObject root=Domain.initial(),goal=at(a(root,"goals"),0);
    JSONObject task(String title,String proof,String moment){
        return obj("action",title,"how","对照清单逐项检查，记录差异","when","本周三 19 时，45 分钟",
            "evidence",proof,"doneState","每一项都有结果和依据","barrier","漏项","fallback","按第一处漏项重新核对",
            "capability","查漏","moment",moment);
    }
    JSONObject group(String name,JSONArray actions){
        return obj("title",name,"period","第 1 周","requires","备齐材料","gate","逐项核对通过","actions",actions);
    }
    JSONObject raw(JSONObject... groups){
        JSONArray milestones=arr();
        for(JSONObject group:groups)milestones.put(group);
        return obj("plan",obj("title","实践计划","success","完成独立验收","strategy","从产物倒推","assumptions","有基础资料",
            "verify","查阅官方通知","schedule","每周三个晚上","weeklyMinutes",180,"first","先核对条件","review","周末复查差异",
            "milestones",milestones));
    }
    JSONObject plan(int n){
        JSONArray tasks=arr();
        for(int i=0;i<n;i++)tasks.put(task("核对科目"+i,"核对表"+i,i==0?"准备":i==n-1?"交付":"检验"));
        return GoalPlan.compile(raw(group("课程",tasks)),goal,obj());
    }
    @Test public void diplomaHasAnEndBeyondApplication(){
        put(goal,"title","参加高等教育自学考试获得会计毕业证书");
        String prompt=GoalPlan.request(root,goal,obj(),arr(),"");
        assertTrue(prompt.contains("前置学历"));
        assertTrue(prompt.contains("课程矩阵"));
        assertTrue(prompt.contains("领取毕业证书"));
        assertTrue(prompt.contains("不承诺成功"));assertFalse(prompt.contains("3–5条"));
        JSONObject prep=group("报考",arr(task("核对专业计划","课程清单","准备"),task("完成报名报考","报名回执","初试")));
        JSONObject exam=group("考试",arr(task("真题练习","试卷","练习"),task("参加考试核对成绩","成绩表","检验"),task("核对实践环节","考核记录","检验")));
        JSONObject finish=group("毕业",arr(task("提交毕业申请","受理单","交付")));
        JSONObject draft=GoalPlan.compile(raw(prep,exam,finish),goal,obj());
        assertTrue(a(draft,"gaps").toString().contains("申请受理不能替代获证"));
        a(finish,"actions").put(task("领取并核实毕业证","毕业证书","交付"));
        JSONObject plan=GoalPlan.compile(raw(prep,exam,finish),goal,obj());
        assertEquals(0,a(plan,"gaps").length());
        assertEquals("毕业证书",s(plan,"proof"));
        assertEquals("A2",s(at(a(plan,"actions"),2),"after"));
        assertTrue(at(a(plan,"actions"),1).has("gate"));
        assertFalse(at(a(plan,"actions"),0).has("gate"));
        assertEquals(3,a(plan,"milestones").length());
    }
    @Test public void graduationApplicationWithCertificateInItsNameIsNotAResult(){
        put(goal,"title","自考会计毕业证");
        JSONObject submitted=task("提交毕业证书申请","申请回执","交付");
        put(submitted,"doneState","收到毕业证书申请的受理回执");
        JSONObject draft=GoalPlan.compile(raw(group("办理",arr(submitted))),goal,obj());
        assertTrue(a(draft,"gaps").toString().contains("申请受理不能替代获证"));
    }
    @Test public void testingTargetRequiresAnIndependentProject(){
        put(goal,"title","自学软件测试工程师从零基础到熟练掌握");
        String request=GoalPlan.request(root,goal,obj(),arr(),"周末实战");
        assertTrue(request.contains("陌生项目验收"));assertTrue(request.contains("零基础"));assertTrue(request.contains("周末实战"));
        JSONArray acts=arr(task("分析需求风险","清单","准备"),task("编写边界值测试用例","用例表","初试"),task("复现缺陷后回归","缺陷单","纠错"),
            task("执行接口测试","响应记录","练习"),task("SQL校验","结果表","检验"),task("跑自动化脚本","执行日志","检验"));
        assertTrue(a(GoalPlan.compile(raw(group("练习",acts)),goal,obj()),"gaps").toString().contains("独立"));
        acts.put(task("独立交付陌生项目","测试报告","交付"));
        JSONObject p=GoalPlan.compile(raw(group("实战",acts)),goal,obj("budgetMinutes",120));
        assertEquals(1,a(p,"gaps").length());assertTrue(a(p,"gaps").toString().contains("60 分钟"));
    }
    @Test public void noTruncationOrAliasing(){
        JSONObject p=plan(26);assertEquals(26,a(p,"actions").length());
        assertEquals("A26",s(at(a(p,"actions"),25),"id"));
        assertTrue(GoalPlan.current(goal,p));put(goal,"details","已变更");assertFalse(GoalPlan.current(goal,p));
    }
    @Test public void rejectsPlaceholdersAndDuplicates(){
        JSONObject task=task("登记考试","回执","准备");
        assertThrows(IllegalArgumentException.class,()->GoalPlan.compile(raw(group("一",arr(task,copy(task)))),goal,obj()));
        task.remove("fallback");
        assertThrows(IllegalArgumentException.class,()->GoalPlan.compile(raw(group("一",arr(task))),goal,obj()));
        assertThrows(IllegalArgumentException.class,()->GoalPlan.compile(raw(group("一",arr())),goal,obj()));
    }
    @Test public void counterexampleFeedsRevisionWithoutLeakingSession(){
        JSONObject p=plan(2);
        JSONObject check=obj("condition","是否按时交件","actionIds",arr("A9"),"reason","无窗口","status","已安排","fix","提前两天检查");
        JSONObject report=obj("counterexample","错过截止日","checks",arr(check));
        assertThrows(IllegalArgumentException.class,()->GoalPlan.audit(p,report));
        put(check,"actionIds",arr());assertThrows(IllegalArgumentException.class,()->GoalPlan.audit(p,report));
        put(check,"status","缺失");put(p,"evaluation",GoalPlan.audit(p,report));
        put(goal,"proposal",p);put(goal,"params",obj("scene","SECRET_SCENE"));
        String revision=GoalPlan.request(root,goal,obj(),arr(),"");
        assertTrue(revision.contains("错过截止日"));assertTrue(revision.contains("提前两天检查"));
        assertFalse(revision.contains("SECRET_SCENE"));assertFalse(GoalPlan.auditPrompt(goal,p).contains("SECRET_SCENE"));
    }
}
