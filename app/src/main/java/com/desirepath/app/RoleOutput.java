package com.desirepath.app;

import java.util.Iterator;
import org.json.*;
import static com.desirepath.app.Jsons.*;

/** The expected reply is chosen by the caller, never inferred from a user's template. */
final class RoleOutput {
    final String root;
    final int count;
    final JSONArray actionIds;
    final boolean structured;

    private RoleOutput(String root,int count,JSONArray ids,boolean structured){
        if(count<1)throw new IllegalArgumentException("没有待处理的行动");
        this.root=root;this.count=count;this.actionIds=ids;this.structured=structured;
    }
    static RoleOutput scenes(JSONArray ids){return new RoleOutput("stages",ids.length(),copy(ids),true);}
    static RoleOutput mapping(int count){return new RoleOutput("mapping",count,arr(),true);}
    static RoleOutput audit(int count){return new RoleOutput("checks",count,arr(),true);}
    RoleOutput compatible(){return new RoleOutput(root,count,actionIds,false);}
    boolean scenes(){return "stages".equals(root);}

    static JSONObject fields(String... names){
        JSONObject properties=obj();
        for(String name:names)put(properties,name,obj("type","string"));
        return properties;
    }
    static JSONObject record(JSONObject properties){
        JSONArray required=arr();
        for(Iterator<String> it=properties.keys();it.hasNext();)required.put(it.next());
        return obj("type","object","properties",properties,"additionalProperties",false,"required",required);
    }
    static JSONObject list(JSONObject item){return obj("type","array","items",item);}
    JSONObject format(){
        JSONObject properties=obj(),row;
        if(scenes()){
            row=fields("actionId","title","lead","cue","effect","mechanism","resistance","adjust");
            put(o(row,"actionId"),"enum",copy(actionIds));
            put(row,"analogy",record(fields("sharedTrait","effort","setback","breakthrough","payoff")));
        }else if("mapping".equals(root)){
            row=fields("id","phase","goalPhase","reason","trigger","turn","instruction","evidence","record","adjust","pace","fallback");
            for(String k:new String[]{"stageIds","actionIds"})put(row,k,list(obj("type","string")));
            put(row,"secondary",list(record(fields("goalId","action","reason","evidence"))));
            put(row,"transfers",list(record(fields("actionId","stageId","quote","parallel","ifThen","useStrength","check"))));
        }else{
            row=fields("stageId","basis");put(row,"pass",obj("type","boolean"));
        }
        JSONObject rows=list(record(row));
        put(rows,"minItems",count);put(rows,"maxItems",count);
        put(properties,root,rows);
        if(scenes())put(properties,"relatedWorks",list(record(fields("title","url"))));
        return obj("type","json_schema","name","desirepath_"+root,"schema",record(properties));
    }
}
