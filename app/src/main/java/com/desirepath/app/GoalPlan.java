package com.desirepath.app;

import org.json.*;
import java.util.*;
import static com.desirepath.app.Jsons.*;

/** Compile a single outcome-driven plan into the ordered actions used by the journey. */
final class GoalPlan {
    static final String[] MODES={"自动判断","通用目标","学历与考试","技能实战"};
    static final String[] INTENTS={"准备","初试","练习","纠错","检验","交付","巩固"};
    static boolean detailed(JSONObject path){return path.optInt("planVersion")==1;}
    static String type(JSONObject goal,JSONObject inputs){
        String selected=s(inputs,"mode"),title=s(goal,"title");
        if(!selected.isEmpty()&&!MODES[0].equals(selected))return selected;
        if(title.matches("(?s).*(自考|自学考试|毕业证|学历|考证|资格考试).*"))return MODES[2];
        if(title.matches("(?s).*(软件测试|测试工程师|自学|精通|熟练|掌握|学会|零基础).*"))return MODES[3];
        return MODES[1];
    }
    static boolean diploma(JSONObject goal,String type){
        return MODES[2].equals(type)&&s(goal,"title").matches("(?s).*(自考|自学考试|毕业证|学历).*");
    }
    static boolean testing(JSONObject goal,String type){
        return MODES[3].equals(type)&&s(goal,"title").matches("(?s).*(软件测试|测试工程师).*");
    }
    // Checks are prompts for a gap review. They are not assertions about any jurisdiction.
    static String[][] checks(JSONObject goal,String type){
        if(diploma(goal,type))return new String[][]{
            {"核实省份、层次与专业计划","专业计划|专业考试计划|课程清单|专业代码|考试计划"},
            {"注册、报名及按考期报考","注册|报名|报考|考籍"},
            {"按科目学习和练习","复习|练习|真题|备考|模拟题"},
            {"参加考试与核对成绩","应考|赴考|参考|参加.*考试|查分|成绩"},
            {"核查实践、论文等适用条件","实践|论文|答辩"},
            {"申请毕业并跟进审核","申请毕业|毕业申请|毕业登记|毕业审核|毕业申报|申办毕业"},
            {"领取并核实毕业证书","领证|毕业证|证书|学历信息|领取文凭"}};
        if(testing(goal,type))return new String[][]{
            {"需求分析与风险识别","需求|风险|验收条件"},
            {"设计并执行测试用例","测试用例|用例设计|设计用例|边界值|等价类"},
            {"缺陷报告、复现与回归","缺陷|复现|bug|提单"},
            {"回归验证","回归|复测"},
            {"接口与数据核对","接口|api|http"},
            {"数据库查询验证","sql|数据库"},
            {"自动化与可重复运行","自动化|脚本|持续集成"},
            {"陌生需求下的独立项目验收","独立|陌生|端到端|综合项目|实战项目"}};
        return new String[0][];
    }
    static String guidance(JSONObject goal,String type){
        StringBuilder b=new StringBuilder();
        if(MODES[2].equals(type))b.append("按资格、考期和办理窗口倒排。区分考试通过、申请和实际获证。未提供地区、年份、层次、官方专业计划时先列核验任务，给相对时间和分支，绝不编造课程代码、开考日期、费用、政策或来源。");
        if(diploma(goal,type))b.append("每门课用同一张课程矩阵逐项追踪，区分已通过、免考待核、未过及下次可报。先校验前置学历与转专业规则是否适用。给出一个考期如何选科、每周学习节奏、模拟考试门槛、缺考或未通过怎样改排。实践、论文按当地要求条件处理，毕业申请后单独安排审核跟进、补正、领取毕业证书和核对本人证书信息，最后核验实际毕业结果，确认已经领取毕业证。");
        if(MODES[3].equals(type))b.append("先做基线任务，按示范、独练、反馈、重做、陌生任务独立交付递进。每项技能写清练习环境、输入材料、可检查作品、评分规则与未通过如何再练，禁止用课时替代熟练程度。");
        if(testing(goal,type))b.append("以一个贯穿项目和一次陌生项目验收组织学习。覆盖测试基础与环境、等价类和边界、需求追踪、执行与缺陷闭环、HTTP 接口、SQL 数据核对、自动化脚本和回归、风险与测试报告。用预置缺陷检出、误报、可复现性及独立交付作为评估维度。");
        for(String[] item:checks(goal,type))b.append(" 需落实到行动：").append(item[0]).append("。");
        return b.toString();
    }
    static String request(JSONObject root,JSONObject goal,JSONObject inputs,JSONArray history,String feedback){
        String mode=type(goal,inputs);
        JSONObject user=obj("目标",s(goal,"title"),"背景与约束",s(goal,"details"),"类型",mode,
            "已知条件",inputs,"同目标历史",history,"本次修订要求",feedback);
        JSONObject old=goal.has("proposal")?o(goal,"proposal"):o(goal,"plan");
        if(detailed(old)){
            put(user,"原计划",brief(old));
            put(user,"上次检查待补",a(old,"gaps"));
            if(old.has("evaluation"))put(user,"反向核验意见",o(old,"evaluation"));
        }
        return "你是负责把目标做成的计划师。只交付一份可执行的完整计划。先定义最终真实结果和能证明它的材料，再从结果倒推必要条件、依赖、可控任务、外部审批及失败分支，最后按可执行顺序输出。"+
            "对照原目标逐条查漏。每个里程碑的交付应当能支撑下一步，写清前置条件和验收门槛，未达标如何退回补救。最后一个行动必须实际验证最终结果，而非总结、申请或打卡。"+
            "从用户起点安排到终点。期限或时间预算不够就列出差额和替代时程，不承诺成功。条件不全也给出有条件的全程计划，把影响路径的未知信息写入核验清单，说明向谁查及结果如何改变安排。"+
            "给第一天的第一步、每周固定安排、阶段起止窗口、每次时长与频率。长周期重复训练写清逐轮变更、停止标准和例外处理，不能把多项独立交付塞进同一行动。"+
            "按目标复杂程度决定项数。每项写成可照做的操作，含具体输入、步骤、产物和通过标准。action 用独特、自然、简短的动宾短语（例如核对课程清单），evidence 用具体成果短名（例如缺考标记表），详细操作放 how。"+
            "moment 从"+Arrays.toString(INTENTS)+"中按该项真正的任务性质选。总量按周核算，weeklyMinutes 是最忙一周的预计投入分钟数。"+
            guidance(goal,mode)+Traits.pathContext(root,goal)+"\n用户数据："+user+
            "\n只返回 JSON。所有文字字段非空。verify 写需要确认的事项和查证途径，已确认则写依据。结构为 "+
            "{\"plan\":{\"title\":\"计划名\",\"success\":\"最终验收标准\",\"strategy\":\"为什么这条路线足够，哪些因素不可控\",\"assumptions\":\"假设与可行性\",\"verify\":\"核验与分支\",\"schedule\":\"总周期和每周时间表\",\"weeklyMinutes\":300,\"first\":\"今天立即做什么\",\"review\":\"何时对照什么调整\",\"milestones\":[{\"title\":\"里程碑\",\"period\":\"相对或实际起止\",\"requires\":\"前提\",\"gate\":\"阶段过关条件\",\"actions\":[{\"action\":\"唯一动作短语\",\"how\":\"操作步骤\",\"when\":\"时段、时长、频率\",\"evidence\":\"成果短名\",\"doneState\":\"可观察的通过标准\",\"barrier\":\"具体阻碍\",\"fallback\":\"没通过就如何补救和重测\",\"capability\":\"所用能力短语\",\"moment\":\"准备\"}]}]}}";
    }
    static JSONArray brief(JSONObject plan){
        JSONArray out=arr(),actions=a(plan,"actions");
        for(int i=0;i<actions.length();i++){
            JSONObject act=at(actions,i);
            out.put(obj("id",s(act,"id"),"milestone",s(act,"milestone"),"action",s(act,"action"),
                "how",s(act,"how"),"when",s(act,"when"),"pass",s(act,"doneState"),"evidence",s(act,"evidence")));
        }
        return out;
    }
    static String auditPrompt(JSONObject goal,JSONObject p){
        JSONObject input=obj("goal",s(goal,"title"),"constraints",s(goal,"details"),"startingPoint",o(p,"inputs"),
            "success",s(p,"success"),"external",s(p,"verify"),"schedule",s(p,"schedule"),"peakMinutes",p.optInt("weeklyMinutes"),
            "assumptions",s(p,"assumptions"),"milestones",a(p,"milestones"),"actions",a(p,"actions"),"flags",a(p,"gaps"));
        return "作为独立验收人，假设所有行动已经完成但用户仍未达到原目标，先提出一个最可信的反例。"+
            "从原目标独立倒推必要条件，逐一核查有什么行动能够提供达标证据，包括计划完全漏掉的条件。核算时间、依赖顺序、外部审批与补救机会。"+
            "仅看过课程、花了时间、提交了申请不等于最终成果。外部事实未给依据则标为待查。不许杜撰来源。"+
            "返回 JSON {\"counterexample\":\"最可能仍会失败的情形\",\"checks\":[{\"condition\":\"必要条件\",\"actionIds\":[\"A1\"],\"status\":\"已安排或缺失或待查\",\"reason\":\"凭什么能达到或为什么达不到\",\"fix\":\"补救或核实办法\"}]}。缺失时用空数组，编号仅用原计划已有的行动。数据："+input;
    }
    static JSONObject audit(JSONObject p,JSONObject response){
        JSONArray rows=a(response,"checks"),checked=arr();
        if(rows.length()==0)throw new IllegalArgumentException("未返回必要条件核验项");
        int issues=0;
        for(int i=0;i<rows.length();i++){
            JSONObject row=at(rows,i);
            String status=required(row,"status","反向核验");
            if(!Arrays.asList("已安排","待查","缺失").contains(status))throw new IllegalArgumentException("未识别的核验状态");
            JSONArray ids=a(row,"actionIds");
            for(int k=0;k<ids.length();k++)Fusion.actionById(a(p,"actions"),ids.optString(k));
            if(status.equals("已安排")&&ids.length()==0)throw new IllegalArgumentException("已安排的条件必须有对应行动");
            if(!status.equals("已安排"))issues++;
            JSONObject entry=obj("status",status,"actionIds",copy(ids));
            for(String key:new String[]{"condition","reason","fix"})put(entry,key,required(row,key,"反向核验"));
            checked.put(entry);
        }
        return obj("counterexample",required(response,"counterexample","反向核验"),"checks",checked,"issues",issues);
    }
    static String required(JSONObject source,String field,String where){
        String v=source.opt(field) instanceof String?s(source,field).trim():"";
        if(v.isEmpty())throw new IllegalArgumentException(where+" 缺少 "+field);
        return v;
    }
    static JSONObject compile(JSONObject response,JSONObject goal,JSONObject inputs){
        JSONObject raw=response.optJSONObject("plan");
        if(raw==null)raw=response;
        String mode=type(goal,inputs);
        JSONObject path=obj("id",id(),"planVersion",1,"mode",mode,"created",System.currentTimeMillis(),
            "goalTitle",s(goal,"title"),"details",s(goal,"details"),"inputs",copy(inputs));
        for(String k:new String[]{"title","success","strategy","assumptions","verify","schedule","first","review"})
            put(path,k,required(raw,k,"计划"));
        int minutes=raw.optInt("weeklyMinutes");
        if(minutes<=0||minutes>7*24*60)throw new IllegalArgumentException("请让模型重新核算每周投入分钟数");
        put(path,"weeklyMinutes",minutes);
        JSONArray groups=a(raw,"milestones"),actions=arr(),milestones=arr();
        Set<String> names=new HashSet<>();
        if(groups.length()==0)throw new IllegalArgumentException("计划没有里程碑");
        for(int m=0;m<groups.length();m++){
            JSONObject group=at(groups,m),stage=obj("id","M"+(m+1),"start",actions.length());
            String where="里程碑 "+(m+1);
            for(String k:new String[]{"title","period","requires","gate"})put(stage,k,required(group,k,where));
            JSONArray tasks=a(group,"actions");
            if(tasks.length()==0)throw new IllegalArgumentException(where+" 尚未安排具体行动");
            for(int j=0;j<tasks.length();j++){
                JSONObject task=at(tasks,j);
                String aid="A"+(actions.length()+1);
                JSONObject act=obj("id",aid,"milestone",s(stage,"title"),"milestoneId",s(stage,"id"),
                    "period",s(stage,"period"),"after",actions.length()==0?"":"A"+actions.length());
                for(String k:new String[]{"action","how","when","evidence","doneState","barrier","fallback","capability"})
                    put(act,k,required(task,k,where+" · "+aid));
                String name=Planning.normalize(s(act,"action"));
                if(name.length()<2||!names.add(name))throw new IllegalArgumentException(aid+" 行动名过短或重复，请区分具体交付物");
                for(String k:new String[]{"difficultyName","strengthName","moment"})if(task.opt(k) instanceof String)put(act,k,s(task,k).trim());
                if(j==tasks.length()-1)put(act,"gate",s(stage,"gate"));
                actions.put(act);
            }
            put(stage,"end",actions.length()-1);
            milestones.put(stage);
        }
        put(path,"actions",actions);put(path,"milestones",milestones);
        put(path,"reason",s(path,"strategy"));put(path,"tradeoff",s(path,"assumptions"));
        put(path,"proof",s(at(actions,actions.length()-1),"evidence"));
        put(path,"gaps",gaps(goal,path));
        return path;
    }
    static JSONArray gaps(JSONObject goal,JSONObject path){
        JSONArray gaps=arr(),acts=a(path,"actions");
        int budget=o(path,"inputs").optInt("budgetMinutes");
        if(budget>0&&path.optInt("weeklyMinutes")>budget)
            gaps.put("最忙一周超出可用时间 "+(path.optInt("weeklyMinutes")-budget)+" 分钟，请降低周负荷或调整周期");
        StringBuilder text=new StringBuilder();
        for(int i=0;i<acts.length();i++){
            JSONObject act=at(acts,i);
            for(String k:new String[]{"action","how","evidence","doneState","fallback"})text.append(s(act,k)).append(' ');
        }
        String actual=text.toString().toLowerCase(Locale.ROOT);
        for(String[] item:checks(goal,s(path,"mode")))
            if(!java.util.regex.Pattern.compile(item[1]).matcher(actual).find())gaps.put("未识别到具体行动 · "+item[0]);
        JSONObject last=at(acts,acts.length()-1);
        String end=s(last,"action")+" "+s(last,"evidence")+" "+s(last,"doneState");
        boolean received=end.matches("(?s).*(领证|领取|取得|拿到|已获|已领|收到|获取|查验|验真|已发放|可查|核验证书|核对证书|证书核验|证书信息一致).*")
            &&end.matches("(?s).*(毕业证|证书|学历信息|领证|领取文凭).*");
        boolean applicationOnly=s(last,"evidence").matches("(?s).*(申请表|申请回执|受理单|受理回执|提交截图).*");
        if(diploma(goal,s(path,"mode"))&&(!received||applicationOnly))
            gaps.put("最后一步没有明确核实毕业结果，申请受理不能替代获证");
        if(testing(goal,s(path,"mode"))&&!end.matches("(?s).*(实战|独立|交付|验收|陌生|项目|报告).*"))
            gaps.put("最后一步应有能够独立完成测试工作的实战证据");
        return gaps;
    }
    static boolean current(JSONObject goal,JSONObject plan){
        return s(goal,"title").equals(s(plan,"goalTitle"))&&s(goal,"details").equals(s(plan,"details"));
    }
    static Set<String> done(JSONObject goal,JSONObject path){
        Set<String> ids=new HashSet<>();if(goal==null)return ids;JSONArray entries=a(goal,"evidence");
        for(int i=0;i<entries.length();i++){
            JSONObject row=at(entries,i);
            if(s(path,"id").equals(s(row,"planId"))&&!s(row,"actionId").isEmpty())ids.add(s(row,"actionId"));
        }
        return ids;
    }
    static void credit(JSONObject goal,String key,JSONObject path,String actionId){
        JSONArray entries=a(goal,"evidence");
        for(int i=entries.length()-1;i>=0;i--){
            JSONObject e=at(entries,i);
            if(key.equals(s(e,"key"))){put(e,"planId",s(path,"id"));put(e,"actionId",actionId);return;}
        }
    }
}
