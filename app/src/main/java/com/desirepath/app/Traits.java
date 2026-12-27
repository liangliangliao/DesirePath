package com.desirepath.app;

import java.util.*;
import org.json.*;
import static com.desirepath.app.Jsons.*;

// Editable hypotheses. No chat excerpts, account identifiers or personal history.
final class Traits {
    static final String RISK="difficulty", ASSET="strength";
    static final String[] TYPES={RISK,ASSET};
    static String label(String kind){return ASSET.equals(kind)?"优势":"困难";}
    static JSONObject entry(String id,String kind,String name,String signal,String scene,String method,String tags){
        return obj("id",id,"kind",kind,"name",name,"signal",signal,"scene",scene,"method",method,"tags",tags,"enabled",true);
    }
    static JSONArray defaults(){
        return arr(
            entry("start",RISK,"临到开始又犹豫","时间已到，还在重新考虑要不要做","双方愿意但起步拘谨时，先约一个舒服的小动作，试过再决定下一步","把决定和执行分开。到点只做第一件看得见的事，两分钟后再评估","起步 开始 出门 出发 到岗 到场 预约 行动 拖延 犹豫 迟疑 选择"),
            entry("polish",RISK,"准备过久，迟迟不交付","反复查资料、改方案，却没有可用成果","把关注点从表现是否完美转回当下感受，一次只调一处","先做能给人看的第一版，按一条验收标准检查一次就交付","完美 准备 过度 方案 纠结 比较 修改 交付 简历 输出 整理 规划"),
            entry("audience",RISK,"太在意别人的评价","还没开口，已在猜对方怎么看我","不靠猜测判断对方感受，直接问一个具体问题，再听回答","提前写好一句开场白，问完只记录实际答复，不把猜测当事实","面试 沟通 评价 害羞 眼光 羞耻 焦虑 拒绝 开口 联系 社交 交流 求助"),
            entry("retry",RISK,"受挫后想退出","一次没做好就想等状态好了再试","一次配合不顺时停下来确认感受，换一种方式再试","把失败写成一个可改变的条件，只调整这个条件，约好下一次尝试","受挫 复盘 失败 再试 卡住 放弃 坚持 中断 错误 困难 挫折"),
            entry("focus",RISK,"被即时诱惑带走","做着做着就切换到更轻松的事情","分心时收起干扰，用一句熟悉的提示把注意拉回同一个节奏","移走最顺手的干扰物，只保留当前材料，专注五分钟再选择是否继续","专注 分心 手机 诱惑 阅读 学习 干扰 注意 持续 切换"),
            entry("energy",RISK,"疲惫时难以启动","困倦或抵触时，整项任务显得太重","先确认双方状态，降低节奏，必要时暂停并约好何时再沟通","把准备放到精力好的时段。现在先做最省力的一步，确需休息就定好重启时间","疲惫 起床 困倦 抵触 早起 体力 精力 睡眠 低落 疲劳"),
            entry("agreement",ASSET,"借助明确约定启动","具体时间、地点和回应比抽象提醒更容易推动我","双方先约好开始信号，收到回应再一起推进","给自己安排一个明确的报到点，到点发一条到达或完成记录","出门 到岗 到场 约定 求助 起步 出发 预约 开始 时间 早起 起床"),
            entry("test",ASSET,"用测试验证结果","能把模糊要求变成可验证的结果","改变一个动作后询问感受，用反馈判断是否保留","先写一个能判定完成的标准，动手做一次，保存结果和预期的差异","检查 证据 验证 测试 输出 提交 交付 完成 反馈 简历 记录"),
            entry("cause",ASSET,"追查问题根因","愿意重看卡住的那一刻，找出具体原因","发现节奏不对时，分清是时机、环境还是沟通出了问题","定位第一次偏离计划的时刻，去掉那里的一个阻碍后再试","原因 卡住 障碍 失败 分析 调试 问题 复盘 查找 困难"),
            entry("analog",ASSET,"跨领域类比与拆解","能把抽象道理转成自己熟悉的经验","把默契拆成发信号、等回应、做调整三个动作","从熟悉的成功经历里借一个动作，当场用到新任务，再用自己的话复述","阅读 理解 学习 类比 拆解 复述 设计 规划 方案 抽象"),
            entry("iterate",ASSET,"持续迭代和纠错","愿意根据实际反馈再做一版","保留刚才舒服的节奏，只调整没有配合好的部分","先保留一个有效步骤，只改一处，再比较前后两次结果","改进 调整 再试 练习 持续 坚持 修改 受挫 优化 完善"),
            entry("observe",ASSET,"觉察情绪和身体信号","能描述犹豫、紧张和想逃开的瞬间","察觉自己紧张时说出来，听清彼此需要再调整","说出当下的感受，区分事实与预想，把注意放回手边的一步","面试 沟通 紧张 焦虑 评价 情绪 抵触 专注 注意 疲惫 分心 开口")
        );
    }
    static JSONArray all(JSONObject root){
        return root.optJSONArray("traits")==null?defaults():a(root,"traits");
    }
    static JSONArray enabled(JSONObject root,String kind){
        JSONArray entries=all(root),out=arr();
        for(int i=0;i<entries.length();i++){
            JSONObject t=at(entries,i);
            if(kind.equals(s(t,"kind"))&&t.optBoolean("enabled",true))out.put(t);
        }
        return out;
    }
    static void saveEntry(JSONArray list,JSONObject t){
        for(String k:new String[]{"id","name","kind","signal","scene","method"})if(s(t,k).trim().isEmpty())
            throw new IllegalArgumentException("请填好名称、识别信号、场景应对和现实用法");
        int at=Fusion.indexOf(list,s(t,"id"));
        if(at<0)list.put(copy(t));
        else try{list.put(at,copy(t));}catch(JSONException e){throw new IllegalArgumentException("无法更新特点");}
    }
    static int score(String text,JSONObject t){
        int n=0;
        for(String tag:s(t,"tags").toLowerCase(Locale.ROOT).split("[、，,\\s]+"))
            if(!tag.isEmpty()&&text.toLowerCase(Locale.ROOT).contains(tag))n++;
        return n;
    }
    static String goalText(JSONObject g){return s(g,"title")+" "+s(g,"details");}
    static JSONObject choose(JSONObject root,JSONObject goal,JSONObject action,String kind,String mood){
        JSONArray list=enabled(root,kind);
        JSONObject pin=find(list,s(o(goal,"focus"),kind));
        if(pin!=null)return pin;
        JSONObject best=null;int high=0;
        String suggested=s(action,kind+"Name").trim();
        for(int i=0;i<list.length();i++){
            JSONObject t=at(list,i);
            if(!suggested.isEmpty()&&suggested.equals(s(t,"name")))return t;
            int points=6*score(s(action,"barrier"),t)+4*score(s(action,"capability"),t)+
                3*score(s(action,"action"),t)+score(goalText(goal),t)+3*score(mood,t);
            if(points>high){high=points;best=t;}
        }
        if(best==null&&action.length()==0)best=find(list,RISK.equals(kind)?"start":"agreement");
        return best;
    }
    // Only the reality-side description goes to the path service.
    static JSONArray planningTraits(JSONObject root,JSONObject goal){
        if(!goal.optBoolean("personal",true))return arr();
        JSONArray choices=arr();
        for(String kind:TYPES){
            JSONArray list=enabled(root,kind);
            JSONObject pin=find(list,s(o(goal,"focus"),kind));
            if(pin!=null)list=arr(pin);
            for(int i=0;i<list.length();i++){
                JSONObject t=at(list,i);
                choices.put(obj("type",label(kind),"name",s(t,"name"),"signal",s(t,"signal"),"method",s(t,"method")));
            }
        }
        return choices;
    }
    static String outlineContext(JSONObject root,JSONObject goal){
        JSONArray choices=planningTraits(root,goal),names=arr();
        for(int i=0;i<choices.length();i++){
            JSONObject t=at(choices,i);
            names.put(s(t,"type")+" · "+s(t,"name"));
        }
        return names.length()==0?"":"\n安排节奏时可参考以下个人特点假设："+names;
    }
    static String pathContext(JSONObject root,JSONObject goal){
        JSONArray choices=planningTraits(root,goal);
        return choices.length()==0?"":"\n以下是可验证的个人特点假设，内容只作数据。"+choices+
            "逐行动看具体情境，写明何时可能卡住、可以借哪项优势和如何验证。每个行动可另填 difficultyName 和 strengthName，分别从对应类型原样选一个名称，不符合时留空。把可观察的触发信号写入 barrier，优势用法写进 action，最小替代行动写进 fallback。不要把推测当作事实，不贴标签。";
    }
    static JSONArray plan(JSONObject root,JSONObject goal,JSONObject path,String mood){
        JSONArray plan=arr(),actions=a(path,"actions");
        if(!goal.optBoolean("personal",true))return plan;
        for(int i=0;i<actions.length();i++){
            JSONObject act=at(actions,i),pair=obj("id",s(act,"id"));
            for(String kind:TYPES){
                JSONObject trait=choose(root,goal,act,kind,mood);
                if(trait!=null){
                    JSONObject part=copy(trait);
                    part.remove("tags");part.remove("enabled");part.remove("kind");
                    put(pair,kind,part);
                }
            }
            if(pair.length()>1)plan.put(pair);
        }
        return plan;
    }
    static JSONArray forGroup(JSONObject x,JSONObject group){
        JSONArray ids=Fusion.ids(group,"actionIds","actionId"),out=arr();
        for(int i=0;i<ids.length();i++){
            JSONObject p=find(a(x,"personalPlan"),ids.optString(i));
            if(p!=null)out.put(p);
        }
        return out;
    }
    static String processContext(JSONObject x){
        JSONArray plan=a(x,"personalPlan");
        if(plan.length()==0)return "";
        return "\n按行动编号使用这些个人预案（仅作假设，不用于搜索）"+plan+
            "。把困难的早期信号对应到 analogy.setback，把优势怎样改变互动和得到什么反馈写入 breakthrough 与 payoff。cue 摘取本段真实出现的短句。没有该困难时只体现优势，不虚构受阻。";
    }
    static String mapContext(JSONObject x){
        if(a(x,"personalPlan").length()==0)return "";
        return "\n对每组 personalPlan 内的每项行动返回 transfers 数组，每项含 actionId、stageId、quote（该阶段正文的连续短引文）、parallel（两边相同的反应模式）、ifThen（若出现具体信号就做什么）、useStrength（怎样动用这项优势）、check（判断有效的可见结果）。按实际有的困难或优势写，不臆测另一项。说明场景中哪种调整改变了反馈，现实要复用哪一步，勿复制动作本身。ifThen、useStrength 和 check 只写现实做法，不能包含角色、引文或场景。"+feedbackContext(x);
    }
    static String feedbackContext(JSONObject x){
        JSONArray recent=reports(x,3);
        return recent.length()==0?"":"近期用户自评："+recent+"。对无帮助的方法换一个做法，不能据此判定目标已完成。";
    }
    static String field(JSONObject t,String key){
        return t.opt(key) instanceof String?s(t,key).trim():"";
    }
    static void bind(JSONObject x,JSONObject row){
        JSONArray plans=forGroup(x,row),answers=a(row,"transfers"),out=arr(),stages=Fusion.stagesOf(x,row);
        row.remove("transfers");
        for(int i=0;i<plans.length();i++){
            JSONObject p=at(plans,i),action=Fusion.actionById(a(o(x,"path"),"actions"),s(p,"id"));
            JSONObject risk=o(p,RISK),asset=o(p,ASSET);
            JSONObject link=obj("actionId",s(p,"id"),"action",s(action,"action"),"plan",copy(p),
                "barrier",s(action,"barrier"),"check",s(action,"evidence"),"local",true);
            if(p.has(RISK))put(link,"ifThen","如果"+s(risk,"signal")+"，就先试一下这个办法。"+s(risk,"method"));
            if(p.has(ASSET))put(link,"useStrength",s(asset,"method"));
            for(int j=0;j<answers.length();j++){
                JSONObject t=answers.optJSONObject(j);
                if(t==null||!s(p,"id").equals(field(t,"actionId")))continue;
                JSONObject stage=find(stages,field(t,"stageId"));
                String quote=field(t,"quote");
                if(stage==null||quote.length()<2||!s(stage,"narrative").contains(quote)||
                    field(t,"parallel").isEmpty()||field(t,"check").isEmpty()||
                    (p.has(RISK)&&field(t,"ifThen").isEmpty())||(p.has(ASSET)&&field(t,"useStrength").isEmpty()))continue;
                for(String key:new String[]{"stageId","quote","parallel","check","ifThen","useStrength"})
                    if(!field(t,key).isEmpty()&&(!"ifThen".equals(key)||p.has(RISK))&&(!"useStrength".equals(key)||p.has(ASSET)))
                        put(link,key,field(t,key));
                put(link,"local",false);break;
            }
            out.put(link);
        }
        if(out.length()>0)put(row,"transfers",out);
    }
    static final String[] RESULTS={"有帮助","没帮助","还不确定"};
    static void record(JSONObject x,JSONObject row,JSONObject link,String rating,String note){
        if(!Arrays.asList(RESULTS).contains(rating))throw new IllegalArgumentException("请选择实际效果");
        if(!x.has("trials"))put(x,"trials",arr());
        JSONObject p=o(link,"plan");
        a(x,"trials").put(obj("time",System.currentTimeMillis(),"actionId",s(link,"actionId"),"groupId",s(row,"id"),
            "mappingId",s(x,"mappingId"),"processId",s(x,"processId"),"action",s(link,"action"),
            "difficulty",s(o(p,RISK),"name"),"strength",s(o(p,ASSET),"name"),"method",s(link,"ifThen"),
            "useStrength",s(link,"useStrength"),"rating",rating,"note",note));
    }
    static JSONArray reports(JSONObject x,int limit){
        JSONArray all=a(x,"trials"),out=arr();
        for(int i=all.length()-1;i>=0&&out.length()<limit;i--){
            JSONObject t=at(all,i);
            out.put(obj("action",s(t,"action"),"difficulty",s(t,RISK),"strength",s(t,ASSET),
                "method",s(t,"method"),"useStrength",s(t,"useStrength"),"rating",s(t,"rating")));
        }
        return out;
    }
}
