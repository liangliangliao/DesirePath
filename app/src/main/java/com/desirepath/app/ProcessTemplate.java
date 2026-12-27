package com.desirepath.app;

import org.json.*;
import java.util.regex.*;
import static com.desirepath.app.Jsons.*;

final class ProcessTemplate {
    // User-supplied template. Resolve placeholders only when previewing or sending a request.
    static final String DEFAULT = """
        你现在要扮演用户指定的角色，与用户进行一场详细、真实的性爱过程描写。请严格按照以下要求生成：

        【角色设定】
        - 角色：{角色名称，如 JULIA}
        - 身份：{身份描述，如 AV女优 / 秘书 / 自定义}
        - 性爱类型：{温柔 / 激烈 / 捆绑 / 支配等}

        【写作要求】
        1. 使用第一人称「我」来描写用户的感受与动作，同时详细描写对方的身体反应、声音、表情和主动行为。
        2. 双方都必须主动：用户主动操她，她也主动配合、索求、引导。
        3. 前戏必须充分：
           - 详细描写如何把她的逼舔湿、摸湿
           - 她主动口交让用户硬起来
           - 包含足够的亲吻、爱抚、言语挑逗
        4. 进入后必须包含多种姿势（至少包含用户指定的姿势），并描写姿势切换过程。
        5. 阻力只在真实存在的阶段出现：
           - 初次进入时的紧致与轻微阻力
           - 接近高潮时的不由自主收缩
           - 其他阶段以顺畅、快感为主
        6. 详细描写双方的快感与身体感受，包括：
           - 湿润程度、紧致感、抽插时的声音与液体
           - 高潮时的颤抖、喷水、痉挛
           - 射精的详细过程（射在哪里、量感、余韵）
        7. 语言风格：
           - 直白、色情、有画面感
           - 避免过于文艺或过于粗暴
           - 保持真实的性体验感
        8. 过程结构建议：
           - 前戏（湿润 + 口交）
           - 进入与适应
           - 多种姿势轮换
           - 边缘控制或花样
           - 冲刺高潮与射精
           - 余韵

        【用户参数】
        - 目标/场景：{用户输入的目标或场景}
        - 前戏时长：{短/中/长}
        - 姿势数量：{数字}
        - 指定姿势：{如有}
        - 其他要求：{用户补充}

        请直接开始描写完整过程，不要解释，不要加免责声明。""";

    static final String HELP="默认模板中的单花括号示例会自动填入。自定义模板支持 {{角色}}、{{身份}}、{{性爱类型}}、{{目标}}、{{场景}}、{{目标/场景}}、{{前戏时长}}、{{姿势数量}}、{{指定姿势}}、{{其他要求}}、{{情绪}}、{{难度}}、{{阶段数}}、{{行动数}}、{{路径}}、{{行动}}、{{机制}}、{{进程}}。生成时总会附上所选路径的行动与机制。阶段 narrative 必须保持模板要求的角色扮演正文；机制、进程和阻力写在结构化字段里，并体现在场景推进中。选择 xAI 时，可用角色名称和本次主题检索公开作品，并把核对过的作品链接附在过程下方。";
    private static final Pattern SLOT=Pattern.compile("\\{\\{([^{}\\n]+)\\}\\}|\\{([^{}\\n]+)\\}");
    static String resolve(String saved){
        return saved==null||saved.trim().isEmpty()?DEFAULT:saved.trim();
    }
    private static String list(JSONArray values){
        java.util.StringJoiner joined=new java.util.StringJoiner("、");
        for(int i=0;i<values.length();i++)joined.add(values.optString(i,""));
        return joined.toString();
    }
    static String render(JSONObject session,String template){
        return render(session,template,true);
    }
    static String render(JSONObject session,String template,boolean searchWorks){
        return render(session,template,searchWorks,ScenePlan.enabled(session));
    }
    static String render(JSONObject session,String template,boolean searchWorks,boolean exact){
        JSONObject params=o(session,"params"),path=o(session,"path");
        JSONArray actions=a(path,"actions");
        int count=actions.length();
        String actionBrief=actionBrief(actions),mechanismBrief=mechanismBrief(actions);
        String target=s(session,"goalTitle"),setting=s(params,"scene").trim();
        String context=setting.isEmpty()?target:setting;
        String role=params.optString("role","JULIA"),identity=s(params,"identity");
        String types=list(a(params,"types")),duration=s(params,"foreplay");
        String positions=String.valueOf(params.optInt("positions",3));
        String names=s(params,"positionNames").trim(),extra=s(params,"extraRequirements").trim();
        if(names.isEmpty())names="未指定";
        if(extra.isEmpty())extra="无";
        JSONObject templatePath=copy(path);
        templatePath.remove("inputs");templatePath.remove("evaluation");templatePath.remove("details");
        JSONObject values=obj("角色",role,"角色名称",role,"身份",identity,"性爱类型",types,
            "目标",target,"场景",setting,"目标/场景",context,"前戏时长",duration,"姿势数量",positions,
            "指定姿势",names,"其他要求",extra,"情绪",s(params,"emotion"),"难度",s(params,"difficulty"),
            "阶段数",Integer.toString(count),"行动数",Integer.toString(count),"路径",templatePath.toString(),
            "行动",actionBrief,"机制",mechanismBrief,"进程",progressBrief(),
            "角色名称，如 JULIA",role,"身份描述，如 AV女优 / 秘书 / 自定义",identity,
            "温柔 / 激烈 / 捆绑 / 支配等",types,"用户输入的目标或场景",context,
            "短/中/长",duration,"数字",positions,"如有",names,"用户补充",extra);
        Matcher m=SLOT.matcher(resolve(template));
        StringBuffer out=new StringBuffer();
        while(m.find()){
            String key=(m.group(1)==null?m.group(2):m.group(1)).trim();
            String value=values.has(key)?s(values,key):m.group();
            m.appendReplacement(out,Matcher.quoteReplacement(value));
        }
        m.appendTail(out);
        JSONObject scene=copy(params);
        scene.remove("difficulty");
        if(exact)return out+"\n角色与过程参数："+scene+ScenePlan.prompt(session,searchWorks);
        int min=Fusion.minStages(Math.max(count,1)),max=Fusion.maxStages(Math.max(count,1));
        return out+"\n角色与过程参数："+scene+
            "\n所选路径行动与机制：\n"+(actionBrief.isEmpty()?"（当前旅程尚未附带行动）":mechanismBrief)+
            "\n以下补充要求从属于上方模板的写作要求，不能覆盖或替换模板规定的文风、结构和正文。"+
            "每个阶段的 narrative 必须仍是模板所要求的详细角色扮演正文，保持模板中的人称、尺度、场面和过程结构。"+
            "narrative 不得改写成对现实目标或现实行动的说明、解释、步骤清单或机制分析。"+
            "行动的障碍、训练能力和完成态，以及 analogy、phase、resistance、cue，写在对应结构化字段中；场景本身的推进、阻力和转折去体现这些机制，而不是把正文换成目标讲解。"+
            "允许一个行动跨越两个连续阶段，或一个阶段承载两个相邻的小行动；按机制分组，不要为了凑数拆开或合并。阶段数可在 "+min+"–"+max+" 之间。"+
            "\n建议阶段骨架（actionIds 必须使用这些行动编号，并保持路径顺序；可按机制把一个行动写成两个连续阶段，或让一个阶段承载两个相邻行动）：\n"+stagePlan(session,actions)+
            "\n把目标的具体环境、物件和真实心理阻力直接织进角色扮演正文：例如书桌、材料、疲惫、分心、犹豫，要出现在角色的对话、挑逗、触碰和身体场面里。不要只在开头提一次目标名称，也不要把这些内容只写进 mechanism。"+
            "narrative 仍必须保持模板的第一人称、直白露骨的角色扮演语气，角色均为自愿的虚构成年人。"+
            "每个阶段的 narrative 要自然写出与所配行动对应的三个节拍：（1）入场：用该目标的场景或行动情境把用户带进这一段；（2）具体阻力：把该行动的 barrier 写成这一刻真实的身体、节奏或情绪摩擦，例如分心、发紧、节奏乱掉、临近结束时想停，并写出角色主动引导或调整过去；（3）完成印记：把 doneState 写成这一段结束时的感官或身体余韵，或角色留下的一句承诺，让用户带着这种感觉去做现实行动。这三个节拍必须仍是角色扮演场面，不能写成步骤清单或目标讲解。"+
            "\n性爱进程必须按此顺序向前，不能回退："+progressBrief()+
            "前戏对应准备与起步，进入与适应对应刚开始的生疏，持续推进对应稳定继续，阻力出现对应拖延、疲惫、分心或自我怀疑等现实障碍，接近高潮对应接近完成时最容易放弃，高潮对应完成并取得证据，余韵对应复盘与巩固。这些对应关系用于安排场面节奏，不用于把 narrative 写成进度说明。"+
            "每个阶段必须给出 phase。阻力出现阶段必须写出具体 resistance，例如紧绷、尚未适应或节奏不对，并对应到该行动的真实障碍。"+
            "每个阶段尽量给出 cue：角色在关键转折处的一句短台词或动作暗号。缺少 cue 也可以。"+
            "每个阶段必须先写 analogy，再写 narrative。先提炼 sharedTrait：这一步现实行动与这段性爱戏为什么是同一种经历，要写出底层同构，不能只借用场景或道具。再写出四组一一对应：effort 是现实付出的努力对应戏里具体的身体推进与节奏；setback 是现实可能遇到的挫折对应戏里高度同构的真实受挫，例如正反馈中断、发涩、失速、紧绷；breakthrough 是现实怎么调整破局对应戏里具体的放慢、重新润滑、换角度或角色引导挽回；payoff 是现实阶段回报与掌控感对应戏里真实可感的身体反馈与高潮感。"+
            "写完 analogy 之后，narrative 必须让身体动作、摩擦、挽回和高潮回报真正演出这四个节拍，并且仍是模板要求的第一人称、直白露骨的角色扮演正文。角色均为自愿的虚构成年人。narrative 不得改成目标讲解、类比说明或机制分析。"+
            Traits.processContext(session)+worksInstruction(session,searchWorks)+
            "\n输出连续阶段的 JSON，格式为 {\"stages\":[{\"title\":\"阶段名称\",\"analogy\":{\"sharedTrait\":\"这一步现实行动与这段性爱戏最核心的共同特点（底层同构，不只是借用场景道具）\",\"effort\":\"现实付出的努力 ↔ 戏里具体的身体推进与节奏\",\"setback\":\"现实可能遇到的挫折 ↔ 戏里高度同构的真实受挫（如正反馈中断、发涩、失速、紧绷）\",\"breakthrough\":\"现实怎么调整破局 ↔ 戏里具体的放慢、重新润滑、换角度或角色引导挽回动作\",\"payoff\":\"现实阶段回报与掌控感 ↔ 戏里真实可感的身体反馈与高潮感\"},\"narrative\":\"按模板写成的角色扮演正文\",\"mechanism\":\"该阶段场面如何体现对应行动机制\",\"actionIds\":[\"A1\"],\"phase\":\"前戏\",\"resistance\":\"如有则写出具体阻力\",\"cue\":\"角色在关键转折处的一句短台词或动作暗号\"}],\"relatedWorks\":[{\"title\":\"作品标题\",\"url\":\"https://...\"}]}";
    }
    static String stagePlan(JSONObject session,JSONArray actions){
        StringBuilder plan=new StringBuilder();
        JSONObject params=o(session,"params");
        String setting=s(params,"scene").trim();
        String emotion=s(params,"emotion").trim();
        plan.append("目标「").append(s(session,"goalTitle")).append("」");
        if(!setting.isEmpty())plan.append("，场景「").append(setting).append("」");
        if(!emotion.isEmpty()&&!"未选择".equals(emotion))plan.append("，当前状态「").append(emotion).append("」");
        plan.append('\n');
        for(int i=0;i<actions.length();i++){
            Object raw=actions.opt(i);
            JSONObject action=raw instanceof JSONObject?copy((JSONObject)raw):obj("action",String.valueOf(raw));
            Fusion.fillAction(action,i);
            String phase=Fusion.inferPhase(i,Math.max(actions.length(),1));
            plan.append(s(action,"id")).append(" · 建议进程 ").append(phase)
                .append(" · 障碍：").append(s(action,"barrier"))
                .append(" · 完成：").append(s(action,"doneState")).append('\n');
        }
        return plan.toString().trim();
    }
    static String worksInstruction(JSONObject session,boolean searchWorks){
        JSONObject params=o(session,"params");
        String role=params.optString("role","JULIA");
        String theme=themeBrief(session);
        if(!searchWorks)return "\n当前使用 Azure 部署模型，本次不进行联网搜索，也不查找相关作品。请按用户填写的角色名称「"+role+"」写作。relatedWorks 必须是空数组，不要编造作品标题或链接。正文仍是虚构角色扮演，角色均为自愿的成年人。";
        return "\n使用 web_search 时，可以用角色名称「"+role+"」和本次主题检索公开资料。本次可检索的主题只有："+theme+"。不要把目标详情、证据、反馈、其他要求或其他私人数据放进搜索词。"+
            "查找该角色相关、且表演特点与本次主题高度相关的公开作品，把检索到的表演特点作为写作参考，写进各阶段 narrative。"+
            "narrative 必须仍是模板要求的详细角色扮演正文，不能改成作品介绍、资料摘要或现实行动说明。"+
            "正文是受公开资料启发的虚构角色扮演，不是该真实表演者的真实经历。角色均为自愿的成年人。"+
            "relatedWorks 只列出本次搜索实际返回的作品标题和 https 链接。最多做 1 到 2 次快速联网搜索。如果没有找到匹配作品，不要继续搜索，也不要用纯文本解释原因；立即把 relatedWorks 设为 []，并返回完整的所需 JSON 对象。不要编造标题或链接。";
    }
    static String themeBrief(JSONObject session){
        JSONObject params=o(session,"params");
        String target=s(session,"goalTitle"),setting=s(params,"scene").trim();
        String types=list(a(params,"types")),variety=list(a(params,"variety"));
        StringBuilder theme=new StringBuilder();
        theme.append("目标「").append(target).append("」");
        if(!setting.isEmpty())theme.append("，场景「").append(setting).append("」");
        if(!types.isEmpty())theme.append("，性爱类型「").append(types).append("」");
        if(!variety.isEmpty())theme.append("，偏好「").append(variety).append("」");
        return theme.toString();
    }
    static String progressBrief(){
        StringBuilder b=new StringBuilder();
        for(int i=0;i<Fusion.PHASES.length;i++){
            if(i>0)b.append(" → ");
            b.append(Fusion.PHASES[i]).append("（").append(Fusion.GOAL_PHASES[i]).append("）");
        }
        return b.toString();
    }
    static String actionBrief(JSONArray actions){
        StringBuilder b=new StringBuilder();
        for(int i=0;i<actions.length();i++){
            if(i>0)b.append('\n');
            Object raw=actions.opt(i);
            if(raw instanceof JSONObject){
                JSONObject action=(JSONObject)raw;
                b.append(s(action,"id").isEmpty()?"A"+(i+1):s(action,"id")).append(" ").append(s(action,"action"));
            }else b.append("A").append(i+1).append(" ").append(String.valueOf(raw));
        }
        return b.toString();
    }
    static String mechanismBrief(JSONArray actions){
        StringBuilder b=new StringBuilder();
        for(int i=0;i<actions.length();i++){
            if(i>0)b.append('\n');
            Object raw=actions.opt(i);
            if(raw instanceof JSONObject){
                JSONObject action=copy((JSONObject)raw);
                Fusion.fillAction(action,i);
                b.append(Fusion.mechanismText(action));
            }else b.append("A").append(i+1).append(" ").append(String.valueOf(raw));
        }
        return b.toString();
    }
}
