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
        return Ai.mappingPrompt(x,goals,start,feedback)+"\n任务要求："+loadRule(o(x,"params"))+
            "。每个映射行另加非空字符串 pace（具体工作量和节奏）、fallback（遇阻后的最小行动）。逐个检查关联目标，仅当同一证据足以满足对应行动时才添加共享项。"+
            "原映射："+a(x,"mapping")+"。反馈时保持已完成阶段，具体修改未完成行动。";
    }
    static JSONArray validate(JSONObject result,JSONObject x,int start){
        JSONArray rows=Domain.validateMapping(result,x,start);
        for(int i=0;i<rows.length();i++){
            JSONObject row=at(rows,i);
            req(row,"pace");req(row,"fallback");
        }
        return rows;
    }
    static String audit(JSONObject x,JSONArray goals,int start,String feedback,JSONArray candidate){
        return draft(x,goals,start,feedback)+"\n本次任务改为审核以下候选映射："+candidate+
            "。逐阶段检查过程机制与行动是否相符、是否保留目标和原行动、证据是否可见、共享是否成立、反馈与节奏是否落实。只有全部成立才通过。只返回 JSON "+
            "{\"checks\":[{\"stageId\":\"S1\",\"pass\":true,\"basis\":\"具体对应依据，或指出问题和改法\"}]}，按候选顺序逐项返回。";
    }
    static String check(JSONArray rows,JSONObject report){
        JSONArray checks=a(report,"checks");bounded(checks,rows.length(),rows.length(),"复核项");
        StringBuilder issues=new StringBuilder();
        for(int i=0;i<rows.length();i++){
            JSONObject row=at(rows,i),item=at(checks,i);
            if(!req(row,"stageId").equals(req(item,"stageId"))||!(item.opt("pass") instanceof Boolean))
                throw new IllegalArgumentException("复核顺序或结论格式错误");
            String basis=req(item,"basis");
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
