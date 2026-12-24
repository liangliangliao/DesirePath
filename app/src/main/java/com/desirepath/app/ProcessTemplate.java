package com.desirepath.app;

import org.json.*;
import java.util.regex.*;
import static com.desirepath.app.Jsons.*;

final class ProcessTemplate {
    static final String DEFAULT="按所选角色和参数创作虚构成年人的性爱角色扮演叙事。保持人物身份、视角、场景细节和前后动作连贯，让各阶段自然衔接。";
    static final String HELP="可插入 {{角色}}、{{目标}}、{{情绪}}、{{难度}}、{{阶段数}}、{{路径}}。默认只附加角色与过程参数，目标和路径按需插入。";
    static String render(JSONObject session,String template){
        JSONObject params=o(session,"params"),path=o(session,"path");
        int count=a(path,"actions").length();
        JSONObject values=obj("角色",s(params,"role"),"目标",s(session,"goalTitle"),"情绪",s(params,"emotion"),
            "难度",s(params,"difficulty"),"阶段数",Integer.toString(count),"路径",path.toString());
        Matcher m=Pattern.compile("\\{\\{(角色|目标|情绪|难度|阶段数|路径)\\}\\}").matcher(template.trim().isEmpty()?DEFAULT:template.trim());
        StringBuffer out=new StringBuffer();
        while(m.find())m.appendReplacement(out,Matcher.quoteReplacement(s(values,m.group(1))));
        m.appendTail(out);
        JSONObject scene=copy(params);
        scene.remove("difficulty");
        return out+"\n角色与过程参数："+scene+
            "\n使用 web_search 时只检索通用公开资料，不在搜索词中发送私人数据。"+
            "\n输出 "+count+" 个连续阶段的 JSON，格式为 {\"stages\":[{\"title\":\"阶段名称\",\"narrative\":\"阶段原文\",\"mechanism\":\"阶段变化\"}]}";
    }
}
