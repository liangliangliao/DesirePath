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
        return obj("schema",1,"goals",arr(goal("阅读并真正读完一本书","选定一本书，持续阅读、理解、记录，最终读完。",5,defaultParams())),"sessions",arr(),"achievements",arr(),"shareEnabled",false);
    }
    static int progress(JSONObject g){int target=Math.max(1,g.optInt("target",5));return g.optBoolean("achieved")?100:Math.min(99,(int)((long)a(g,"evidence").length()*100/target));}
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
        JSONArray stages=a(result,"stages");bounded(stages,count,count,"过程阶段");
        for(int i=0;i<count;i++){JSONObject s=at(stages,i);req(s,"title");req(s,"narrative");req(s,"mechanism");put(s,"id","S"+(i+1));}
        return stages;
    }
    static JSONArray validateMapping(JSONObject response,JSONObject session,int start){
        JSONArray rows=a(response,"mapping"), stages=a(session,"process"), actions=a(o(session,"path"),"actions");
        bounded(rows,stages.length()-start,stages.length()-start,"映射");
        Set<String> usedActions=new HashSet<>();
        for(int i=0;i<start;i++) usedActions.add(s(at(a(session,"mapping"),i),"actionId"));
        for(int i=0;i<rows.length();i++){
            JSONObject row=at(rows,i);
            if(!s(at(stages,i+start),"id").equals(req(row,"stageId")))throw new IllegalArgumentException("阶段顺序或 ID 错误");
            String actionId=req(row,"actionId");
            if(!s(at(actions,i+start),"id").equals(actionId)||!usedActions.add(actionId))throw new IllegalArgumentException("主目标行动必须精确一对一，不可重复");
            req(row,"reason");req(row,"instruction");req(row,"evidence");
            JSONArray secondary=a(row,"secondary");
            Set<String> usedGoals=new HashSet<>();
            for(int j=0;j<secondary.length();j++){
                JSONObject item=at(secondary,j);String gid=req(item,"goalId");
                if(gid.equals(s(session,"primary"))||!contains(a(session,"links"),gid)||!usedGoals.add(gid))throw new IllegalArgumentException("次要目标关联无效");
                req(item,"action");req(item,"reason");req(item,"evidence");
            }
            put(row,"secondary",secondary);
        }return rows;
    }
    static JSONObject session(JSONObject goal,JSONObject path,JSONObject params,JSONArray links){
        return obj("id",id(),"primary",s(goal,"id"),"goalTitle",s(goal,"title"),"links",copy(links),"path",copy(path),"params",copy(params),"process",arr(),"mapping",arr(),"cursor",0,"logs",arr(),"adjustments",arr(),"status","draft","created",System.currentTimeMillis());
    }
    static void addEvidence(JSONObject goal,String session,String stage,String action,String note){
        JSONArray evidence=a(goal,"evidence");String key=session+":"+stage;
        for(int i=0;i<evidence.length();i++)if(key.equals(s(at(evidence,i),"key")))return;
        evidence.put(obj("key",key,"sessionId",session,"stageId",stage,"action",action,"note",note,"time",System.currentTimeMillis()));
        put(goal,"evidence",evidence);
    }
    static void completeStage(JSONObject root,JSONObject session,String note,Set<String> confirmedSecondary){
        if(!"active".equals(s(session,"status")))throw new IllegalStateException("请先开始或继续执行。");
        if(note.trim().isEmpty())throw new IllegalArgumentException("请记录真实行动证据");
        int cursor=session.optInt("cursor");JSONArray rows=a(session,"mapping"); JSONObject row=at(rows,cursor);
        JSONObject primary=find(a(root,"goals"),s(session,"primary"));
        if(primary==null)throw new IllegalStateException("主目标不存在");
        String stage=s(row,"stageId"),sid=s(session,"id");
        addEvidence(primary,sid,stage,s(row,"instruction"),note);
        JSONArray linked=arr();
        JSONArray secondary=a(row,"secondary");
        for(int i=0;i<secondary.length();i++){
            JSONObject link=at(secondary,i);String gid=s(link,"goalId");
            if(confirmedSecondary.contains(gid)){
                JSONObject goal=find(a(root,"goals"),gid);
                if(goal!=null){addEvidence(goal,sid,stage,s(link,"action"),note);linked.put(gid);}
            }
        }
        a(session,"logs").put(obj("stageId",stage,"actionId",s(row,"actionId"),"instruction",s(row,"instruction"),"note",note,"secondary",linked,"time",System.currentTimeMillis()));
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
