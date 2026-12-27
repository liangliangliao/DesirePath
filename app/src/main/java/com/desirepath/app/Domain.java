package com.desirepath.app;

import org.json.*;
import java.util.*;
import static com.desirepath.app.Jsons.*;

final class Domain {
    static JSONObject defaultParams(){
        return obj("scene","","extraRequirements","","role","JULIA","identity","虚构成年角色","types",arr("温柔"),"foreplay","中","positions",3,"positionNames","","variety",arr(),"initiative","均衡","resistance","中","difficulty","普通","emotion","未选择");
    }
    static JSONObject goal(String title,String details,int target,JSONObject params){
        return obj("id",id(),"title",title,"details",details,"target",target,"evidence",arr(),"paths",arr(),"params",copy(params),"recentPath","","created",System.currentTimeMillis(),"achieved",false);
    }
    static JSONObject initial(){
        return obj("schema",Fusion.SCHEMA,"goals",arr(goal("阅读并真正读完一本书","选定一本书，持续阅读、理解、记录，最终读完。",5,defaultParams())),"sessions",arr(),"achievements",arr(),"shareEnabled",false);
    }
    static int progress(JSONObject g){
        if(g.optBoolean("achieved"))return 100;
        JSONObject plan=o(g,"plan");
        int count=GoalPlan.detailed(plan)?GoalPlan.done(g,plan).size():a(g,"evidence").length();
        int total=GoalPlan.detailed(plan)?a(plan,"actions").length():g.optInt("target",5);
        return Math.min(99,(int)((long)count*100/Math.max(1,total)));
    }
    static String goalState(JSONObject g){return g.optBoolean("achieved")?"已达成":a(g,"evidence").length()>0?"进行中":"待开始";}
    static JSONArray validatePaths(JSONObject result){
        JSONArray paths=a(result,"paths"); bounded(paths,3,5,"路径");
        Set<String> titles=new HashSet<>();
        for(int i=0;i<paths.length();i++){
            JSONObject p=at(paths,i);
            if(!titles.add(req(p,"title")))throw new IllegalArgumentException("路径名称重复");
            req(p,"reason"); req(p,"tradeoff");req(p,"success");
            put(p,"id",id());
            JSONArray steps=a(p,"actions");bounded(steps,3,12,"现实行动");
            for(int j=0;j<steps.length();j++){JSONObject x=at(steps,j);req(x,"action");req(x,"evidence");put(x,"id","A"+(j+1));}
        }return paths;
    }
    static JSONArray validateProcess(JSONObject result,int count){
        JSONArray actions=arr();
        for(int i=0;i<count;i++)actions.put(obj("id","A"+(i+1),"action","行动"+(i+1),"evidence","证据"+(i+1),"barrier","障碍"+(i+1),"capability","能力"+(i+1),"doneState","完成"+(i+1)));
        return validateProcess(result,actions);
    }
    static JSONArray validateProcess(JSONObject result,JSONArray actions){
        JSONArray stages=a(result,"stages");
        boolean grouped=false;
        for(int i=0;i<stages.length();i++)if(Fusion.ids(at(stages,i),"actionIds","actionId").length()>0)grouped=true;
        if(!grouped&&stages.length()==actions.length()){
            bounded(stages,actions.length(),actions.length(),"过程阶段");
            for(int i=0;i<actions.length();i++){
                JSONObject s=at(stages,i);req(s,"title");req(s,"narrative");req(s,"mechanism");
                put(s,"id","S"+(i+1));put(s,"actionIds",arr(s(at(actions,i),"id")));put(s,"actionId",s(at(actions,i),"id"));
            }
            Fusion.fillStageProgress(stages,actions);
            for(int i=0;i<stages.length();i++)Fusion.fillAnalogy(at(stages,i));
            return stages;
        }
        return Fusion.validateStages(result,actions);
    }
    static JSONArray validateMapping(JSONObject response,JSONObject session,int start){
        JSONArray rows=a(response,"mapping");
        boolean modern=false;
        for(int i=0;i<rows.length();i++){
            JSONObject row=at(rows,i);
            if(row.has("trigger")||row.has("actionIds")||row.has("stageIds"))modern=true;
        }
        if(!modern){
            JSONArray stages=a(session,"process"), actions=a(o(session,"path"),"actions");
            bounded(rows,stages.length()-start,stages.length()-start,"映射");
            Set<String> usedActions=new HashSet<>();
            for(int i=0;i<start;i++) usedActions.add(s(at(a(session,"mapping"),i),"actionId"));
            for(int i=0;i<rows.length();i++){
                JSONObject row=at(rows,i);
                if(!s(at(stages,i+start),"id").equals(req(row,"stageId")))throw new IllegalArgumentException("阶段顺序或 ID 错误");
                String actionId=req(row,"actionId");
                if(i+start>=actions.length()||!s(at(actions,i+start),"id").equals(actionId)||!usedActions.add(actionId))throw new IllegalArgumentException("主目标行动必须精确一对一，不可重复");
                req(row,"reason");req(row,"instruction");req(row,"evidence");
                JSONArray secondary=a(row,"secondary");
                Set<String> usedGoals=new HashSet<>();
                for(int j=0;j<secondary.length();j++){
                    JSONObject item=at(secondary,j);String gid=req(item,"goalId");
                    if(gid.equals(s(session,"primary"))||!contains(a(session,"links"),gid)||!usedGoals.add(gid))throw new IllegalArgumentException("次要目标关联无效");
                    req(item,"action");req(item,"reason");req(item,"evidence");
                }
                put(row,"secondary",secondary);
                Fusion.fillMappingRow(row,session,i+start);
            }
            return rows;
        }
        return Fusion.validateMapping(response,session,start);
    }
    static JSONObject session(JSONObject goal,JSONObject path,JSONObject params,JSONArray links){
        Fusion.fillPath(path);
        return obj("id",id(),"primary",s(goal,"id"),"goalTitle",s(goal,"title"),"links",copy(links),"path",copy(path),"params",copy(params),"process",arr(),"mapping",arr(),"processHistory",arr(),"mappingHistory",arr(),"cursor",0,"logs",arr(),"adjustments",arr(),"status","draft","created",System.currentTimeMillis());
    }
    static void addEvidence(JSONObject goal,String session,String stage,String action,String note){
        addEvidence(goal,session,stage,stage,action,note);
    }
    static void addEvidence(JSONObject goal,String session,String keyPart,String stage,String action,String note){
        JSONArray evidence=a(goal,"evidence");String key=session+":"+keyPart;
        for(int i=0;i<evidence.length();i++)if(key.equals(s(at(evidence,i),"key")))return;
        evidence.put(obj("key",key,"sessionId",session,"stageId",stage,"action",action,"note",note,"time",System.currentTimeMillis()));
        put(goal,"evidence",evidence);
    }
    static void completeStage(JSONObject root,JSONObject session,String note,Set<String> confirmedSecondary){
        completeStage(root,session,note,confirmedSecondary,false);
    }
    static void completeStage(JSONObject root,JSONObject session,String note,Set<String> confirmedSecondary,boolean gatePassed){
        if(!"active".equals(s(session,"status")))throw new IllegalStateException("请先开始或继续执行。");
        if(note.trim().isEmpty())throw new IllegalArgumentException("请记录真实行动证据");
        int cursor=session.optInt("cursor");JSONArray rows=a(session,"mapping"); JSONObject row=at(rows,cursor);
        JSONObject primary=find(a(root,"goals"),s(session,"primary"));
        if(primary==null)throw new IllegalStateException("主目标不存在");
        if(ScenePlan.enabled(session)){
            ScenePlan.verify(session,a(session,"process"));
            JSONObject step=at(ScenePlan.actions(session),cursor);
            if(!s(step,"id").equals(s(row,"actionId"))||!s(at(a(session,"process"),cursor),"id").equals(s(row,"stageId"))||
                !Fusion.same(Fusion.ids(row,"actionIds","actionId"),arr(s(step,"id")))||
                !Fusion.same(Fusion.ids(row,"stageIds","stageId"),arr(s(row,"stageId"))))
                throw new IllegalArgumentException("当前映射与计划不匹配，请先恢复正确版本");
            if(step.has("gate")&&!gatePassed)throw new IllegalArgumentException("请先核实里程碑条件。还没达标时可以按补救方案重试。");
        }
        Fusion.fillMappingRow(row,session,cursor);
        JSONArray stageIds=Fusion.ids(row,"stageIds","stageId"),actionIds=Fusion.ids(row,"actionIds","actionId");
        String stage=stageIds.optString(0),sid=s(session,"id"),group=s(row,"id").isEmpty()?"G"+(cursor+1):s(row,"id");
        JSONArray actions=Fusion.actionsOf(session,row);
        for(int i=0;i<actions.length();i++){
            JSONObject action=at(actions,i);
            String keyPart=actionIds.length()==1&&stageIds.length()==1?stage:group+":"+s(action,"id");
            addEvidence(primary,sid,keyPart,stage,s(row,"instruction")+" · "+s(action,"action"),note);
            if(ScenePlan.enabled(session))GoalPlan.credit(primary,sid+":"+keyPart,o(session,"path"),s(action,"id"));
        }
        JSONArray linked=arr();
        JSONArray secondary=a(row,"secondary");
        for(int i=0;i<secondary.length();i++){
            JSONObject link=at(secondary,i);String gid=s(link,"goalId");
            if(confirmedSecondary.contains(gid)){
                JSONObject goal=find(a(root,"goals"),gid);
                if(goal!=null){addEvidence(goal,sid,stage,stage,s(link,"action"),note);linked.put(gid);}
            }
        }
        a(session,"logs").put(obj("stageId",stage,"stageIds",copy(stageIds),"actionId",actionIds.optString(0),"actionIds",copy(actionIds),
            "groupId",group,"instruction",s(row,"instruction"),"trigger",s(row,"trigger"),"turn",s(row,"turn"),
            "record",s(row,"record"),"note",note,"secondary",linked,"time",System.currentTimeMillis()));
        if(ScenePlan.enabled(session)&&gatePassed)put(at(a(session,"logs"),a(session,"logs").length()-1),"gatePassed",true);
        put(session,"cursor",cursor+1);
        if(cursor+1==rows.length()){put(session,"status","completed");put(session,"completed",System.currentTimeMillis());}
        achievements(root);
    }
    static void achievements(JSONObject root){
        JSONArray award=a(root,"achievements"), sessions=a(root,"sessions"),goals=a(root,"goals");
        int steps=0,completed=0;boolean shared=false,challenge=false,reviewed=false,achieved=false;
        for(int i=0;i<goals.length();i++){JSONObject g=at(goals,i);steps+=a(g,"evidence").length();achieved|=g.optBoolean("achieved");}
        for(int i=0;i<sessions.length();i++){
            JSONObject x=at(sessions,i);if("completed".equals(s(x,"status"))){completed++;challenge|=!"普通".equals(s(o(x,"params"),"difficulty"));}
            reviewed|=x.optJSONObject("review")!=null;
            for(int j=0;j<a(x,"logs").length();j++)shared|=a(at(a(x,"logs"),j),"secondary").length()>0;
        }
        unlock(award,"第一步",steps>0);unlock(award,"持续行动",steps>=10);unlock(award,"完整旅程",completed>0);unlock(award,"多目标协同",shared);unlock(award,"挑战突破",challenge);unlock(award,"经验复盘",reviewed);unlock(award,"目标达成",achieved);
    }
    static void unlock(JSONArray a,String name,boolean ok){if(ok&&!contains(a,name))a.put(name);}
    static JSONObject validateReview(JSONObject r){req(r,"summary");req(r,"effective");req(r,"bottleneck");req(r,"next");return r;}
}
