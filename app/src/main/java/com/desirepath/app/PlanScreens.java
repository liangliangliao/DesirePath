package com.desirepath.app;

import android.app.*;
import android.text.InputType;
import android.widget.*;
import org.json.*;
import java.util.*;
import static com.desirepath.app.Jsons.*;

final class PlanScreens {
    final MainActivity ui;
    PlanScreens(MainActivity ui){this.ui=ui;}
    static String count(JSONObject g){
        JSONObject p=o(g,"plan");
        return GoalPlan.detailed(p)?GoalPlan.done(g,p).size()+" / "+a(p,"actions").length()+" 项计划行动":
            a(g,"evidence").length()+" / "+g.optInt("target",5)+" 条行动证据";
    }
    void entry(JSONObject goal){
        JSONObject active=o(goal,"plan"),proposal=o(goal,"proposal");
        LinearLayout c=ui.card();ui.heading(c,"目标实现计划");
        if(GoalPlan.detailed(active)){
            ui.paragraph(c,s(active,"title"));ui.muted(c,"验收 · "+s(active,"success"));
            ui.muted(c,count(goal));
            if(!GoalPlan.current(goal,active))ui.muted(c,"目标已编辑，以下计划按编辑前的条件制定。可重新规划。");
            else{
                Set<String> done=GoalPlan.done(goal,active);
                JSONArray steps=a(active,"actions");
                for(int i=0;i<steps.length();i++){
                    JSONObject act=at(steps,i);
                    if(!done.contains(s(act,"id"))){
                        ui.label(c,"下一项 · "+s(act,"when"));ui.paragraph(c,s(act,"action")+" · "+s(act,"how"));break;
                    }
                }
            }
            ui.btn(c,"查看完整计划与里程碑",true,()->detail(goal,active,false));
            JSONObject session=latest(goal,active);
            if(session!=null)ui.btn(c,"打开本计划最近旅程",false,()->ui.openSession(session));
        }else ui.muted(c,"从最终要拿到的结果倒推准备、实施、验收和补救。可以只输入目标，待确认的条件会单列。");
        if(GoalPlan.detailed(proposal)){
            ui.label(c,"待确认 · "+s(proposal,"title"));
            ui.btn(c,"查看计划草案与缺项",true,()->detail(goal,proposal,true));
        }
        if(goal.has(PlanDraft.KEY)){
            JSONObject pending=o(goal,PlanDraft.KEY);
            ui.label(c,"生成进度已保存 · "+PlanDraft.label(pending));
            ui.btn(c,"查看进度并继续生成",true,()->ui.perform(()->progress(goal,false)));
        }
        ui.btn(c,GoalPlan.detailed(active)||GoalPlan.detailed(proposal)?"补充条件或修订计划":"让 AI 制定详细计划",!GoalPlan.detailed(active),()->form(goal));
    }
    JSONObject latest(JSONObject goal,JSONObject plan){
        JSONArray all=a(ui.data,"sessions");
        for(int i=all.length()-1;i>=0;i--){
            JSONObject x=at(all,i);
            if(s(goal,"id").equals(s(x,"primary"))&&s(plan,"id").equals(s(o(x,"path"),"id")))return x;
        }
        return null;
    }
    void form(JSONObject g){
        ui.screen("制定详细计划",s(g,"title"),()->ui.goalDetail(g),false);
        JSONObject prior=g.has("proposal")?o(g,"proposal"):o(g,"plan");
        JSONObject pending=o(g,PlanDraft.KEY);
        JSONObject inputs=o(g.has(PlanDraft.KEY)?pending:prior,"inputs");
        LinearLayout c=ui.card();ui.heading(c,"从哪里出发");
        ui.muted(c,"以下均可留空。未确认的条件会作为假设或待核实事项。");
        Spinner mode=ui.select(c,"目标类型",GoalPlan.MODES,s(inputs,"mode"));
        EditText base=ui.edit(c,"已有基础和可用资源",s(inputs,"baseline"),"例如 零基础，有电脑和一个练习项目",true);
        EditText deadline=ui.edit(c,"希望何时达到",s(inputs,"deadline"),"具体日期、几个月内或不限",false);
        int budget=inputs.optInt("budgetMinutes");
        EditText minutes=ui.edit(c,"每周可投入分钟数",budget==0?"":String.valueOf(budget),"例如 600 代表每周 10 小时",false);
        minutes.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText region=ui.edit(c,"地点、资格或外部规则",s(inputs,"conditions"),"如报考省份、专科或本科、已通过科目、官方通知",true);
        Spinner mood=ui.select(c,"当前状态",new String[]{"未选择","疲惫","兴奋","焦虑","平静","抵触","低落","专注"},g.has(PlanDraft.KEY)?s(inputs,"emotion"):s(o(g,"params"),"emotion"));
        EditText change=ui.edit(c,"希望重点解决或修改什么",s(pending,"feedback"),"例如 工作日时间零散，需要每晚的练习和验收题",true);
        JSONArray history=Planning.history(ui.data,g);
        CheckBox use=ui.check(c,"参考同目标最近 "+history.length()+" 次进度和方法自评",pending.optBoolean("history",history.length()>0));
        CheckBox stream=ui.check(c,"流式接收计划（推荐）",pending.optBoolean("stream",true));
        ui.muted(c,"先生成总纲，再逐个里程碑细化。每段单独请求，可能分别计费。进度自动保存，随时可以停止并从本段继续。");
        ui.muted(c,"计划服务会收到上述条件、目标和启用的现实特点。修订时会附上原计划摘要和待补项。采用新计划前，原计划和旅程保持不变。");
        ui.btn(c,GoalPlan.detailed(prior)?"查漏并修订整份计划":"生成一份完整计划",true,()->ui.perform(()->{
            int n;
            try{n=ui.val(minutes).isEmpty()?0:Integer.parseInt(ui.val(minutes));}
            catch(NumberFormatException e){throw new IllegalArgumentException("请填写每周可用的分钟数");}
            if(!ui.val(minutes).isEmpty()&&(n<1||n>10080))throw new IllegalArgumentException("每周分钟数应为 1 到 10080，未知可留空");
            JSONObject spec=obj("today",ui.date(System.currentTimeMillis()),"mode",ui.val(mode),"baseline",ui.val(base),"deadline",ui.val(deadline),
                "conditions",ui.val(region),"emotion",ui.val(mood));
            if(n>0)put(spec,"budgetMinutes",n);
            JSONObject draft=PlanDraft.start(g,spec,ui.val(change),use.isChecked(),stream.isChecked());
            Runnable begin=()->ui.perform(()->{
                ui.traits.write(g,PlanDraft.KEY,draft);
                progress(g,true);
            });
            if(g.has(PlanDraft.KEY))new AlertDialog.Builder(ui).setTitle("重新生成计划？")
                .setMessage("重新开始将替换未完成的生成进度。已采用的计划和历史旅程会保留。")
                .setNegativeButton("取消",null).setPositiveButton("重新开始",(d,w)->begin.run()).show();
            else begin.run();
        }));
    }
    void progress(JSONObject g,boolean run){
        JSONObject draft=o(g,PlanDraft.KEY),inputs=o(draft,"inputs");
        JSONArray groups=PlanDraft.groups(draft);
        int done=PlanDraft.next(draft);
        ui.screen("制定详细计划",s(draft,"goalTitle"),()->ui.goalDetail(g),false);
        LinearLayout c=ui.card();
        ui.heading(c,groups.length()==0?"已保存计划条件":"已保存 "+done+" / "+groups.length()+" 个里程碑");
        ui.muted(c,"开始于 "+s(inputs,"today")+" · 期限 "+(s(inputs,"deadline").isEmpty()?"待定":s(inputs,"deadline")));
        if(!PlanDraft.current(g,draft)){
            ui.paragraph(c,"目标已变更，请按新条件重新制定。");
        }else if(PlanDraft.complete(draft)){
            ui.btn(c,"查看完整草案",true,()->ui.perform(()->finish(g,draft)));
            if(run){finish(g,draft);return;}
        }else{
            ui.label(c,"下一步 · "+PlanDraft.label(draft));
            ui.muted(c,"继续时使用当前"+(ui.general()==Route.AZURE?" Azure 部署":"兼容接口")+" · "+ui.modelFor(ui.general())+
                "。已保存的部分无需重新生成。每段单独请求，可能分别计费。");
            CheckBox stream=ui.check(c,"流式接收计划（不支持时可取消）",draft.optBoolean("stream",true));
            ui.btn(c,"继续生成",true,()->ui.perform(()->{
                JSONObject updated=copy(draft);
                put(updated,"stream",stream.isChecked());
                ui.traits.write(g,PlanDraft.KEY,updated);
                generate(g,updated,"");
            }));
        }
        ui.btn(c,"修改条件并重新制定",false,()->form(g));
        ui.btn(c,"清除本次生成进度",false,()->new AlertDialog.Builder(ui).setTitle("清除未完成的进度？")
            .setMessage("已采用的计划、原有草案和旅程不受影响。")
            .setNegativeButton("取消",null).setPositiveButton("清除",(d,w)->ui.perform(()->{
                Object old=g.remove(PlanDraft.KEY);
                try{ui.save();}catch(RuntimeException e){put(g,PlanDraft.KEY,old);throw e;}
                ui.goalDetail(g);
            })).show());
        if(groups.length()>0){
            LinearLayout list=ui.card();
            ui.heading(list,s(o(draft,"outline"),"title"));
            ui.paragraph(list,s(o(draft,"outline"),"success"));
            for(int i=0;i<groups.length();i++){
                JSONObject stage=at(groups,i);
                ui.label(list,(i<done?"已保存 · ":"待生成 · ")+s(stage,"title"));
                ui.muted(list,s(stage,"period")+" · "+s(stage,"gate"));
                JSONArray tasks=a(stage,"actions");
                for(int j=0;j<tasks.length();j++)ui.paragraph(list,s(at(tasks,j),"action"));
            }
        }
        if(run&&PlanDraft.current(g,draft)&&!PlanDraft.complete(draft))generate(g,draft,"");
    }
    void generate(JSONObject g,JSONObject draft,String correction){
        String request=PlanDraft.prompt(ui.data,g,draft)+correction;
        ui.runPlanAi(PlanDraft.label(draft),request,draft.optBoolean("stream",true),response->{
            if(g.opt(PlanDraft.KEY)!=draft||!PlanDraft.current(g,draft))return;
            JSONObject updated;
            try{updated=PlanDraft.accept(draft,response);}
            catch(IllegalArgumentException e){
                new AlertDialog.Builder(ui).setTitle("本段结构需修正").setMessage(e.getMessage()+"。已保存的部分不受影响。")
                    .setNegativeButton("关闭",null).setPositiveButton("只修正本段",(d,w)->ui.perform(()->
                        generate(g,draft,"\n上次输出的问题："+e.getMessage()+"。请只修正并完整输出本次要求的结构。"))).show();
                return;
            }
            checkpoint(g,updated);
        });
    }
    void checkpoint(JSONObject g,JSONObject updated){
        try{ui.traits.write(g,PlanDraft.KEY,updated);}
        catch(RuntimeException failure){
            new AlertDialog.Builder(ui).setTitle("本段保存失败").setMessage(failure.getMessage()+" 重试保存不会再次调用 AI。")
                .setNegativeButton("放弃本段",null).setPositiveButton("重试保存",(d,w)->ui.perform(()->checkpoint(g,updated))).show();
            return;
        }
        int done=PlanDraft.next(updated);
        // A malformed or unusually long outline must not trigger an unbounded chain of paid calls.
        boolean pause=done>0&&done%PlanDraft.AUTO_STAGES==0&&!PlanDraft.complete(updated);
        progress(g,!pause);
    }
    void finish(JSONObject g,JSONObject draft){
        JSONObject plan=PlanDraft.finish(g,draft);
        g.remove(PlanDraft.KEY);
        try{ui.traits.write(g,"proposal",plan);}
        catch(RuntimeException e){put(g,PlanDraft.KEY,draft);throw e;}
        detail(g,plan,true);
    }
    void detail(JSONObject goal,JSONObject p,boolean draft){
        ui.screen(draft?"计划草案":"我的计划",s(p,"goalTitle"),()->ui.goalDetail(goal),false);
        LinearLayout intro=ui.card();ui.heading(intro,s(p,"title"));
        ui.muted(intro,s(p,"mode")+" · "+a(p,"milestones").length()+" 个里程碑 · "+a(p,"actions").length()+" 项行动");
        ui.label(intro,"怎样才算实现");ui.paragraph(intro,s(p,"success"));ui.muted(intro,"最终凭证 · "+s(p,"proof"));
        ui.label(intro,"今天先做");ui.paragraph(intro,s(p,"first"));
        ui.label(intro,"时间安排 · 高峰周 "+p.optInt("weeklyMinutes")+" 分钟");ui.paragraph(intro,s(p,"schedule"));
        ui.label(intro,"计划依据与前提");ui.paragraph(intro,s(p,"strategy"));ui.muted(intro,s(p,"assumptions"));
        ui.label(intro,"需要向外部核实");ui.paragraph(intro,s(p,"verify"));
        ui.label(intro,"如何根据结果调整");ui.paragraph(intro,s(p,"review"));
        JSONArray gaps=a(p,"gaps");
        if(gaps.length()>0){
            ui.heading(intro,"需要复查 · "+gaps.length()+" 项");
            for(int i=0;i<gaps.length();i++)ui.paragraph(intro,gaps.optString(i));
            ui.muted(intro,"这是本机对关键用词和周预算的初查。修订时会将缺项发给 AI。");
        }
        JSONObject review=o(p,"evaluation");
        if(review.length()>0){
            ui.heading(intro,"全部做完仍可能遇到的问题");
            ui.paragraph(intro,s(review,"counterexample"));
            JSONArray checks=a(review,"checks");
            for(int j=0;j<checks.length();j++){
                JSONObject check=at(checks,j);
                ui.label(intro,s(check,"status")+" · "+s(check,"condition")+" "+Fusion.joinIds(a(check,"actionIds")));
                ui.paragraph(intro,s(check,"reason"));ui.muted(intro,s(check,"fix"));
            }
        }
        if(GoalPlan.current(goal,p))ui.btn(intro,review.length()==0?"AI 反向核验 · 还缺什么？":"重新核验必要条件",false,()->
            ui.runAi(ui.general(),"核对必要条件与失败风险",GoalPlan.auditPrompt(goal,p),result->{
                ui.traits.write(p,"evaluation",GoalPlan.audit(p,result));detail(goal,p,draft);
            }));
        if(!GoalPlan.current(goal,p))ui.muted(intro,"目标条件已经改变，请按新条件重新制定。");
        ui.btn(intro,"补充信息并修订",false,()->form(goal));
        if(!draft&&GoalPlan.current(goal,p))launchers(intro,goal,p);
        JSONArray milestones=a(p,"milestones"),actions=a(p,"actions");
        Set<String> done=GoalPlan.done(goal,p);
        for(int i=0;i<milestones.length();i++){
            JSONObject m=at(milestones,i);LinearLayout group=ui.card();
            ui.label(group,"里程碑 "+(i+1)+" · "+s(m,"period"));
            ui.heading(group,s(m,"title"));ui.muted(group,"开始前 · "+s(m,"requires"));
            for(int k=m.optInt("start");k<=m.optInt("end");k++){
                JSONObject task=at(actions,k);ui.gap(group,10);
                task(group,task,done.contains(s(task,"id")));
            }
            ui.label(group,"过关条件");ui.paragraph(group,s(m,"gate"));
        }
        if(draft&&GoalPlan.current(goal,p)){
            LinearLayout end=ui.card();
            ui.muted(end,"采用后按本计划的独立行动计算进度。以前的旅程、证据和历史版本会保留。");
            CheckBox check=gaps.length()+review.optInt("issues")>0?ui.check(end,"我已逐项核实上面的复查提示，计划适用于我的情况",false):null;
            ui.btn(end,"采用计划",true,()->ui.perform(()->{
                if(check!=null&&!check.isChecked()){ui.toast("请先核实待复查项，或让 AI 修订");return;}
                JSONObject before=copy(goal);
                try{
                    if(goal.has("plan")){
                        JSONArray versions=a(goal,"planHistory");versions.put(o(goal,"plan"));put(goal,"planHistory",versions);
                    }
                    put(goal,"plan",p);goal.remove("proposal");put(o(goal,"params"),"emotion",s(o(p,"inputs"),"emotion"));
                    ui.save();
                }catch(RuntimeException failure){
                    goal.remove("plan");goal.remove("planHistory");for(Iterator<String> it=before.keys();it.hasNext();){String k=it.next();put(goal,k,before.opt(k));}
                    throw failure;
                }
                detail(goal,p,false);
            }));
            ui.btn(end,"暂存草案，回到目标",false,()->ui.goalDetail(goal));
        }else if(!draft&&GoalPlan.current(goal,p))launchers(ui.card(),goal,p);
    }
    void launchers(LinearLayout l,JSONObject g,JSONObject p){
        JSONObject x=latest(g,p);
        if(x!=null)ui.btn(l,"查看或继续最近旅程",true,()->ui.openSession(x));
        ui.btn(l,x==null?"把整份计划融入角色过程":"按本计划新建另一段旅程",x==null,()->ui.configure(g,p));
    }
    void task(LinearLayout l,JSONObject a,boolean done){
        ui.label(l,(done?"✓ 已提交  ":"")+s(a,"id")+(s(a,"when").isEmpty()?"":" · "+s(a,"when")));
        ui.paragraph(l,s(a,"action")+(s(a,"how").isEmpty()?"":"\n"+s(a,"how")));
        ui.muted(l,"验收 · "+s(a,"evidence")+"  "+s(a,"doneState"));
        if(!s(a,"fallback").isEmpty())ui.muted(l,"若遇到「"+s(a,"barrier")+"」 · "+s(a,"fallback"));
    }
    CheckBox gate(LinearLayout c,JSONObject x,JSONObject row){
        if(!GoalPlan.detailed(o(x,"path")))return null;
        JSONObject act=Fusion.actionById(ScenePlan.actions(x),s(row,"actionId"));
        ui.label(c,s(act,"milestone")+" · "+s(act,"period"));
        task(c,act,false);
        String gate=s(act,"gate");
        if(gate.isEmpty())return null;
        ui.paragraph(c,"过关条件 · "+gate);
        if(x.optInt("cursor")==ScenePlan.actions(x).length()-1)
            ui.paragraph(c,"最终核验 · "+s(o(x,"path"),"success"));
        return ui.check(c,"已经核实本阶段结果并达到过关条件",false);
    }
}
