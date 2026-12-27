package com.desirepath.app;

import java.util.*;
import org.json.*;
import static com.desirepath.app.Jsons.*;

final class Planning {
    // Deliberately exclude raw notes, narratives and mapping history from general planning.
    static JSONArray history(JSONObject root,JSONObject goal){
        JSONArray result=arr(),sessions=a(root,"sessions");
        for(int i=sessions.length()-1;i>=0&&result.length()<5;i--){
            JSONObject x=at(sessions,i);
            if(!s(goal,"id").equals(s(x,"primary"))||(x.optInt("cursor")==0&&(!goal.optBoolean("personal",true)||a(x,"trials").length()==0)))continue;
            JSONObject review=o(x,"review"),path=o(x,"path");
            JSONObject summary=obj("strategy",s(path,"title"),"done",x.optInt("cursor"),
                "planned",Fusion.plannedSteps(x),"best",x.optBoolean("best"),
                "effective",s(review,"effective"),"barrier",s(review,"bottleneck"),"next",s(review,"next"));
            if(goal.optBoolean("personal",true)&&a(x,"trials").length()>0)put(summary,"methodTrials",Traits.reports(x,3));
            result.put(summary);
        }
        return result;
    }
    static String normalize(String text){
        return text.toLowerCase(Locale.ROOT).replaceAll("[\\p{P}\\s]+","");
    }
    static JSONArray paths(JSONObject response){
        JSONArray raw=a(response,"paths");
        for(int i=0;i<raw.length();i++){
            JSONArray actions=a(at(raw,i),"actions");
            for(int j=0;j<actions.length();j++)Fusion.requireMechanisms(at(actions,j));
        }
        JSONArray paths=Domain.validatePaths(response);
        Set<String> strategies=new HashSet<>(),plans=new HashSet<>();
        for(int i=0;i<paths.length();i++){
            JSONObject path=at(paths,i);
            for(String field:new String[]{"barrier","fallback","fit"})req(path,field);
            String strategy=normalize(req(path,"strategy"));
            Set<String> steps=new TreeSet<>();
            JSONArray actions=a(path,"actions");
            for(int j=0;j<actions.length();j++){
                JSONObject action=at(actions,j);
                Fusion.requireMechanisms(action);
                steps.add(normalize(req(action,"action")));
            }
            if(strategy.isEmpty()||!strategies.add(strategy)||!plans.add(steps.toString()))
                throw new IllegalArgumentException("存在重复策略或相同行动组合，请重新推理");
        }
        return paths;
    }
    static String loadRule(JSONObject params){
        String level=s(params,"difficulty"),mood=s(params,"emotion");
        String rule="极限".equals(level)?"增加迁移应用和独立验证，保留可退出的最低行动":
            "挑战".equals(level)?"加入一次独立检查和纠错":"优先一个可立即执行的小步骤";
        if("疲惫".equals(mood)||"焦虑".equals(mood)||"抵触".equals(mood)||"低落".equals(mood))
            rule+="，降低起步负担，允许拆分和休息";
        return rule;
    }
    static String draft(JSONObject x,JSONArray goals,int start,String feedback){
        return Ai.mappingPrompt(x,goals,start,feedback);
    }
    static JSONArray validate(JSONObject result,JSONObject x,int start){
        JSONArray supplied=a(result,"mapping");
        if(ScenePlan.enabled(x))ScenePlan.verify(x,a(x,"process"));
        JSONArray beats=Fusion.remainingBeats(x,start);
        if(supplied.length()>0){
            Map<String,JSONObject> byId=new HashMap<>();
            for(int i=0;i<supplied.length();i++){
                JSONObject row=at(supplied,i);
                String key=Fusion.normalizeGroupId(s(row,"id"));
                if(key.isEmpty())key=Fusion.resolveStageId(a(x,"process"),s(row,"stageId"));
                if(key.isEmpty())key=req(row,"stageId");
                if(byId.put(key,row)!=null)throw new IllegalArgumentException("映射阶段重复");
            }
            JSONArray ordered=arr();
            for(int i=0;i<beats.length();i++){
                JSONObject beat=at(beats,i);
                JSONObject row=byId.remove(Fusion.normalizeGroupId(s(beat,"id")));
                if(row==null)row=byId.remove(s(beat,"stageId"));
                if(row==null)throw new IllegalArgumentException("映射缺少分组 "+s(beat,"id"));
                if(ScenePlan.enabled(x)){
                    if(!Fusion.same(Fusion.ids(row,"actionIds","actionId"),a(beat,"actionIds"))||
                       !Fusion.same(Fusion.ids(row,"stageIds","stageId"),a(beat,"stageIds")))
                        throw new IllegalArgumentException("对应编号不符，已保留原映射 · "+s(beat,"id"));
                    JSONObject stage=Fusion.stageById(a(x,"process"),s(beat,"stageId"));
                    JSONObject action=Fusion.actionById(ScenePlan.actions(x),s(beat,"actionId"));
                    if(!s(row,"trigger").contains(s(stage,"cue"))||!s(row,"instruction").contains(s(action,"action")))
                        throw new IllegalArgumentException("缺少正文原句或计划行动，已保留原映射 · "+s(beat,"id"));
                    put(row,"cue",s(stage,"cue"));
                }
                ordered.put(row);
            }
            if(!byId.isEmpty())throw new IllegalArgumentException("存在未知映射阶段");
            result=obj("mapping",ordered);
        }
        JSONArray rows=Fusion.validateMapping(result,x,start);
        for(int i=0;i<rows.length();i++){
            JSONObject row=at(rows,i);
            Traits.bind(x,row);
            row.remove("auditBasis");row.remove("auditIssue");
            if(s(row,"pace").trim().isEmpty())row.remove("pace");
            if(s(row,"fallback").trim().isEmpty())row.remove("fallback");
        }
        Fusion.semanticCheck(x,rows);
        return rows;
    }
    static String audit(JSONObject x,JSONArray goals,int start,String feedback,JSONArray candidate){
        JSONArray pairs=arr(),actions=a(o(x,"path"),"actions"),stages=a(x,"process");
        for(int i=0;i<candidate.length();i++){
            JSONObject row=copy(at(candidate,i));
            row.remove("auditBasis");row.remove("auditIssue");
            JSONArray pairedActions=Fusion.actionsOf(x,row),pairedStages=Fusion.stagesOf(x,row);
            JSONArray others=arr();
            JSONArray pairedIds=Fusion.ids(row,"actionIds","actionId");
            for(int k=0;k<actions.length();k++)if(!contains(pairedIds,s(at(actions,k),"id")))others.put(at(actions,k));
            pairs.put(obj("groupId",s(row,"id"),"stageIds",Fusion.ids(row,"stageIds","stageId"),
                "actionIds",pairedIds,"stages",pairedStages,"actions",pairedActions,
                "otherActions",others,"mapping",row));
        }
        return "复核下列对应关系是否真正绑定机制，而不是按位置粘贴。对每一组做反事实判断：若把该阶段改配到 otherActions 中的另一行动，当前 reason、trigger、turn、instruction 是否仍然说得通？若仍然成立，则 pass=false，并给出必须改写的具体机制差异。若有 transfers，检查场景中有效的调整是否能用于该具体行动、优势是否真的派上用场、验证信号能否观察。区分本地预案与已引用片段。同时检查 trigger 是否指出阶段中的具体时刻，turn 是否指出场景转折，record 是否说明事后如何记录证据，phase 是否沿前戏到余韵向前，adjust 是否说明遇到同一阻力时如何在现实中调整。按顺序返回 JSON "+
            "{\"checks\":[{\"stageId\":\"原编号或分组编号\",\"pass\":true,\"basis\":\"简短依据或具体改法\"}]}。"+
            "主目标："+s(x,"primary")+" 目标："+goals+" 反馈："+feedback+" 全部行动："+Fusion.actionsBrief(actions)+
            " 过程阶段："+stages+" 对应关系："+pairs;
    }
    static String check(JSONArray rows,JSONObject report){
        JSONArray checks=a(report,"checks");bounded(checks,rows.length(),rows.length(),"复核项");
        StringBuilder issues=new StringBuilder();
        for(int i=0;i<rows.length();i++){
            JSONObject row=at(rows,i),item=at(checks,i);
            String expected=s(row,"id").isEmpty()?req(row,"stageId"):s(row,"id");
            String got=req(item,"stageId");
            if(!(expected.equals(got)||req(row,"stageId").equals(got))||!(item.opt("pass") instanceof Boolean))
                throw new IllegalArgumentException("复核顺序或结论格式错误");
            String basis=req(item,"basis");
            row.remove("auditBasis");row.remove("auditIssue");
            if(!item.optBoolean("pass"))put(row,"auditIssue",basis);
            if(!item.optBoolean("pass"))issues.append(got).append(" ").append(basis).append("\n");
            else put(row,"auditBasis",basis);
        }
        return issues.toString();
    }
    static JSONArray merged(JSONObject x,int start,JSONArray rows){
        JSONArray merged=arr();
        for(int i=0;i<start;i++)merged.put(at(a(x,"mapping"),i));
        for(int i=0;i<rows.length();i++)merged.put(at(rows,i));
        return merged;
    }
}
