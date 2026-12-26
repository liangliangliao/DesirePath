package com.desirepath.app;

import android.app.AlertDialog;
import android.widget.*;
import org.json.*;
import java.util.*;
import static com.desirepath.app.Jsons.*;

final class TraitScreens {
    final MainActivity ui;
    TraitScreens(MainActivity ui){this.ui=ui;}
    void write(JSONObject target,String key,Object value){
        Object old=target.opt(key);
        put(target,key,value);
        try{ui.save();}catch(RuntimeException e){
            if(old==null)target.remove(key);else put(target,key,old);
            throw e;
        }
    }
    void saveList(JSONArray list,Runnable back){
        write(ui.data,"traits",list);
        list(back);
    }
    void list(Runnable back){
        ui.screen("我的特点","困难与优势都可以修改，也可以停用",back,false);
        LinearLayout top=ui.card();
        ui.paragraph(top,"把这些当作待验证的习惯。先选最近真的出现过的信号，再按自己的经验改写应对办法。");
        ui.muted(top,"改动用于后续推理和新旅程。已有旅程保留原预案，映射前可更新。");
        JSONArray entries=Traits.all(ui.data);
        for(String kind:Traits.TYPES){
            LinearLayout head=ui.card();
            ui.heading(head,Traits.label(kind)+" · "+Traits.enabled(ui.data,kind).length()+" 项启用");
            ui.btn(head,"新增"+Traits.label(kind),true,()->editor(Traits.entry(id(),kind,"","","","",""),back));
            for(int i=0;i<entries.length();i++){
                JSONObject t=at(entries,i);
                if(!kind.equals(s(t,"kind")))continue;
                LinearLayout c=ui.card();
                ui.heading(c,s(t,"name"));
                ui.paragraph(c,s(t,"signal"));
                ui.label(c,"场景中的办法");ui.muted(c,s(t,"scene"));
                ui.label(c,"现实中可以试");ui.paragraph(c,s(t,"method"));
                CheckBox on=ui.check(c,"参与自动匹配",t.optBoolean("enabled",true));
                on.setOnCheckedChangeListener((v,value)->ui.perform(()->{
                    JSONArray next=copy(entries);
                    put(find(next,s(t,"id")),"enabled",value);saveList(next,back);
                }));
                ui.btn(c,"编辑"+Traits.label(kind),false,()->editor(t,back));
            }
        }
        ui.btn(ui.body,"恢复全部默认特点",false,()->new AlertDialog.Builder(ui).setTitle("恢复默认特点？")
            .setMessage("会替换当前自定义列表。已保存的旅程和历史版本保持不变。")
            .setNegativeButton("取消",null).setPositiveButton("恢复",(d,w)->ui.perform(()->saveList(Traits.defaults(),back))).show());
    }
    void editor(JSONObject t,Runnable back){
        String kind=s(t,"kind");
        ui.screen("编辑"+Traits.label(kind),"用一个可观察的信号描述自己",()->list(back),false);
        LinearLayout c=ui.card();
        EditText name=ui.edit(c,"名称",s(t,"name"),"例如 临到开始又犹豫",false);
        EditText signal=ui.edit(c,"怎么知道它出现了",s(t,"signal"),"我当时在想什么或做什么",true);
        EditText scene=ui.edit(c,"亲密场景中的应对或优势用法",s(t,"scene"),"哪种调整能让彼此更舒服",true);
        EditText method=ui.edit(c,"现实中可借用的做法",s(t,"method"),"当这个信号出现，下一步做什么",true);
        EditText tags=ui.edit(c,"自动匹配关键词（选填）",s(t,"tags"),"用空格或逗号分隔",true);
        CheckBox enabled=ui.check(c,"启用这项特点",t.optBoolean("enabled",true));
        ui.btn(c,"保存特点",true,()->ui.perform(()->{
            JSONObject edited=Traits.entry(s(t,"id"),kind,ui.val(name),ui.val(signal),ui.val(scene),ui.val(method),ui.val(tags));
            put(edited,"enabled",enabled.isChecked());
            JSONArray next=copy(Traits.all(ui.data));
            Traits.saveEntry(next,edited);saveList(next,back);
        }));
        int index=Fusion.indexOf(Traits.all(ui.data),s(t,"id"));
        if(index>=0)ui.btn(c,"删除这项特点",false,()->new AlertDialog.Builder(ui).setTitle("删除这项特点？")
            .setMessage("原有旅程和历史记录仍会保留它。")
            .setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->ui.perform(()->{
                JSONArray next=copy(Traits.all(ui.data));next.remove(index);saveList(next,back);
            })).show());
    }
    void goalCard(JSONObject g){
        LinearLayout c=ui.card();ui.heading(c,"这个目标可能卡在哪里？");
        if(g.optBoolean("personal",true)){
            for(String kind:Traits.TYPES){
                JSONObject t=Traits.choose(ui.data,g,obj(),kind,s(o(g,"params"),"emotion"));
                if(t==null)continue;
                boolean fixed=s(t,"id").equals(s(o(g,"focus"),kind));
                ui.label(c,(fixed?"已指定":"可以先观察")+" · "+Traits.label(kind)+" · "+s(t,"name"));
                ui.paragraph(c,s(t,"signal"));
                ui.muted(c,s(t,"method"));
            }
            ui.muted(c,"路径服务会收到启用的现实特点。过程与映射服务会收到本次匹配的特点和场景办法。可在本目标关闭。");
        }else ui.muted(c,"本目标已关闭个人特点匹配。");
        ui.btn(c,"选择本目标的困难和优势",false,()->focus(g));
        ui.btn(c,"编辑我的特点",false,()->list(()->ui.goalDetail(g)));
    }
    void focus(JSONObject g){
        ui.screen("目标侧重点",s(g,"title"),()->ui.goalDetail(g),false);
        LinearLayout c=ui.card();
        CheckBox enabled=ui.check(c,"为此目标启用个人特点",g.optBoolean("personal",true));
        ui.muted(c,"自动匹配会根据每步的障碍与所需能力选择。指定后，这个目标的每一步都优先使用你选的特点。");
        Map<String,Spinner> spinners=new LinkedHashMap<>();
        Map<String,JSONArray> choices=new LinkedHashMap<>();
        for(String kind:Traits.TYPES){
            JSONArray list=Traits.enabled(ui.data,kind);
            choices.put(kind,list);
            String[] names=new String[list.length()+1];names[0]="按行动自动匹配";
            for(int i=0;i<list.length();i++)names[i+1]=s(at(list,i),"name");
            Spinner spinner=ui.select(c,Traits.label(kind),names,names[0]);
            spinner.setSelection(1+Fusion.indexOf(list,s(o(g,"focus"),kind)));
            spinners.put(kind,spinner);
        }
        ui.btn(c,"保存本目标的选择",true,()->ui.perform(()->{
            JSONObject pins=obj();
            for(String kind:Traits.TYPES){
                int index=spinners.get(kind).getSelectedItemPosition()-1;
                if(index>=0)put(pins,kind,s(at(choices.get(kind),index),"id"));
            }
            boolean was=g.optBoolean("personal",true);
            put(g,"personal",enabled.isChecked());
            try{write(g,"focus",pins);}catch(RuntimeException e){put(g,"personal",was);throw e;}
            ui.goalDetail(g);
        }));
    }
    String names(JSONObject p){
        ArrayList<String> labels=new ArrayList<>();
        for(String kind:Traits.TYPES)if(p.has(kind))labels.add(s(o(p,kind),"name"));
        return String.join("  ·  ",labels);
    }
    void pathCard(LinearLayout c,JSONObject g,JSONObject path){
        JSONArray plan=Traits.plan(ui.data,g,path,s(o(g,"params"),"emotion"));
        if(plan.length()==0)return;
        ui.label(c,"本路径可能用到的特点");
        for(int i=0;i<plan.length();i++){
            JSONObject p=at(plan,i);ui.muted(c,s(p,"id")+"  "+names(p));
        }
    }
    void showPlan(LinearLayout c,JSONArray plan){
        ui.heading(c,"这次怎样借用经验");
        for(int i=0;i<plan.length();i++){
            JSONObject p=at(plan,i);
            ui.label(c,s(p,"id")+"  "+names(p));
            for(String kind:Traits.TYPES)if(p.has(kind)){
                JSONObject t=o(p,kind);
                ui.muted(c,"场景中 · "+s(t,"scene"));
                ui.paragraph(c,"现实中 · "+s(t,"method"));
            }
        }
    }
    void sessionPlan(LinearLayout c,JSONObject x){
        JSONArray plan=a(x,"personalPlan");
        if(plan.length()>0)ui.btn(c,"查看本次个人预案（"+plan.length()+" 项行动）",false,()->{
            ui.screen("本次个人预案",s(x,"goalTitle"),()->ui.openSession(x),false);
            showPlan(ui.card(),plan);
        });
        JSONObject goal=ui.goalBy(s(x,"primary"));
        if(goal==null)return;
        JSONArray latest=Traits.plan(ui.data,goal,o(x,"path"),s(o(x,"params"),"emotion"));
        if(plan.toString().equals(latest.toString()))return;
        boolean mapped=a(x,"mapping").length()>0;
        ui.btn(c,mapped?"按最新特点重新映射":"更新本次个人预案",false,()->ui.perform(()->{
            JSONObject next=copy(x);put(next,"personalPlan",latest);
            if(mapped)ui.mapWithPlan(x,next,0,"");
            else ui.replaceSession(x,next);
        }));
    }
    void showLinks(LinearLayout c,JSONObject row){
        JSONArray links=a(row,"transfers");
        for(int i=0;i<links.length();i++){
            JSONObject t=at(links,i),p=o(t,"plan");
            ui.heading(c,s(t,"actionId")+" · "+s(t,"action"));
            ui.label(c,names(p));
            if(t.optBoolean("local")){
                ui.muted(c,"本地预案 · 未核对到对应原句");
                for(String kind:Traits.TYPES)if(p.has(kind))ui.muted(c,"场景中可试 · "+s(o(p,kind),"scene"));
            }else{
                ui.muted(c,s(t,"stageId")+" 原句 · “"+s(t,"quote")+"”");
                ui.paragraph(c,s(t,"parallel"));
            }
            ui.muted(c,"可能的阻碍 · "+s(t,"barrier"));
            if(!s(t,"ifThen").isEmpty())ui.paragraph(c,s(t,"ifThen"));
            if(!s(t,"useStrength").isEmpty())ui.paragraph(c,"借用优势 · "+s(t,"useStrength"));
            ui.muted(c,"验证方法 · "+s(t,"check"));
        }
    }
    void rate(JSONObject x,JSONObject row,EditText evidence){
        JSONArray links=a(row,"transfers");
        for(int i=0;i<links.length();i++){
            JSONObject t=at(links,i);
            LinearLayout c=ui.card();ui.heading(c,"方法有用吗？ · "+s(t,"actionId"));
            ui.muted(c,names(o(t,"plan"))+"\n没做完也可以记。记录不会增加进度，补充说明只保存在本地和导出文件中。");
            EditText note=ui.edit(c,"实际发生了什么（选填）","","哪个调整起作用，或哪里仍卡住",true);
            TextView state=ui.txt("",13,MainActivity.GOLD,false);ui.add(c,state,4);
            JSONArray trials=a(x,"trials");
            for(int k=trials.length()-1;k>=0;k--){
                JSONObject trial=at(trials,k);
                if(s(t,"actionId").equals(s(trial,"actionId"))&&s(x,"mappingId").equals(s(trial,"mappingId"))){
                    state.setText("上次记录 · "+s(trial,"rating")+"  "+s(trial,"note"));break;
                }
            }
            LinearLayout buttons=new LinearLayout(ui);ui.add(c,buttons,4);
            for(String value:Traits.RESULTS){
                Button b=ui.button(value,false,()->ui.perform(()->{
                    JSONArray previous=copy(a(x,"trials"));
                    Traits.record(x,row,t,value,ui.val(note));
                    try{write(x,"noteDraft",ui.val(evidence));}catch(RuntimeException e){put(x,"trials",previous);throw e;}
                    state.setText("已记录 · "+value+"  "+ui.val(note));note.setText("");
                }));
                b.setPadding(0,0,0,0);b.setTextSize(13);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(2,0,2,0);buttons.addView(b,lp);
            }
        }
    }
    void summary(JSONObject x){
        JSONArray trials=a(x,"trials");
        if(trials.length()==0)return;
        LinearLayout c=ui.card();ui.heading(c,"方法试用记录 · "+trials.length()+" 次");
        for(int i=trials.length()-1;i>=0;i--){
            JSONObject t=at(trials,i);
            ui.label(c,ui.date(t.optLong("time"))+" · "+s(t,"mappingId")+" · "+s(t,"rating"));
            ui.paragraph(c,s(t,"action"));
            ui.muted(c,String.join(" ",s(t,"difficulty"),s(t,"strength")).trim());
            ui.paragraph(c,s(t,"method"));ui.paragraph(c,s(t,"useStrength"));ui.muted(c,s(t,"note"));
        }
    }
}
