package com.desirepath.app;

import java.util.*;
import org.json.*;
import static com.desirepath.app.Jsons.*;

/** A goal-local checkpoint. Persist only the form and validated fields, never a wire request. */
final class PlanDraft {
    static final String KEY="planDraft";
    static final int AUTO_STAGES=6;
    static JSONObject start(JSONObject goal,JSONObject inputs,String feedback,boolean history,boolean stream){
        return obj("goalId",s(goal,"id"),"goalTitle",s(goal,"title"),"details",s(goal,"details"),
            "inputs",copy(inputs),"feedback",feedback,"history",history,"stream",stream);
    }
    static boolean current(JSONObject g,JSONObject draft){
        return s(g,"id").equals(s(draft,"goalId"))&&GoalPlan.current(g,draft);
    }
    static JSONArray groups(JSONObject draft){return a(o(draft,"outline"),"milestones");}
    static int next(JSONObject draft){
        JSONArray groups=groups(draft);
        for(int i=0;i<groups.length();i++)if(a(at(groups,i),"actions").length()==0)return i;
        return groups.length();
    }
    static boolean complete(JSONObject draft){
        int n=groups(draft).length();
        return n>0&&next(draft)==n;
    }
    static String label(JSONObject draft){
        JSONArray groups=groups(draft);
        if(groups.length()==0)return "制定总纲与验收条件";
        int i=next(draft);
        return i==groups.length()?"核对完整计划":"里程碑 "+(i+1)+"/"+groups.length()+" · "+s(at(groups,i),"title");
    }
    static String prompt(JSONObject root,JSONObject g,JSONObject draft){
        if(!current(g,draft))throw new IllegalArgumentException("目标已修改，请按新条件重新制定计划");
        if(complete(draft))throw new IllegalArgumentException("计划已生成完毕");
        JSONObject inputs=o(draft,"inputs");
        if(!draft.has("outline"))
            return GoalPlan.request(root,g,inputs,draft.optBoolean("history")?Planning.history(root,g):arr(),s(draft,"feedback"));
        JSONArray groups=groups(draft),route=arr(),done=arr();
        int index=next(draft);
        for(int i=0;i<groups.length();i++){
            JSONObject stage=at(groups,i);
            route.put(GoalPlan.stage(stage,i+1));
            JSONArray actions=a(stage,"actions");
            for(int j=0;j<actions.length();j++)done.put(s(at(actions,j),"action"));
        }
        JSONObject outline=GoalPlan.header(o(draft,"outline"));
        put(outline,"milestones",route);
        JSONObject data=obj("目标",s(g,"title"),"背景",s(g,"details"),"条件",inputs,"修订要求",s(draft,"feedback"),
            "总纲",outline,"已有行动名",done,"本次里程碑",at(route,index));
        if(index>0){
            JSONArray last=a(at(groups,index-1),"actions");
            put(data,"上阶段交付",s(at(last,last.length()-1),"evidence"));
        }
        String target=index==groups.length()-1?"最后一项必须验证已取得最终成果及凭证，不能停在申请或总结。":"本段末项必须满足本阶段 gate 并交给下一阶段。";
        return "仅展开第 "+(index+1)+" 个里程碑（共 "+groups.length()+" 个），只处理本段范围，保留总纲的顺序、时间预算、核验条件和失败分支。"+
            "给出本段全部必要行动，每项一个独立交付，名称用不同的简短动宾短语，不能重复已有行动。写清输入和照做的具体步骤、时长频率、通过证据、阻碍及补救重测。"+
            "长周期用一轮范例并写清逐轮变化及停止条件。moment 按任务性质从"+Arrays.toString(GoalPlan.INTENTS)+"选。"+
            target+GoalPlan.guidance(g,GoalPlan.type(g,inputs))+"以上为全程要求，此次仅落实属于本阶段的部分。"+
            Traits.pathContext(root,g)+"\n用户数据："+data+
            "\n只返回本段的紧凑 JSON，各必填字段用非空短句。{\"milestoneIndex\":"+(index+1)+",\"actions\":[{\"action\":\"唯一动作短语\",\"how\":\"操作步骤\",\"when\":\"时段、时长、频率\",\"evidence\":\"成果短名\",\"doneState\":\"可观察的通过标准\",\"barrier\":\"具体阻碍\",\"fallback\":\"怎样补救和重测\",\"capability\":\"所用能力\",\"moment\":\"准备\"}]}";
    }
    static void actions(JSONObject draft,JSONObject result){
        int i=next(draft);
        if(result.has("milestoneIndex")&&result.optInt("milestoneIndex")!=i+1)
            throw new IllegalArgumentException("返回的里程碑编号不符");
        JSONArray raw=a(result,"actions"),tasks=arr(),groups=groups(draft);
        if(raw.length()==0)throw new IllegalArgumentException("里程碑 "+(i+1)+" 缺少 actions");
        Set<String> seen=new HashSet<>();
        for(int m=0;m<i;m++){
            JSONArray prior=a(at(groups,m),"actions");
            for(int j=0;j<prior.length();j++)seen.add(Planning.normalize(s(at(prior,j),"action")));
        }
        for(int j=0;j<raw.length();j++)
            tasks.put(GoalPlan.task(at(raw,j),"里程碑 "+(i+1)+" · 行动 "+(j+1),seen));
        put(at(groups,i),"actions",tasks);
    }
    static JSONObject accept(JSONObject draft,JSONObject result){
        if(complete(draft))throw new IllegalArgumentException("计划已生成完毕");
        JSONObject updated=copy(draft);
        if(draft.has("outline")){
            actions(updated,result);
        }else{
            JSONObject raw=result.optJSONObject("plan")==null?result:o(result,"plan");
            JSONObject outline=GoalPlan.header(raw);
            JSONArray stages=a(raw,"milestones"),clean=arr();
            if(stages.length()==0)throw new IllegalArgumentException("计划没有里程碑");
            for(int i=0;i<stages.length();i++)clean.put(GoalPlan.stage(at(stages,i),i+1));
            put(outline,"milestones",clean);put(updated,"outline",outline);
            // Some models still return complete actions with the outline. Keep the valid prefix.
            for(int i=0;i<stages.length();i++){
                if(a(at(stages,i),"actions").length()==0)break;
                try{actions(updated,at(stages,i));}
                catch(IllegalArgumentException invalid){break;}
            }
        }
        return updated;
    }
    static JSONObject finish(JSONObject goal,JSONObject draft){
        if(!current(goal,draft)||!complete(draft))throw new IllegalArgumentException("计划尚未完成或目标已改变");
        return GoalPlan.compile(o(draft,"outline"),goal,o(draft,"inputs"));
    }
}
