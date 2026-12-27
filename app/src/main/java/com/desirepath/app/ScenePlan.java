package com.desirepath.app;

import java.util.*;
import org.json.*;
import static com.desirepath.app.Jsons.*;

/** A detailed plan uses immutable action IDs, not the legacy position-repair path. */
final class ScenePlan {
    static final int BATCH=5;
    static final String[] PLACEMENT={
        "开始前共同确认条件的时刻，让准备物决定如何开始",
        "第一次尝试不熟悉的动作时，用一句引导换来首次成功",
        "节奏刚稳定时，用可重复的动作和声音记住训练规律",
        "原做法失效的转折处，先显出具体卡点，再换办法并观察差异",
        "快到终点却不确定是否达标时，先核对信号再决定是否继续",
        "等到明确的结果出现才兑现约定，让完成证据成为记忆点",
        "结束后回看刚才的变化，用这次成果提醒下一次如何开始"
    };
    static boolean enabled(JSONObject x){
        JSONObject first=a(x,"process").optJSONObject(0);
        return GoalPlan.detailed(o(x,"path"))||(first!=null&&first.optBoolean("verifiedAction"));
    }
    static JSONArray actions(JSONObject x){return a(o(x,"path"),"actions");}
    static int intent(JSONObject action){
        int explicit=Arrays.asList(GoalPlan.INTENTS).indexOf(s(action,"moment"));
        if(explicit>=0)return explicit;
        String step=s(action,"action")+s(action,"capability");
        String[] terms={"准备|选定|确认|核实|搭建|注册|报考","初试|入门|首次|开始","练习|训练|学习|重复","修复|回归|纠错|补考|改进","评估|验收|测验|核对|检验","交付|领取|取证|提交|获证","巩固|回顾|复盘"};
        for(int j=terms.length-1;j>=0;j--)if(step.matches("(?s).*("+terms[j]+").*"))return j;
        return 2;
    }
    // Minimize distance to each task's semantic role under the forward-only story constraint.
    // A later retry can keep its local turning point without rewinding the overall story.
    static int[] phases(JSONArray actions){
        int count=actions.length(),slots=Fusion.PHASES.length;
        if(count==0)return new int[0];
        int[][] cost=new int[count][slots],prev=new int[count][slots];
        for(int i=0;i<count;i++){
            int wanted=intent(at(actions,i));
            for(int p=0;p<slots;p++){
                int fit=5*Math.abs(p-wanted);
                if(count>1&&i==0&&p>1)fit+=100000;
                if(i==count-1&&p<5)fit+=100000;
                if(i<count-1&&p==6)fit+=100000;
                if(i==0){cost[i][p]=fit;continue;}
                cost[i][p]=Integer.MAX_VALUE;
                for(int q=0;q<=p;q++){
                    int score=cost[i-1][q]+fit+Math.max(0,p-q-1)*2;
                    if(score<cost[i][p]){cost[i][p]=score;prev[i][p]=q;}
                }
            }
        }
        int[] out=new int[count];int end=0;
        for(int p=1;p<slots;p++)if(cost[count-1][p]<cost[count-1][end])end=p;
        for(int i=count-1;i>=0;i--){out[i]=end;end=prev[i][end];}
        return out;
    }
    static JSONArray pending(JSONObject x){
        JSONArray actions=actions(x),list=arr();
        JSONObject draft=o(x,"sceneDraft"),valid=o(draft,"accepted");
        if(draft.optBoolean("splitRepair")){
            for(int i=0;i<actions.length();i++){
                String id=s(at(actions,i),"id");
                if(!valid.has(id)&&o(draft,"errors").has(id))return arr(id);
            }
        }
        for(int i=0;i<actions.length()&&list.length()<BATCH;i++){
            String id=s(at(actions,i),"id");
            if(!valid.has(id))list.put(id);
        }
        return list;
    }
    static int remainingRequests(JSONObject x){
        JSONObject draft=o(x,"sceneDraft");
        int single=draft.optBoolean("splitRepair")?o(draft,"errors").length():0;
        int normal=Math.max(0,actions(x).length()-accepted(x)-single);
        return single+(normal+BATCH-1)/BATCH;
    }
    static int accepted(JSONObject x){return o(o(x,"sceneDraft"),"accepted").length();}
    static JSONObject rewriteDraft(JSONObject source,String actionId,String placement,String note){
        verify(source,a(source,"process"));
        if(source.optInt("cursor")!=0||source.has("sceneDraft"))
            throw new IllegalArgumentException("只能在执行前且没有待补草稿时改写");
        int index=Fusion.indexOf(actions(source),actionId);
        if(index<0||!Arrays.asList(PLACEMENT).contains(placement))throw new IllegalArgumentException("未知行动或时机");
        JSONObject x=copy(source),valid=obj();JSONArray stages=a(x,"process");
        for(int i=0;i<stages.length();i++)if(i!=index){
            JSONObject stage=at(stages,i);put(valid,s(stage,"actionId"),stage);
        }
        JSONObject draft=obj("accepted",valid,"rewriteId",actionId,"position",placement,"note",note,
            "original",s(at(stages,index),"narrative"));
        Works.copyOnto(draft,x);put(x,"sceneDraft",draft);return x;
    }
    static void finishRewrite(JSONObject x,JSONObject response,String provider){
        JSONObject draft=o(x,"sceneDraft");
        String id=req(draft,"rewriteId");
        int target=Fusion.indexOf(actions(x),id);
        JSONArray stages=accept(x,response,provider);
        if(stages.length()==0)throw new IllegalArgumentException("原版本已保留。"+s(o(draft,"errors"),id));
        JSONObject changed=at(stages,target);
        if(s(changed,"narrative").equals(s(draft,"original")))throw new IllegalArgumentException("没有产生新的段落，原版本已保留");
        put(changed,"placement",s(draft,"position"));
        put(x,"process",stages);Works.attach(x,draft);
        JSONArray updated=primaryMapping(x),old=a(x,"mapping"),result=arr();
        for(int i=0;i<updated.length();i++)
            result.put(i==target||old.length()!=updated.length()?at(updated,i):at(old,i));
        put(x,"mapping",result);x.remove("sceneDraft");x.remove("mappingMismatch");put(x,"status","ready");
        Archive.recordProcess(x,"rewrite");Archive.recordMapping(x,"rewrite");
    }
    static String prompt(JSONObject x,boolean search){
        JSONArray acts=actions(x),ids=pending(x),outline=arr(),tasks=arr(),traits=arr();
        JSONObject draft=o(x,"sceneDraft"),valid=o(draft,"accepted"),errors=o(draft,"errors");
        int[] slots=phases(acts);
        for(int i=0;i<acts.length();i++){
            JSONObject act=at(acts,i);String id=s(act,"id");
            outline.put(id+" "+s(act,"action")+" · "+Fusion.PHASES[slots[i]]);
            if(!contains(ids,id))continue;
            JSONObject task=copy(act);
            put(task,"phase",Fusion.PHASES[slots[i]]);
            put(task,"position",PLACEMENT[intent(act)]);
            if(id.equals(s(draft,"rewriteId"))){
                put(task,"original",s(draft,"original"));
                put(task,"position",s(draft,"position"));
                put(task,"edit","仅改写原段，按指定局部时机调整行动在段内的切入点，衔接前后文。用户要求："+s(draft,"note"));
            }
            if(act.has("how"))put(task,"methodHint","lead 或 cue 中自然引用 how 中一段具体操作原词，至少两个连续字符");
            if(i>0){
                JSONObject prev=at(acts,i-1),before=o(valid,s(prev,"id"));
                put(task,"from",s(prev,"evidence"));
                if(before.length()>0)put(task,"previousEnding",s(before,"effect"));
            }
            if(i+1<acts.length()){
                JSONObject after=at(acts,i+1);
                put(task,"next",s(after,"action"));
                JSONObject written=o(valid,s(after,"id"));
                if(written.length()>0)put(task,"nextOpening",s(written,"lead"));
            }
            if(errors.has(id))put(task,"fix",s(errors,id));
            JSONObject trait=find(a(x,"personalPlan"),id);
            if(trait!=null)traits.put(trait);
            tasks.put(task);
        }
        JSONObject path=o(x,"path");
        return "\n以下是同一完整故事的分段写作安排。保留自定义模板的人称和风格。只返回本批指定的段落，首段才开场，最后一段才收尾。不能每批从头重来。"+
            "目标："+s(x,"goalTitle")+"，最终验收："+s(path,"success")+"。全程顺序："+outline+"。"+
            "\n本批每项行动必须有且仅有一段，按 actionId 绑定，不合并、省略或用说明代替正文。phase 是全程位置，position 是该动作最合适的局部时刻。"+
            "把同一个物件、话语或声音从前段结果传到下一段，在这一刻先出现具体需要，再由角色主动引出工作中的关键动作，随后让结果改变双方下一步反应。"+
            "lead、cue、effect 依次构成连续正文。lead 交代处境和阻力，cue 是自然发生的短台词或动作，必须逐字含 action 短语一次；effect 描写随之发生的具体反馈，必须逐字含 evidence 成果短名。不能只堆词、复制清单、在结尾贴标签或在正文写编号。"+
            "mechanism 要逐字包含 capability，写清为什么这个时刻最适合这项行动，换成别的行动为何不成立。analogy 写出两边共同的特点、努力、挫折、调整和可感知的回报。adjust 给出遇到 barrier 时现实里可立即做的具体替代动作。"+
            "个人预案只作假设，不作搜索词："+traits+"。本批任务："+tasks+
            ProcessTemplate.worksInstruction(x,search)+
            "\n只返回一个合法 JSON 对象。字段名使用英文双引号，台词内的引号用中文引号或正确转义，换行写成 \\n，不能在字符串外附加说明。"+
            "\n请直接返回 JSON：{\"stages\":[{\"actionId\":\"行动原编号\",\"title\":\"段名\",\"lead\":\"引入\",\"cue\":\"带动作短语的转折\",\"effect\":\"带成果名的反馈\",\"mechanism\":\"时机与能力的联系\",\"resistance\":\"如有则填写\",\"adjust\":\"现实调整\",\"analogy\":{\"sharedTrait\":\"共同点\",\"effort\":\"努力\",\"setback\":\"挫折\",\"breakthrough\":\"转折\",\"payoff\":\"回报\"}}],\"relatedWorks\":[]}";
    }
    static String text(JSONObject row,String k){return GoalPlan.required(row,k,"正文");}
    static String operation(String source,String paragraph){
        if(source.isEmpty())return "";
        for(int size=Math.min(10,source.length());size>=2;size--){
            for(int start=0;start+size<=source.length();start++){
                String fragment=source.substring(start,start+size);
                if(paragraph.contains(fragment)&&fragment.matches("[\\p{L}\\p{N}]+"))return fragment;
            }
        }
        return "";
    }
    static JSONObject stage(JSONObject raw,JSONObject act,int index,int phase){
        String name=s(act,"action"),proof=s(act,"evidence");
        String lead=text(raw,"lead"),cue=text(raw,"cue"),effect=text(raw,"effect"),why=text(raw,"mechanism");
        if(!s(act,"id").equals(s(raw,"actionId")))throw new IllegalArgumentException("行动编号不符");
        if(!cue.contains(name)||cue.equals(name)||cue.lastIndexOf(name)!=cue.indexOf(name))
            throw new IllegalArgumentException("转折台词中请自然嵌入一次「"+name+"」");
        if(!effect.contains(proof)||effect.equals(proof))throw new IllegalArgumentException("反馈中缺少具体成果「"+proof+"」");
        if(!why.contains(s(act,"capability")))throw new IllegalArgumentException("解释时机时缺少能力「"+s(act,"capability")+"」");
        String operation=operation(s(act,"how"),lead+" "+cue);
        if(!s(act,"how").isEmpty()&&operation.isEmpty())throw new IllegalArgumentException("在铺垫或台词中引用 how 的具体操作词");
        String narrative=lead+"\n"+cue+"\n"+effect;
        if(lead.equals(effect)||lead.contains(cue)||effect.contains(cue)||
            Fusion.looksLikeActionExplanation(narrative,arr(act),arr(s(act,"id"))))
            throw new IllegalArgumentException("需要连贯的铺垫、转折和反馈，不能直接复制任务说明");
        JSONObject item=obj("id","S"+(index+1),"title",text(raw,"title"),"actionId",s(act,"id"),"actionIds",arr(s(act,"id")),
            "phase",Fusion.PHASES[phase],"goalPhase",Fusion.GOAL_PHASES[phase],"placement",PLACEMENT[intent(act)],
            "operation",operation,"lead",lead,"cue",cue,"effect",effect,"narrative",narrative,"mechanism",why,"adjust",text(raw,"adjust"),
            "resistance",s(raw,"resistance"),"analogy",o(raw,"analogy"),"verifiedAction",true);
        Fusion.fillAnalogy(item);
        if(!Fusion.hasAnalogy(item))throw new IllegalArgumentException("缺少场景与行动的类比");
        return item;
    }
    static boolean matches(JSONObject stage,JSONObject act){
        String cue=s(stage,"cue"),effect=s(stage,"effect"),lead=s(stage,"lead");
        return stage.optBoolean("verifiedAction")&&s(act,"id").equals(s(stage,"actionId"))&&
            a(stage,"actionIds").length()==1&&s(act,"id").equals(a(stage,"actionIds").optString(0))&&
            !lead.isEmpty()&&!cue.isEmpty()&&!effect.isEmpty()&&cue.contains(s(act,"action"))&&effect.contains(s(act,"evidence"))&&
            s(stage,"narrative").equals(lead+"\n"+cue+"\n"+effect);
    }
    static void verify(JSONObject x,JSONArray stages){
        JSONArray acts=actions(x);int[] slots=phases(acts);
        if(acts.length()==0||acts.length()!=stages.length())throw new IllegalArgumentException("正文还未覆盖所有行动");
        for(int i=0;i<acts.length();i++){
            JSONObject stage=at(stages,i),act=at(acts,i);
            if(!matches(stage,act)||!("S"+(i+1)).equals(s(stage,"id"))||!Fusion.PHASES[slots[i]].equals(s(stage,"phase")))
                throw new IllegalArgumentException(s(act,"id")+" 的正文、成果或位置未通过核对");
        }
    }
    // Commit valid paragraphs individually. Never fill a missing one by renumbering neighbours.
    static JSONArray accept(JSONObject x,JSONObject result,String provider){
        JSONArray acts=actions(x),ids=pending(x),rows=a(result,"stages");
        JSONObject draft=o(x,"sceneDraft");
        if(draft.has("provider")&&!provider.equals(s(draft,"provider")))throw new IllegalArgumentException("请先切回原服务或清除分段草稿");
        boolean partial=result.optBoolean(RoleJson.PARTIAL);
        boolean split=partial||draft.optBoolean("splitRepair");
        JSONObject valid=o(draft,"accepted"),errors=split?copy(o(draft,"errors")):obj();
        int[] slots=phases(acts);
        int prior=valid.length();
        for(int j=0;j<ids.length();j++){
            String id=ids.optString(j);int index=Fusion.indexOf(acts,id);
            errors.remove(id);
            JSONObject row=null;int count=0;
            for(int k=0;k<rows.length();k++){
                JSONObject candidate=rows.optJSONObject(k);
                if(candidate!=null&&id.equals(s(candidate,"actionId"))){count++;row=candidate;}
            }
            if(count!=1){
                String missing=partial?"本段 JSON 不完整，请按原编号单独补写":"缺少该行动的正文";
                put(errors,id,count==0?missing:"同一编号出现多次");continue;
            }
            try{put(valid,id,stage(row,at(acts,index),index,slots[index]));}
            catch(IllegalArgumentException invalid){put(errors,id,invalid.getMessage());}
        }
        if(valid.length()>prior){
            JSONObject accepted=Works.accept(result,Providers.AZURE.equals(provider));
            JSONArray works=a(draft,"relatedWorks"),extra=a(accepted,"relatedWorks");
            Map<String,JSONObject> seen=Works.index(works);
            for(int i=0;i<extra.length();i++){
                JSONObject w=at(extra,i);String url=Works.normalize(s(w,"url"));
                if(seen.put(url,w)==null)works.put(w);
            }
            put(draft,"relatedWorks",works);
            put(draft,"worksStatus",works.length()>0?Works.SEARCHED:s(accepted,"worksStatus"));
        }
        if(split&&errors.length()>0)put(draft,"splitRepair",true);
        else draft.remove("splitRepair");
        put(draft,"accepted",valid);put(draft,"errors",errors);put(draft,"provider",provider);put(x,"sceneDraft",draft);
        JSONArray stages=arr();
        if(valid.length()==acts.length()){
            for(int i=0;i<acts.length();i++)stages.put(o(valid,s(at(acts,i),"id")));
            verify(x,stages);
        }
        return stages;
    }
    static JSONArray primaryMapping(JSONObject x){
        JSONArray acts=actions(x),stages=a(x,"process"),rows=arr();
        verify(x,stages);
        for(int i=0;i<acts.length();i++){
            JSONObject act=at(acts,i),st=at(stages,i);
            JSONObject row=obj("id","G"+(i+1),"stageId",s(st,"id"),"stageIds",arr(s(st,"id")),
                "actionId",s(act,"id"),"actionIds",arr(s(act,"id")),"cue",s(st,"cue"),
                "phase",s(st,"phase"),"goalPhase",s(st,"goalPhase"),"reason",s(st,"mechanism"),
                "trigger",s(st,"cue")+(s(act,"when").isEmpty()?"":" → "+s(act,"when")),"turn",s(st,"effect"),
                "instruction",s(act,"action")+(s(act,"how").isEmpty()?"":"。"+s(act,"how")),"evidence",s(act,"doneState"),
                "record",s(act,"evidence"),"adjust",s(st,"adjust"),"fallback",s(act,"fallback"),
                "pace",s(act,"when"),"secondary",arr());
            if(s(row,"pace").isEmpty())row.remove("pace");
            if(s(row,"fallback").isEmpty())row.remove("fallback");
            Fusion.copyAnalogy(row,st);
            JSONArray plans=Traits.forGroup(x,row);
            if(plans.length()>0){
                JSONObject plan=at(plans,0);
                put(row,"transfers",arr(obj("actionId",s(act,"id"),"stageId",s(st,"id"),
                    "quote",s(st,"cue"),"parallel",s(st,"mechanism"),"ifThen",s(st,"adjust"),
                    "useStrength",s(o(plan,Traits.ASSET),"method"),"check",s(act,"doneState"))));
                Traits.bind(x,row);
            }
            rows.put(row);
        }
        return rows;
    }
}
