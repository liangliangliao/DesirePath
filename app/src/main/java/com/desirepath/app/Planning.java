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
            if(!s(goal,"id").equals(s(x,"primary"))||x.optInt("cursor")==0)continue;
            JSONObject review=o(x,"review"),path=o(x,"path");
            result.put(obj("strategy",s(path,"title"),"done",x.optInt("cursor"),
                "planned",a(path,"actions").length(),"best",x.optBoolean("best"),
                "effective",s(review,"effective"),"barrier",s(review,"bottleneck"),"next",s(review,"next")));
        }
        return result;
    }
    static String pathRequest(JSONObject g,String emotion,JSONArray history){
        return Ai.pathPrompt(g,emotion)+"\n同目标已执行记录（未完成不代表无效）"+history+
            "。依据已有进度、有效策略及瓶颈，给出互补的下一步路径，避免重复已完成的工作。无记录时说明关键假设。每条路径必须另含 strategy（核心方法）、barrier（关键障碍）、fallback（遇阻时如果…就…）、fit（状态与历史依据），都是非空字符串。";
    }
    static String normalize(String text){
        return text.toLowerCase(Locale.ROOT).replaceAll("[\\p{P}\\s]+","");
    }
    static JSONArray paths(JSONObject response){
        JSONArray paths=Domain.validatePaths(response);
        Set<String> strategies=new HashSet<>(),plans=new HashSet<>();
        for(int i=0;i<paths.length();i++){
            JSONObject path=at(paths,i);
            for(String field:new String[]{"barrier","fallback","fit"})req(path,field);
            String strategy=normalize(req(path,"strategy"));
            Set<String> steps=new TreeSet<>();
            JSONArray actions=a(path,"actions");
            for(int j=0;j<actions.length();j++)steps.add(normalize(req(at(actions,j),"action")));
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
        if(supplied.length()>0){
            Map<String,JSONObject> byId=new HashMap<>();
            for(int i=0;i<supplied.length();i++){
                JSONObject row=at(supplied,i);
                if(byId.put(req(row,"stageId"),row)!=null)throw new IllegalArgumentException("映射阶段重复");
            }
            JSONArray ordered=arr();
            for(int i=start;i<a(x,"process").length();i++){
                JSONObject row=byId.remove(s(at(a(x,"process"),i),"id"));
                if(row==null)throw new IllegalArgumentException("映射缺少阶段 "+(i+1));
                ordered.put(row);
            }
            if(!byId.isEmpty())throw new IllegalArgumentException("存在未知映射阶段");
            result=obj("mapping",ordered);
        }
        JSONArray rows=Domain.validateMapping(result,x,start);
        for(int i=0;i<rows.length();i++){
            JSONObject row=at(rows,i);
            row.remove("auditBasis");row.remove("auditIssue");
            if(s(row,"pace").trim().isEmpty())row.remove("pace");
            if(s(row,"fallback").trim().isEmpty())row.remove("fallback");
        }
        return rows;
    }
    static String audit(JSONObject x,JSONArray goals,int start,String feedback,JSONArray candidate){
        JSONArray pairs=arr();
        for(int i=0;i<candidate.length();i++){
            JSONObject stage=at(a(x,"process"),i+start),row=copy(at(candidate,i));
            row.remove("auditBasis");row.remove("auditIssue");
            pairs.put(obj("stageId",s(stage,"id"),"mechanism",s(stage,"mechanism"),
                "action",at(a(o(x,"path"),"actions"),i+start),"mapping",row));
        }
        return "复核下列对应关系的机制、原行动、可观察证据和共享目标，按顺序返回 JSON "+
            "{\"checks\":[{\"stageId\":\"原编号\",\"pass\":true,\"basis\":\"简短依据或具体改法\"}]}。"+
            "主目标："+s(x,"primary")+" 目标："+goals+" 反馈："+feedback+" 对应关系："+pairs;
    }
    static String check(JSONArray rows,JSONObject report){
        JSONArray checks=a(report,"checks");bounded(checks,rows.length(),rows.length(),"复核项");
        StringBuilder issues=new StringBuilder();
        for(int i=0;i<rows.length();i++){
            JSONObject row=at(rows,i),item=at(checks,i);
            if(!req(row,"stageId").equals(req(item,"stageId"))||!(item.opt("pass") instanceof Boolean))
                throw new IllegalArgumentException("复核顺序或结论格式错误");
            String basis=req(item,"basis");
            row.remove("auditBasis");row.remove("auditIssue");
            if(!item.optBoolean("pass"))put(row,"auditIssue",basis);
            if(!item.optBoolean("pass"))issues.append(s(item,"stageId")).append(" ").append(basis).append("\n");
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
