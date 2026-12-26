package com.desirepath.app;

import org.json.*;
import java.util.*;
import java.util.Locale;
import static com.desirepath.app.Jsons.*;

final class Fusion {
    static final int SCHEMA=5;
    static final String[] MECHANISM_FIELDS={"barrier","capability","doneState"};
    static final String[] ANALOGY_FIELDS={"sharedTrait","effort","setback","breakthrough","payoff"};
    static final String[] PHASES={"前戏","进入与适应","持续推进","阻力出现","接近高潮","高潮","余韵"};
    static final String[] GOAL_PHASES={"准备与起步","刚开始的生疏","稳定继续","现实障碍","接近完成最易放弃","完成并取得证据","复盘与巩固"};

    static void migrate(JSONObject root){
        if(root==null)return;
        JSONArray goals=a(root,"goals");
        for(int i=0;i<goals.length();i++)migrateGoal(at(goals,i));
        JSONArray sessions=a(root,"sessions");
        for(int i=0;i<sessions.length();i++)migrateSession(at(sessions,i));
        put(root,"schema",SCHEMA);
    }
    static void migrateGoal(JSONObject goal){
        JSONArray paths=a(goal,"paths");
        for(int i=0;i<paths.length();i++)fillPath(at(paths,i));
    }
    static void migrateSession(JSONObject session){
        fillPath(o(session,"path"));
        JSONArray actions=a(o(session,"path"),"actions");
        JSONArray stages=a(session,"process");
        if(stages.length()>0){
            boolean missing=false;
            for(int i=0;i<stages.length();i++)if(ids(at(stages,i),"actionIds","actionId").length()==0)missing=true;
            if(missing&&stages.length()==actions.length()){
                for(int i=0;i<stages.length();i++)put(at(stages,i),"actionIds",arr(s(at(actions,i),"id")));
            }
            fillStageProgress(stages,actions);
            for(int i=0;i<stages.length();i++)fillAnalogy(at(stages,i));
        }
        JSONArray mapping=a(session,"mapping");
        for(int i=0;i<mapping.length();i++)fillMappingRow(at(mapping,i),session,i);
        if(mapping.length()>0)put(session,"cursor",Math.min(session.optInt("cursor"),mapping.length()));
        JSONArray logs=a(session,"logs");
        for(int i=0;i<logs.length();i++){
            JSONObject log=at(logs,i);
            JSONArray logActions=ids(log,"actionIds","actionId");
            JSONArray logStages=ids(log,"stageIds","stageId");
            if(logActions.length()>0)put(log,"actionIds",logActions);
            if(logStages.length()>0)put(log,"stageIds",logStages);
        }
        if(!session.has("relatedWorks"))put(session,"relatedWorks",arr());
        if(s(session,"worksStatus").isEmpty()&&a(session,"process").length()>0)put(session,"worksStatus",Works.LEGACY);
        Archive.migrate(session);
    }
    static void fillPath(JSONObject path){
        JSONArray actions=a(path,"actions");
        for(int i=0;i<actions.length();i++)fillAction(at(actions,i),i);
    }
    static void fillAction(JSONObject action,int index){
        if(s(action,"id").isEmpty())put(action,"id","A"+(index+1));
        String text=s(action,"action"),evidence=s(action,"evidence");
        if(s(action,"barrier").trim().isEmpty())
            put(action,"barrier",text.isEmpty()?"尚未单独标明障碍":"完成「"+text+"」前需要克服的现实阻力");
        if(s(action,"capability").trim().isEmpty())
            put(action,"capability","执行「"+(text.isEmpty()?"该行动":text)+"」所需的起步、坚持或核对能力");
        if(s(action,"doneState").trim().isEmpty())
            put(action,"doneState",evidence.isEmpty()?"该行动已经留下可核对的完成结果":evidence);
    }
    static void requireMechanisms(JSONObject action){
        req(action,"action");req(action,"evidence");
        for(String field:MECHANISM_FIELDS)req(action,field);
    }
    static void fillMappingRow(JSONObject row,JSONObject session,int index){
        JSONArray stages=a(session,"process"),actions=a(o(session,"path"),"actions");
        JSONArray stageIds=ids(row,"stageIds","stageId");
        JSONArray actionIds=ids(row,"actionIds","actionId");
        if(stageIds.length()==0&&index<stages.length())stageIds=arr(s(at(stages,index),"id"));
        if(actionIds.length()==0&&index<actions.length())actionIds=arr(s(at(actions,index),"id"));
        if(stageIds.length()>0){put(row,"stageIds",stageIds);put(row,"stageId",stageIds.optString(0));}
        if(actionIds.length()>0){put(row,"actionIds",actionIds);put(row,"actionId",actionIds.optString(0));}
        if(s(row,"id").isEmpty())put(row,"id","G"+(index+1));
        String instruction=s(row,"instruction"),reason=s(row,"reason"),evidence=s(row,"evidence");
        if(s(row,"trigger").trim().isEmpty())
            put(row,"trigger",instruction.isEmpty()?"本阶段叙述推进到需要落地行动的时刻":"当阶段进行到："+instruction);
        if(s(row,"turn").trim().isEmpty())
            put(row,"turn",reason.isEmpty()?"场景出现需要把过程转为现实动作的转折":reason);
        if(s(row,"record").trim().isEmpty())
            put(row,"record",evidence.isEmpty()?"完成后立刻写下做了什么、结果如何":"按此标准记录："+evidence);
        JSONArray paired=arr();
        for(int i=0;i<actionIds.length();i++){
            JSONObject action=find(actions,actionIds.optString(i));
            if(action!=null)paired.put(action);
        }
        if(s(row,"adjust").trim().isEmpty()){
            String barrier=paired.length()>0?s(at(paired,0),"barrier"):"当前行动的现实阻力";
            put(row,"adjust","遇到与该阶段相同的阻力时，先停下来处理「"+barrier+"」，再继续原来的现实行动");
        }
        if(s(row,"phase").trim().isEmpty()&&stageIds.length()>0){
            JSONObject stage=find(stages,stageIds.optString(0));
            if(stage!=null){
                put(row,"phase",s(stage,"phase"));
                put(row,"goalPhase",s(stage,"goalPhase"));
            }
        }
        if(s(row,"cue").trim().isEmpty()&&stageIds.length()>0){
            JSONObject stage=find(stages,stageIds.optString(0));
            if(stage!=null&&!s(stage,"cue").trim().isEmpty())put(row,"cue",s(stage,"cue").trim());
        }
        if(stageIds.length()>0){
            JSONObject stage=find(stages,stageIds.optString(0));
            if(stage!=null)copyAnalogy(row,stage);
        }
    }
    static void fillAnalogy(JSONObject stage){
        if(stage==null)return;
        JSONObject raw=stage.optJSONObject("analogy");
        if(raw==null){
            if(stage.has("analogy"))stage.remove("analogy");
            return;
        }
        JSONObject kept=obj();
        for(String field:ANALOGY_FIELDS){
            String value=s(raw,field).trim();
            if(!value.isEmpty())put(kept,field,value);
        }
        if(kept.length()==0)stage.remove("analogy");
        else put(stage,"analogy",kept);
    }
    static boolean hasAnalogy(JSONObject stage){
        if(stage==null)return false;
        JSONObject analogy=stage.optJSONObject("analogy");
        if(analogy==null)return false;
        for(String field:ANALOGY_FIELDS)if(!s(analogy,field).trim().isEmpty())return true;
        return false;
    }
    static String analogyText(JSONObject stage){
        if(stage==null)return "";
        JSONObject analogy=stage.optJSONObject("analogy");
        if(analogy==null)return "";
        StringBuilder text=new StringBuilder();
        for(String field:ANALOGY_FIELDS){
            String value=s(analogy,field).trim();
            if(!value.isEmpty())text.append(' ').append(value);
        }
        return text.toString();
    }
    static void copyAnalogy(JSONObject row,JSONObject stage){
        if(row==null||stage==null)return;
        fillAnalogy(stage);
        if(!hasAnalogy(stage))return;
        if(row.optJSONObject("analogy")==null)put(row,"analogy",copy(o(stage,"analogy")));
        else fillAnalogy(row);
    }
    static int phaseIndex(String raw){
        String phase=normalizePhase(raw);
        for(int i=0;i<PHASES.length;i++)if(PHASES[i].equals(phase))return i;
        return -1;
    }
    static String normalizePhase(String raw){
        String text=raw==null?"":raw.trim();
        if(text.isEmpty())return "";
        if(text.contains("余韵")||text.contains("复盘"))return "余韵";
        if(text.contains("接近高潮")||text.contains("边缘"))return "接近高潮";
        if(text.contains("高潮")||text.contains("射精"))return "高潮";
        if(text.contains("阻力"))return "阻力出现";
        if(text.contains("进入")||text.contains("适应"))return "进入与适应";
        if(text.contains("持续")||text.contains("推进")||text.contains("抽插"))return "持续推进";
        if(text.contains("前戏")||text.contains("准备")||text.contains("湿润"))return "前戏";
        for(String phase:PHASES)if(phase.equals(text))return phase;
        return text;
    }
    static String goalPhaseOf(String phase){
        int i=phaseIndex(phase);
        return i<0?"":GOAL_PHASES[i];
    }
    static String inferPhase(int index,int total){
        if(total<=1)return PHASES[0];
        int slot=(int)Math.round(index*6.0/(total-1));
        return PHASES[Math.max(0,Math.min(6,slot))];
    }
    static void fillStageProgress(JSONArray stages,JSONArray actions){
        for(int i=0;i<stages.length();i++){
            JSONObject stage=at(stages,i);
            String phase=normalizePhase(s(stage,"phase"));
            if(phaseIndex(phase)<0)phase=inferPhase(i,stages.length());
            put(stage,"phase",phase);
            put(stage,"goalPhase",goalPhaseOf(phase));
            if(!stage.optBoolean("verifiedAction")&&s(stage,"resistance").trim().isEmpty()&&("阻力出现".equals(phase)||"进入与适应".equals(phase)||"接近高潮".equals(phase))){
                JSONArray ids=ids(stage,"actionIds","actionId");
                String barrier="";
                if(ids.length()>0){
                    JSONObject action=find(actions,ids.optString(0));
                    if(action!=null)barrier=s(action,"barrier");
                }
                if("进入与适应".equals(phase))
                    put(stage,"resistance",barrier.isEmpty()?"刚进入时尚未适应，节奏发紧":"刚开始时尚未适应，对应现实阻力："+barrier);
                else if("接近高潮".equals(phase))
                    put(stage,"resistance",barrier.isEmpty()?"接近完成时容易松劲或放弃":"接近完成时最容易放弃，对应现实阻力："+barrier);
                else
                    put(stage,"resistance",barrier.isEmpty()?"过程中出现紧绷、尚未调整或节奏不对":"过程中出现紧绷、尚未调整或节奏不对，对应现实阻力："+barrier);
            }
        }
    }
    static void checkPhaseOrder(JSONArray stages,JSONArray actions){
        int prev=-1;
        for(int i=0;i<stages.length();i++){
            JSONObject stage=at(stages,i);
            String phase=normalizePhase(req(stage,"phase"));
            int index=phaseIndex(phase);
            if(index<0)throw new IllegalArgumentException("阶段 "+s(stage,"id")+" 的性爱进程无法识别");
            if(index<prev)throw new IllegalArgumentException("性爱进程必须向前推进，不能从「"+PHASES[prev]+"」退回「"+phase+"」");
            prev=index;
            put(stage,"phase",phase);
            put(stage,"goalPhase",goalPhaseOf(phase));
            JSONArray ids=ids(stage,"actionIds","actionId");
            if(ids.length()>0&&actions.length()>0){
                int actionIndex=indexOf(actions,ids.optString(0));
                if(actionIndex>=0){
                    int expected=phaseIndex(inferPhase(actionIndex,Math.max(actions.length(),1)));
                    if(Math.abs(index-expected)>3)
                        throw new IllegalArgumentException("阶段 "+s(stage,"id")+" 的性爱进程与行动进度不在同一条向前曲线上");
                }
            }
            if("阻力出现".equals(phase))req(stage,"resistance");
        }
        if(stages.length()>=2){
            if(phaseIndex(s(at(stages,0),"phase"))>1)
                throw new IllegalArgumentException("过程应从「前戏」或「进入与适应」开始");
            if(phaseIndex(s(at(stages,stages.length()-1),"phase"))<5)
                throw new IllegalArgumentException("过程应推进到「高潮」或「余韵」");
        }
    }
    static String curveLabel(JSONObject stage){
        String phase=s(stage,"phase"),goal=s(stage,"goalPhase");
        if(goal.isEmpty())goal=goalPhaseOf(phase);
        if(phase.isEmpty())return "";
        return "性爱进程："+phase+"  ·  目标进程："+goal;
    }
    static String curveTrack(JSONArray stages,String current){
        StringBuilder b=new StringBuilder("同一条向前曲线：");
        int currentIndex=phaseIndex(current);
        for(int i=0;i<PHASES.length;i++){
            if(i>0)b.append(" → ");
            if(i==currentIndex)b.append("【").append(PHASES[i]).append("／").append(GOAL_PHASES[i]).append("】");
            else b.append(PHASES[i]);
        }
        return b.toString();
    }
    static JSONArray ids(JSONObject o,String arrayKey,String singleKey){
        JSONArray raw=o.optJSONArray(arrayKey);
        JSONArray out=arr();
        if(raw!=null){
            for(int i=0;i<raw.length();i++){
                String v=raw.optString(i,"").trim();
                if(!v.isEmpty()&&!contains(out,v))out.put(v);
            }
        }
        if(out.length()==0){
            String single=s(o,singleKey).trim();
            if(!single.isEmpty())out.put(single);
        }
        return out;
    }
    static JSONObject actionById(JSONArray actions,String id){
        JSONObject found=find(actions,id);
        if(found==null)throw new IllegalArgumentException("未知行动："+id);
        return found;
    }
    static JSONObject stageById(JSONArray stages,String id){
        JSONObject found=find(stages,id);
        if(found==null)throw new IllegalArgumentException("未知阶段："+id);
        return found;
    }
    static int indexOf(JSONArray items,String id){
        for(int i=0;i<items.length();i++)if(id.equals(s(at(items,i),"id")))return i;
        return -1;
    }
    static String joinIds(JSONArray ids){
        StringBuilder b=new StringBuilder();
        for(int i=0;i<ids.length();i++){if(i>0)b.append("、");b.append(ids.optString(i));}
        return b.toString();
    }
    static String mechanismText(JSONObject action){
        return s(action,"id")+" "+s(action,"action")+"｜障碍："+s(action,"barrier")
            +"｜能力："+s(action,"capability")+"｜完成态："+s(action,"doneState")
            +"｜证据："+s(action,"evidence");
    }
    static String actionsBrief(JSONArray actions){
        StringBuilder b=new StringBuilder();
        for(int i=0;i<actions.length();i++){
            if(i>0)b.append('\n');
            b.append(mechanismText(at(actions,i)));
        }
        return b.toString();
    }
    static int minStages(int actions){return Math.max(1,(actions+1)/2);}
    static int maxStages(int actions){return Math.min(24,Math.max(actions,actions*2));}

    static JSONArray validateStages(JSONObject result,JSONArray actions){
        JSONArray stages=a(result,"stages");
        int n=actions.length();
        bounded(stages,minStages(n),maxStages(n),"过程阶段");
        for(int i=0;i<stages.length();i++){
            JSONObject stage=at(stages,i);
            req(stage,"title");req(stage,"narrative");req(stage,"mechanism");
            put(stage,"id","S"+(i+1));
            JSONArray actionIds=normalizeActionIds(ids(stage,"actionIds","actionId"),actions);
            if(actionIds.length()>2)actionIds=arr(actionIds.optString(0),actionIds.optString(1));
            put(stage,"actionIds",actionIds);
            if(actionIds.length()>0)put(stage,"actionId",actionIds.optString(0));
            if(s(stage,"phase").trim().isEmpty())put(stage,"phase",inferPhase(i,stages.length()));
            put(stage,"cue",s(stage,"cue").trim());
            fillAnalogy(stage);
        }
        if(!coverageHolds(stages,actions))repairActionLinks(stages,actions);
        for(int i=0;i<stages.length();i++){
            JSONObject stage=at(stages,i);
            JSONArray actionIds=ids(stage,"actionIds","actionId");
            if(actionIds.length()==0)throw new IllegalArgumentException("阶段 "+(i+1)+" 必须标明对应行动");
            if(actionIds.length()>2)throw new IllegalArgumentException("一个阶段最多承载两个行动");
            for(int j=0;j<actionIds.length();j++)actionById(actions,actionIds.optString(j));
            put(stage,"actionIds",actionIds);
            put(stage,"actionId",actionIds.optString(0));
            req(stage,"phase");
            bindMechanism(stage,actions,actionIds);
        }
        checkStageCoverage(stages,actions);
        checkPhaseOrder(stages,actions);
        return stages;
    }
    static JSONArray normalizeActionIds(JSONArray raw,JSONArray actions){
        JSONArray out=arr();
        for(int i=0;i<raw.length();i++){
            String id=resolveActionId(actions,raw.optString(i));
            if(!id.isEmpty()&&!contains(out,id))out.put(id);
        }
        return out;
    }
    static String resolveActionId(JSONArray actions,String raw){
        String value=raw==null?"":raw.trim();
        if(value.isEmpty())return "";
        if(indexOf(actions,value)>=0)return value;
        String upper=value.toUpperCase(Locale.ROOT);
        if(indexOf(actions,upper)>=0)return upper;
        java.util.regex.Matcher matcher=java.util.regex.Pattern.compile("(\\d+)").matcher(value);
        if(matcher.find()){
            String id="A"+Integer.parseInt(matcher.group(1));
            if(indexOf(actions,id)>=0)return id;
        }
        for(int i=0;i<actions.length();i++){
            JSONObject action=at(actions,i);
            if(value.equals(s(action,"action")))return s(action,"id");
        }
        return "";
    }
    static boolean coverageHolds(JSONArray stages,JSONArray actions){
        try{checkStageCoverage(copy(stages),actions);return true;}
        catch(IllegalArgumentException e){
            String message=String.valueOf(e.getMessage());
            return message.contains("未围绕对应行动的机制展开")||message.contains("解释现实行动")||message.contains("角色扮演");
        }
    }
    static void repairActionLinks(JSONArray stages,JSONArray actions){
        int stageCount=stages.length(),actionCount=actions.length();
        if(stageCount==0||actionCount==0)return;
        JSONArray plan=bestActionPlan(stages,actions);
        for(int i=0;i<stageCount;i++){
            JSONObject stage=at(stages,i);
            JSONArray actionIds=a(at(plan,i),"actionIds");
            put(stage,"actionIds",copy(actionIds));
            put(stage,"actionId",actionIds.optString(0));
        }
    }
    static String stageLinkText(JSONObject stage){
        return s(stage,"title")+" "+s(stage,"mechanism")+" "+s(stage,"resistance")+" "+s(stage,"cue")+" "+analogyText(stage)+" "+s(stage,"narrative");
    }
    static int stageActionScore(JSONObject stage,JSONArray actions,String... ids){
        int score=0;
        String text=stageLinkText(stage);
        for(String id:ids)score+=overlap(text,actionById(actions,id));
        return score;
    }
    static JSONArray bestActionPlan(JSONArray stages,JSONArray actions){
        JSONArray fallback=plannedActionIds(stages.length(),actions.length(),actions);
        int fallbackScore=planScore(stages,actions,fallback);
        JSONArray best=searchActionPlan(stages,actions);
        if(best==null||planScore(stages,actions,best)<fallbackScore)return fallback;
        if(planScore(stages,actions,best)==fallbackScore)return fallback;
        return best;
    }
    static int planScore(JSONArray stages,JSONArray actions,JSONArray plan){
        int score=0;
        for(int i=0;i<plan.length()&&i<stages.length();i++){
            JSONArray ids=a(at(plan,i),"actionIds");
            String[] values=new String[ids.length()];
            for(int j=0;j<ids.length();j++)values[j]=ids.optString(j);
            score+=stageActionScore(at(stages,i),actions,values);
        }
        return score;
    }
    static JSONArray searchActionPlan(JSONArray stages,JSONArray actions){
        int stageCount=stages.length(),actionCount=actions.length();
        int[][] score=new int[stageCount+1][actionCount+1];
        int[][] choice=new int[stageCount+1][actionCount+1];
        for(int i=0;i<=stageCount;i++)for(int j=0;j<=actionCount;j++)score[i][j]=Integer.MIN_VALUE/4;
        score[stageCount][actionCount]=0;
        for(int i=stageCount-1;i>=0;i--){
            for(int j=actionCount-1;j>=0;j--){
                String first=s(at(actions,j),"id");
                int one=stageActionScore(at(stages,i),actions,first);
                if(score[i+1][j+1]>-Integer.MIN_VALUE/8){
                    score[i][j]=one+score[i+1][j+1];
                    choice[i][j]=1;
                }
                if(i+1<stageCount){
                    int span=one+stageActionScore(at(stages,i+1),actions,first);
                    if(score[i+2][j+1]>-Integer.MIN_VALUE/8&&span+score[i+2][j+1]>score[i][j]){
                        score[i][j]=span+score[i+2][j+1];
                        choice[i][j]=2;
                    }
                }
                if(j+1<actionCount){
                    String second=s(at(actions,j+1),"id");
                    int pair=stageActionScore(at(stages,i),actions,first,second);
                    if(score[i+1][j+2]>-Integer.MIN_VALUE/8&&pair+score[i+1][j+2]>score[i][j]){
                        score[i][j]=pair+score[i+1][j+2];
                        choice[i][j]=3;
                    }
                }
            }
        }
        if(score[0][0]<0)return null;
        JSONArray plan=arr();
        int i=0,j=0;
        while(i<stageCount&&j<actionCount){
            String first=s(at(actions,j),"id");
            if(choice[i][j]==2){
                plan.put(obj("actionIds",arr(first)));
                plan.put(obj("actionIds",arr(first)));
                i+=2;j+=1;
            }else if(choice[i][j]==3){
                plan.put(obj("actionIds",arr(first,s(at(actions,j+1),"id"))));
                i+=1;j+=2;
            }else{
                plan.put(obj("actionIds",arr(first)));
                i+=1;j+=1;
            }
        }
        return plan.length()==stageCount?plan:null;
    }
    static JSONArray plannedActionIds(int stageCount,int actionCount,JSONArray actions){
        JSONArray plan=arr();
        int action=0;
        if(stageCount>=actionCount){
            int spans=stageCount-actionCount;
            for(int i=0;i<actionCount;i++){
                String id=s(at(actions,i),"id");
                plan.put(obj("actionIds",arr(id)));
                if(spans>0){plan.put(obj("actionIds",arr(id)));spans--;}
            }
        }else{
            int pairs=actionCount-stageCount;
            for(int i=0;i<stageCount;i++){
                if(pairs>0&&action+1<actionCount){
                    plan.put(obj("actionIds",arr(s(at(actions,action),"id"),s(at(actions,action+1),"id"))));
                    action+=2;pairs--;
                }else{
                    plan.put(obj("actionIds",arr(s(at(actions,action),"id"))));
                    action++;
                }
            }
        }
        return plan;
    }
    static void bindMechanism(JSONObject stage,JSONArray actions,JSONArray actionIds){
        String mechanism=s(stage,"mechanism");
        String tied=Planning.normalize(mechanism+" "+s(stage,"title")+analogyText(stage));
        boolean ok=false;
        StringBuilder extra=new StringBuilder();
        for(int i=0;i<actionIds.length();i++){
            JSONObject action=actionById(actions,actionIds.optString(i));
            if(overlap(tied,action)>0)ok=true;
            if(extra.length()>0)extra.append(' ');
            extra.append(mechanismText(action));
        }
        if(!ok&&extra.length()>0)put(stage,"mechanism",(mechanism+" "+extra).trim());
    }
    static void checkStageCoverage(JSONArray stages,JSONArray actions){
        int actionCursor=0,span=0;String spanning="";
        Set<String> seen=new HashSet<>();
        for(int i=0;i<stages.length();i++){
            JSONArray ids=ids(at(stages,i),"actionIds","actionId");
            if(ids.length()==2){
                if(span>0)throw new IllegalArgumentException("跨阶段行动不能再与其他行动合并");
                if(actionCursor+1>=actions.length())throw new IllegalArgumentException("阶段行动超出路径范围");
                String first=s(at(actions,actionCursor),"id"),second=s(at(actions,actionCursor+1),"id");
                if(!first.equals(ids.optString(0))||!second.equals(ids.optString(1)))
                    throw new IllegalArgumentException("阶段行动必须按路径顺序组合");
                seen.add(first);seen.add(second);actionCursor+=2;
            }else{
                String id=ids.optString(0);
                if(span==1&&id.equals(spanning)){span=0;spanning="";continue;}
                if(span==1)throw new IllegalArgumentException("跨阶段行动必须连续占用两个阶段");
                if(actionCursor>=actions.length()||!id.equals(s(at(actions,actionCursor),"id")))
                    throw new IllegalArgumentException("阶段必须围绕尚未完成的下一项行动机制展开");
                seen.add(id);spanning=id;span=1;actionCursor++;
                if(i+1<stages.length()){
                    JSONArray next=ids(at(stages,i+1),"actionIds","actionId");
                    if(next.length()==1&&id.equals(next.optString(0)))continue;
                }
                span=0;spanning="";
            }
        }
        if(span==1)throw new IllegalArgumentException("跨阶段行动缺少第二个阶段");
        if(actionCursor!=actions.length()||seen.size()!=actions.length())
            throw new IllegalArgumentException("过程阶段必须覆盖全部现实行动");
        for(int i=0;i<stages.length();i++){
            JSONObject stage=at(stages,i);
            JSONArray ids=ids(stage,"actionIds","actionId");
            String mechanism=Planning.normalize(s(stage,"mechanism")+" "+s(stage,"title")+analogyText(stage));
            boolean tied=false;
            for(int j=0;j<ids.length();j++){
                JSONObject action=actionById(actions,ids.optString(j));
                if(overlap(mechanism,action)>0)tied=true;
            }
            if(!tied)throw new IllegalArgumentException("阶段 "+s(stage,"id")+" 未围绕对应行动的机制展开");
            if(looksLikeActionExplanation(s(stage,"narrative"),actions,ids))
                throw new IllegalArgumentException("阶段 "+s(stage,"id")+" 的正文读起来像在解释现实行动，而不是角色扮演场面");
        }
    }
    static boolean looksLikeActionExplanation(String narrative,JSONArray actions,JSONArray actionIds){
        String text=narrative==null?"":narrative.trim();
        if(text.isEmpty())return true;
        String[] markers={"现实行动","本阶段对应","这一步要完成","目标行动","行动机制是","完成后的状态是",
            "用户需要去做","对应行动是","阶段目的是完成","请执行以下行动"};
        int hits=0;
        for(String marker:markers)if(text.contains(marker))hits++;
        boolean restatesAction=false;
        for(int i=0;i<actionIds.length();i++){
            JSONObject action=find(actions,actionIds.optString(i));
            if(action==null)continue;
            String step=s(action,"action").trim();
            if(!step.isEmpty()&&(text.equals(step)||text.equals("现在去"+step)||text.startsWith("本阶段要求")))
                restatesAction=true;
        }
        if(hits>=2)return true;
        if(hits>=1&&text.length()<80)return true;
        return restatesAction&&text.length()<40;
    }
    static JSONArray beatsFromStages(JSONArray stages,JSONArray actions){
        JSONArray beats=arr();
        int i=0,g=1;
        while(i<stages.length()){
            JSONObject stage=at(stages,i);
            JSONArray actionIds=ids(stage,"actionIds","actionId");
            JSONArray stageIds=arr(s(stage,"id"));
            if(actionIds.length()==1&&i+1<stages.length()){
                JSONArray next=ids(at(stages,i+1),"actionIds","actionId");
                if(next.length()==1&&actionIds.optString(0).equals(next.optString(0))){
                    stageIds.put(s(at(stages,i+1),"id"));
                    i++;
                }
            }
            beats.put(obj("id","G"+g,"stageIds",stageIds,"actionIds",copy(actionIds),
                "stageId",stageIds.optString(0),"actionId",actionIds.optString(0)));
            g++;i++;
        }
        if(beats.length()==0&&actions.length()>0)throw new IllegalArgumentException("过程阶段为空，无法映射");
        return beats;
    }
    static JSONArray remainingBeats(JSONObject session,int start){
        JSONArray all=beatsFromStages(a(session,"process"),a(o(session,"path"),"actions"));
        JSONArray mapping=a(session,"mapping");
        if(mapping.length()==0){
            JSONArray rest=arr();
            for(int i=start;i<all.length();i++)rest.put(at(all,i));
            return rest;
        }
        JSONArray rest=arr();
        for(int i=start;i<mapping.length();i++){
            JSONObject row=at(mapping,i);
            rest.put(obj("id",s(row,"id").isEmpty()?"G"+(i+1):s(row,"id"),
                "stageIds",ids(row,"stageIds","stageId"),"actionIds",ids(row,"actionIds","actionId"),
                "stageId",s(row,"stageId"),"actionId",s(row,"actionId")));
        }
        if(start==0&&mapping.length()!=all.length())return all;
        return rest;
    }
    static JSONArray validateMapping(JSONObject response,JSONObject session,int start){
        JSONArray rows=a(response,"mapping");
        JSONArray beats=remainingBeats(session,start);
        JSONArray stages=a(session,"process"),actions=a(o(session,"path"),"actions");
        bounded(rows,beats.length(),beats.length(),"映射");
        rows=alignMappingRows(rows,beats,session);
        Set<String> usedStages=new HashSet<>(),usedActions=new HashSet<>();
        for(int i=0;i<start;i++){
            JSONObject prev=at(a(session,"mapping"),i);
            JSONArray ps=ids(prev,"stageIds","stageId"),pa=ids(prev,"actionIds","actionId");
            for(int j=0;j<ps.length();j++)usedStages.add(ps.optString(j));
            for(int j=0;j<pa.length();j++)usedActions.add(pa.optString(j));
        }
        for(int i=0;i<rows.length();i++){
            JSONObject row=at(rows,i),beat=at(beats,i);
            JSONArray stageIds=ids(beat,"stageIds","stageId");
            JSONArray actionIds=ids(beat,"actionIds","actionId");
            if(!validShape(stageIds.length(),actionIds.length()))
                throw new IllegalArgumentException("映射只允许一阶段一行动、一行动跨两阶段，或一阶段两行动");
            for(int j=0;j<stageIds.length();j++){
                String sid=stageIds.optString(j);stageById(stages,sid);
                if(!usedStages.add(sid))throw new IllegalArgumentException("映射阶段重复");
            }
            for(int j=0;j<actionIds.length();j++){
                String aid=actionIds.optString(j);actionById(actions,aid);
                if(!usedActions.add(aid))throw new IllegalArgumentException("同一行动不能分配给无关分组");
            }
            req(row,"reason");req(row,"instruction");req(row,"evidence");
            req(row,"trigger");req(row,"turn");req(row,"record");req(row,"adjust");
            JSONArray secondary=a(row,"secondary");
            Set<String> usedGoals=new HashSet<>();
            for(int j=0;j<secondary.length();j++){
                JSONObject item=at(secondary,j);String gid=req(item,"goalId");
                if(gid.equals(s(session,"primary"))||!contains(a(session,"links"),gid)||!usedGoals.add(gid))
                    throw new IllegalArgumentException("次要目标关联无效");
                req(item,"action");req(item,"reason");req(item,"evidence");
            }
            put(row,"secondary",secondary);
            put(row,"stageIds",stageIds);put(row,"actionIds",actionIds);
            put(row,"stageId",stageIds.optString(0));put(row,"actionId",actionIds.optString(0));
            JSONObject firstStage=stageById(stages,stageIds.optString(0));
            put(row,"phase",s(firstStage,"phase"));
            put(row,"goalPhase",s(firstStage,"goalPhase"));
            if(s(row,"cue").trim().isEmpty()&&!s(firstStage,"cue").trim().isEmpty())put(row,"cue",s(firstStage,"cue").trim());
            copyAnalogy(row,firstStage);
            put(row,"id",s(beat,"id").isEmpty()?"G"+(start+i+1):s(beat,"id"));
        }
        if(start+rows.length()==beatsFromStages(stages,actions).length()||start==0){
            if(usedStages.size()!=stages.length()||usedActions.size()!=actions.length())
                throw new IllegalArgumentException("映射必须覆盖全部阶段与行动");
        }
        return rows;
    }
    static JSONArray alignMappingRows(JSONArray rows,JSONArray beats,JSONObject session){
        JSONArray stages=a(session,"process"),actions=a(o(session,"path"),"actions");
        JSONObject[] matched=new JSONObject[beats.length()];
        boolean[] used=new boolean[rows.length()];
        for(int b=0;b<beats.length();b++){
            JSONObject beat=at(beats,b);
            int found=-1;
            for(int i=0;i<rows.length();i++){
                if(used[i])continue;
                if(normalizeGroupId(s(at(rows,i),"id")).equals(normalizeGroupId(s(beat,"id")))){found=i;break;}
            }
            if(found<0){
                for(int i=0;i<rows.length();i++){
                    if(used[i])continue;
                    JSONObject row=at(rows,i);
                    if(sameSet(normalizeStageIds(ids(row,"stageIds","stageId"),stages),ids(beat,"stageIds","stageId"))
                        ||sameSet(normalizeActionIds(ids(row,"actionIds","actionId"),actions),ids(beat,"actionIds","actionId"))){
                        found=i;break;
                    }
                }
            }
            if(found>=0){matched[b]=at(rows,found);used[found]=true;}
        }
        for(int b=0;b<beats.length();b++){
            if(matched[b]!=null)continue;
            int best=-1,bestScore=-1;
            JSONObject beat=at(beats,b);
            String beatText=beatText(session,beat);
            for(int i=0;i<rows.length();i++){
                if(used[i])continue;
                int score=overlap(linkText(at(rows,i))+" "+s(at(rows,i),"instruction"),actionById(actions,ids(beat,"actionIds","actionId").optString(0)));
                score+=grams(Planning.normalize(linkText(at(rows,i))),Planning.normalize(beatText));
                if(score>bestScore){bestScore=score;best=i;}
            }
            if(best<0){
                for(int i=0;i<rows.length();i++)if(!used[i]){best=i;break;}
            }
            if(best>=0){matched[b]=at(rows,best);used[best]=true;}
        }
        JSONArray aligned=arr();
        for(int b=0;b<beats.length();b++){
            if(matched[b]==null)throw new IllegalArgumentException("映射缺少分组 "+s(at(beats,b),"id"));
            JSONObject row=matched[b],beat=at(beats,b);
            JSONArray stageIds=ids(beat,"stageIds","stageId");
            JSONArray actionIds=ids(beat,"actionIds","actionId");
            put(row,"stageIds",copy(stageIds));
            put(row,"actionIds",copy(actionIds));
            put(row,"stageId",stageIds.optString(0));
            put(row,"actionId",actionIds.optString(0));
            put(row,"id",s(beat,"id"));
            aligned.put(row);
        }
        return aligned;
    }
    static String beatText(JSONObject session,JSONObject beat){
        StringBuilder text=new StringBuilder();
        JSONArray stages=stagesOf(session,beat),actions=actionsOf(session,beat);
        for(int i=0;i<stages.length();i++){
            JSONObject stage=at(stages,i);
            text.append(' ').append(s(stage,"title")).append(' ').append(s(stage,"mechanism")).append(' ').append(s(stage,"cue")).append(analogyText(stage));
        }
        for(int i=0;i<actions.length();i++)text.append(' ').append(mechanismText(at(actions,i)));
        return text.toString();
    }
    static JSONArray normalizeStageIds(JSONArray raw,JSONArray stages){
        JSONArray out=arr();
        for(int i=0;i<raw.length();i++){
            String id=resolveStageId(stages,raw.optString(i));
            if(!id.isEmpty()&&!contains(out,id))out.put(id);
        }
        return out;
    }
    static String resolveStageId(JSONArray stages,String raw){
        String value=raw==null?"":raw.trim();
        if(value.isEmpty())return "";
        if(indexOf(stages,value)>=0)return value;
        String upper=value.toUpperCase(Locale.ROOT);
        if(indexOf(stages,upper)>=0)return upper;
        java.util.regex.Matcher matcher=java.util.regex.Pattern.compile("(\\d+)").matcher(value);
        if(matcher.find()){
            String id="S"+Integer.parseInt(matcher.group(1));
            if(indexOf(stages,id)>=0)return id;
        }
        for(int i=0;i<stages.length();i++){
            JSONObject stage=at(stages,i);
            if(value.equals(s(stage,"title")))return s(stage,"id");
        }
        return "";
    }
    static String normalizeGroupId(String raw){
        String value=raw==null?"":raw.trim().toUpperCase(Locale.ROOT);
        if(value.isEmpty())return "";
        java.util.regex.Matcher matcher=java.util.regex.Pattern.compile("(\\d+)").matcher(value);
        if(value.startsWith("G")&&matcher.find())return "G"+Integer.parseInt(matcher.group(1));
        if(value.matches("\\d+"))return "G"+Integer.parseInt(value);
        return value;
    }
    static boolean sameSet(JSONArray a,JSONArray b){
        if(a.length()!=b.length()||a.length()==0)return false;
        for(int i=0;i<a.length();i++)if(!contains(b,a.optString(i)))return false;
        return true;
    }
    static boolean validShape(int stages,int actions){
        return (stages==1&&actions==1)||(stages==2&&actions==1)||(stages==1&&actions==2);
    }
    static boolean same(JSONArray a,JSONArray b){
        if(a.length()!=b.length())return false;
        for(int i=0;i<a.length();i++)if(!a.optString(i).equals(b.optString(i)))return false;
        return true;
    }
    static String linkText(JSONObject row){
        return s(row,"reason")+" "+s(row,"instruction")+" "+s(row,"trigger")+" "+s(row,"turn")+" "+s(row,"record")+" "+s(row,"evidence")+" "+s(row,"adjust");
    }
    static int overlap(String text,JSONObject action){
        String hay=Planning.normalize(text);
        if(hay.isEmpty())return 0;
        int score=0;
        for(String field:new String[]{"action","evidence","barrier","capability","doneState"}){
            String needle=Planning.normalize(s(action,field));
            if(needle.length()>=2&&hay.contains(needle))score+=3;
            score+=grams(hay,needle);
        }
        String id=Planning.normalize(s(action,"id"));
        if(!id.isEmpty()&&hay.contains(id))score+=2;
        return score;
    }
    static int grams(String hay,String needle){
        if(needle.length()<2)return 0;
        int score=0;
        for(int i=0;i<needle.length()-1;i++){
            String gram=needle.substring(i,i+2);
            if(hay.contains(gram))score++;
        }
        return score;
    }
    static void semanticCheck(JSONObject session,JSONArray rows){
        JSONArray actions=a(o(session,"path"),"actions");
        JSONArray stages=a(session,"process");
        for(int i=0;i<rows.length();i++){
            JSONObject row=at(rows,i);
            String text=linkText(row);
            JSONArray paired=ids(row,"actionIds","actionId");
            int pairedScore=0;
            for(int j=0;j<paired.length();j++)pairedScore+=overlap(text,actionById(actions,paired.optString(j)));
            if(pairedScore<=0)throw new IllegalArgumentException("映射 "+s(row,"id")+" 未体现对应行动的机制，联系过于空泛");
            JSONArray stageIds=ids(row,"stageIds","stageId");
            String stageText="";
            for(int j=0;j<stageIds.length();j++){
                JSONObject stage=stageById(stages,stageIds.optString(j));
                stageText+=" "+s(stage,"title")+" "+s(stage,"mechanism")+" "+s(stage,"cue")+analogyText(stage)+" "+s(stage,"narrative");
            }
            int stageScore=0;
            for(int j=0;j<paired.length();j++)stageScore+=overlap(stageText,actionById(actions,paired.optString(j)));
            if(stageScore<=0)throw new IllegalArgumentException("阶段与行动 "+joinIds(paired)+" 的机制没有对上");
            boolean needsAdjust=false;String resistance="";
            for(int j=0;j<stageIds.length();j++){
                JSONObject stage=stageById(stages,stageIds.optString(j));
                if(!s(stage,"resistance").isEmpty()||"阻力出现".equals(s(stage,"phase"))){
                    needsAdjust=true;resistance+=" "+s(stage,"resistance");
                }
            }
            if(needsAdjust){
                String adjust=s(row,"adjust");
                int adjustScore=0;
                for(int j=0;j<paired.length();j++)adjustScore+=overlap(adjust,actionById(actions,paired.optString(j)));
                if(adjustScore<=0)throw new IllegalArgumentException("映射 "+s(row,"id")+" 没有说明遇到同一阻力时如何在现实中调整");
            }
            for(int k=0;k<actions.length();k++){
                JSONObject other=at(actions,k);
                if(contains(paired,s(other,"id")))continue;
                int otherScore=overlap(text,other);
                if(otherScore>pairedScore)
                    throw new IllegalArgumentException("映射 "+s(row,"id")+" 若改配到 "+s(other,"id")+" 仍然成立，联系流于表面");
            }
        }
    }
    static int plannedSteps(JSONObject session){
        JSONArray mapping=a(session,"mapping");
        if(mapping.length()>0)return mapping.length();
        JSONArray stages=a(session,"process");
        if(stages.length()>0)return stages.length();
        return Math.max(1,a(o(session,"path"),"actions").length());
    }
    static JSONArray stagesOf(JSONObject session,JSONObject row){
        JSONArray out=arr(),stages=a(session,"process"),ids=ids(row,"stageIds","stageId");
        for(int i=0;i<ids.length();i++)out.put(stageById(stages,ids.optString(i)));
        return out;
    }
    static JSONArray actionsOf(JSONObject session,JSONObject row){
        JSONArray out=arr(),actions=a(o(session,"path"),"actions"),ids=ids(row,"actionIds","actionId");
        for(int i=0;i<ids.length();i++)out.put(actionById(actions,ids.optString(i)));
        return out;
    }
}
