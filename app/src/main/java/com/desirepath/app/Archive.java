package com.desirepath.app;

import org.json.*;
import static com.desirepath.app.Jsons.*;

final class Archive {
    static JSONArray processHistory(JSONObject session){
        JSONArray history=session.optJSONArray("processHistory");
        if(history==null){history=arr();put(session,"processHistory",history);}
        return history;
    }
    static JSONArray mappingHistory(JSONObject session){
        JSONArray history=session.optJSONArray("mappingHistory");
        if(history==null){history=arr();put(session,"mappingHistory",history);}
        return history;
    }
    static String recordProcess(JSONObject session,String reason){
        return recordProcess(session,reason,System.currentTimeMillis());
    }
    static String recordProcess(JSONObject session,String reason,long time){
        JSONArray process=a(session,"process");
        if(process.length()==0)return s(session,"processId");
        JSONArray history=processHistory(session);
        String id="P"+(history.length()+1);
        JSONObject row=obj("id",id,"kind","process","reason",reason,"time",time,"process",copy(process));
        Works.copyOnto(row,session);
        if(session.has("personalPlan"))put(row,"personalPlan",copy(a(session,"personalPlan")));
        if(!s(session,"processProviderUsed").isEmpty())put(row,"provider",s(session,"processProviderUsed"));
        history.put(row);
        put(session,"processId",id);
        return id;
    }
    static String recordMapping(JSONObject session,String reason){
        return recordMapping(session,reason,System.currentTimeMillis());
    }
    static String recordMapping(JSONObject session,String reason,long time){
        JSONArray mapping=a(session,"mapping");
        if(mapping.length()==0)return "";
        JSONArray history=mappingHistory(session);
        String id="M"+(history.length()+1);
        String processId=s(session,"processId");
        JSONObject row=obj("id",id,"kind","mapping","reason",reason,"time",time,
            "mapping",copy(mapping),"process",copy(a(session,"process")));
        Works.copyOnto(row,session);
        if(session.has("personalPlan"))put(row,"personalPlan",copy(a(session,"personalPlan")));
        if(!s(session,"mappingProviderUsed").isEmpty())put(row,"provider",s(session,"mappingProviderUsed"));
        else if(!s(session,"processProviderUsed").isEmpty())put(row,"provider",s(session,"processProviderUsed"));
        if(!processId.isEmpty()){
            put(row,"processId",processId);
            put(session,"mappingProcessId",processId);
        }
        history.put(row);
        put(session,"mappingId",id);
        return id;
    }
    static void migrate(JSONObject session){
        JSONArray processes=processHistory(session);
        JSONArray mappings=mappingHistory(session);
        long created=session.optLong("created",System.currentTimeMillis());
        if(processes.length()==0&&a(session,"process").length()>0)
            recordProcess(session,"migrated",created);
        else if(processes.length()>0&&s(session,"processId").isEmpty())
            put(session,"processId",s(at(processes,processes.length()-1),"id"));
        JSONArray adjustments=a(session,"adjustments");
        if(mappings.length()==0){
            for(int i=0;i<adjustments.length();i++){
                JSONObject change=at(adjustments,i);
                JSONArray previous=a(change,"previous");
                if(previous.length()>0)appendMigratedMapping(session,previous,"migrated-adjustment-before",change.optLong("time",created));
                JSONArray revised=rebuild(previous,change.optInt("cursor"),a(change,"revised"));
                if(revised.length()>0)appendMigratedMapping(session,revised,"migrated-adjustment-after",change.optLong("time",created));
            }
        }
        if(a(session,"mapping").length()>0){
            JSONArray history=mappingHistory(session);
            boolean same=false;
            if(history.length()>0){
                JSONArray last=a(at(history,history.length()-1),"mapping");
                same=last.toString().equals(a(session,"mapping").toString());
            }
            if(!same)recordMapping(session,"migrated",created);
            else if(s(session,"mappingId").isEmpty())
                put(session,"mappingId",s(at(history,history.length()-1),"id"));
        }
        put(session,"processHistory",processHistory(session));
        put(session,"mappingHistory",mappingHistory(session));
        fillHistoryAnalogies(processHistory(session));
        fillHistoryAnalogies(mappingHistory(session));
    }
    static void fillHistoryAnalogies(JSONArray history){
        for(int i=0;i<history.length();i++){
            JSONObject record=at(history,i);
            JSONArray process=a(record,"process");
            for(int j=0;j<process.length();j++)Fusion.fillAnalogy(at(process,j));
            JSONArray mapping=a(record,"mapping");
            for(int j=0;j<mapping.length();j++)Fusion.fillAnalogy(at(mapping,j));
        }
    }
    static void appendMigratedMapping(JSONObject session,JSONArray mapping,String reason,long time){
        JSONArray history=mappingHistory(session);
        if(history.length()>0&&a(at(history,history.length()-1),"mapping").toString().equals(mapping.toString()))return;
        JSONObject current=copy(session);
        put(current,"mapping",copy(mapping));
        recordMapping(current,reason,time);
        put(session,"mappingHistory",a(current,"mappingHistory"));
        if(!s(current,"mappingId").isEmpty())put(session,"mappingId",s(current,"mappingId"));
    }
    static JSONArray rebuild(JSONArray previous,int start,JSONArray revised){
        JSONArray merged=arr();
        int keep=Math.max(0,Math.min(start,previous.length()));
        for(int i=0;i<keep;i++)merged.put(copy(at(previous,i)));
        for(int i=0;i<revised.length();i++)merged.put(copy(at(revised,i)));
        return merged;
    }
    static JSONObject findProcess(JSONObject session,String processId){
        JSONArray history=processHistory(session);
        for(int i=0;i<history.length();i++)if(processId.equals(s(at(history,i),"id")))return at(history,i);
        return null;
    }
    static String reasonLabel(String reason){
        if("rewrite".equals(reason))return "调整单段切入时机";
        if("generate".equals(reason))return "首次生成";
        if("regenerate".equals(reason))return "重新生成";
        if("map".equals(reason))return "首次映射";
        if("remap".equals(reason))return "重新映射";
        if("feedback".equals(reason))return "反馈修订";
        if("audit".equals(reason))return "复核写回";
        if("audit-revise".equals(reason))return "按复核建议修订";
        if("migrated".equals(reason))return "迁移保存的当前内容";
        if("migrated-adjustment-before".equals(reason))return "迁移的调整前映射";
        if("migrated-adjustment-after".equals(reason))return "迁移的调整后映射";
        if("before-restore".equals(reason))return "恢复前保存的当前版本";
        if("restore".equals(reason))return "从历史恢复";
        return reason;
    }
    static void snapshotCurrent(JSONObject session){
        JSONArray processes=processHistory(session);
        if(a(session,"process").length()>0){
            boolean same=processes.length()>0&&a(at(processes,processes.length()-1),"process").toString().equals(a(session,"process").toString())&&Works.same(at(processes,processes.length()-1),session);
            if(!same)recordProcess(session,"before-restore");
        }
        JSONArray mappings=mappingHistory(session);
        if(a(session,"mapping").length()>0){
            boolean same=mappings.length()>0&&a(at(mappings,mappings.length()-1),"mapping").toString().equals(a(session,"mapping").toString());
            if(!same)recordMapping(session,"before-restore");
        }
    }
    static boolean mappingMatchesProcess(JSONObject session){
        JSONArray mapping=a(session,"mapping"),process=a(session,"process");
        if(mapping.length()==0)return true;
        if(process.length()==0)return false;
        String processId=s(session,"processId");
        String mappingProcess=s(session,"mappingProcessId");
        if(!processId.isEmpty()&&!mappingProcess.isEmpty()&&!processId.equals(mappingProcess))return false;
        for(int i=0;i<mapping.length();i++){
            JSONArray stageIds=Fusion.ids(at(mapping,i),"stageIds","stageId");
            for(int j=0;j<stageIds.length();j++)if(Fusion.indexOf(process,stageIds.optString(j))<0)return false;
        }
        JSONObject current=findMapping(session,s(session,"mappingId"));
        if(current!=null){
            JSONArray snap=a(current,"process");
            if(snap.length()>0&&process.length()>0&&!s(at(snap,0),"narrative").equals(s(at(process,0),"narrative")))
                return false;
        }
        return true;
    }
    static JSONObject findMapping(JSONObject session,String mappingId){
        JSONArray history=mappingHistory(session);
        for(int i=0;i<history.length();i++)if(mappingId.equals(s(at(history,i),"id")))return at(history,i);
        return null;
    }
    static void restoreProcess(JSONObject session,JSONObject record){
        snapshotCurrent(session);
        put(session,"personalPlan",copy(a(record,"personalPlan")));
        put(session,"process",copy(a(record,"process")));
        put(session,"processId",s(record,"id"));
        Works.copyOnto(session,record);
        if(!mappingMatchesProcess(session)){
            put(session,"mapping",arr());
            session.remove("mappingId");
            session.remove("mappingProcessId");
            put(session,"mappingMismatch",true);
            put(session,"cursor",0);
            if(!"completed".equals(s(session,"status")))put(session,"status","draft");
        }else session.remove("mappingMismatch");
    }
    static void restoreMapping(JSONObject session,JSONObject record){
        snapshotCurrent(session);
        put(session,"personalPlan",copy(a(record,"personalPlan")));
        JSONArray process=a(record,"process");
        JSONObject owned=null;
        if(!s(record,"processId").isEmpty())owned=findProcess(session,s(record,"processId"));
        if(process.length()==0&&owned!=null)process=a(owned,"process");
        if(process.length()>0){
            put(session,"process",copy(process));
            if(!s(record,"processId").isEmpty())put(session,"processId",s(record,"processId"));
        }
        if(record.has("relatedWorks")||!s(record,"worksStatus").isEmpty())Works.copyOnto(session,record);
        else if(owned!=null)Works.copyOnto(session,owned);
        put(session,"mapping",copy(a(record,"mapping")));
        put(session,"mappingId",s(record,"id"));
        if(!s(record,"processId").isEmpty())put(session,"mappingProcessId",s(record,"processId"));
        session.remove("mappingMismatch");
        int cursor=session.optInt("cursor");
        if(cursor>a(session,"mapping").length())put(session,"cursor",a(session,"mapping").length());
        if("draft".equals(s(session,"status"))||s(session,"status").isEmpty())put(session,"status","ready");
        if("completed".equals(s(session,"status"))&&session.optInt("cursor")<a(session,"mapping").length())
            put(session,"status","ready");
    }
}
