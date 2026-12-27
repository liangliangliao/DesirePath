package com.desirepath.app;

import android.app.*;
import android.text.*;
import android.text.method.LinkMovementMethod;
import android.text.style.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import static com.desirepath.app.Jsons.*;

final class SceneScreens {
    final MainActivity ui;
    SceneScreens(MainActivity ui){this.ui=ui;}
    void run(JSONObject x){
        JSONObject draft=o(x,"sceneDraft");
        String provider=ui.processProvider();
        if(draft.has("provider")&&!provider.equals(s(draft,"provider"))){
            ui.toast("草稿来自 "+Providers.label(s(draft,"provider"))+"，请切回该服务继续，或清除分段草稿");return;
        }
        String prompt=ui.renderProcess(x);
        JSONArray ids=ScenePlan.pending(x);
        String batch=Fusion.joinIds(ids);
        ui.runProcessAi(ids,"编写并核对 "+batch,prompt,response->{
            JSONObject next=copy(x);
            JSONArray complete=ScenePlan.accept(next,response,provider);
            JSONObject pending=o(next,"sceneDraft");
            if(complete.length()==0){
                ui.replaceSession(x,next);
                int saved=ScenePlan.accepted(next)-ScenePlan.accepted(x);
                if(saved==ids.length())run(next);
                else if(pending.optBoolean("splitRepair")){
                    String first=ScenePlan.pending(next).optString(0);
                    new AlertDialog.Builder(ui).setTitle("本批已保存 "+saved+" / "+ids.length()+" 段")
                        .setMessage(first+" · "+s(o(pending,"errors"),first)+"。继续后会逐项补写本批未通过的段落，再按原顺序生成后续内容。每次请求可能单独计费。")
                        .setNegativeButton("稍后继续",null).setPositiveButton("从 "+first+" 继续",(d,w)->ui.perform(()->run(next))).show();
                }else ui.toast("本批已保存 "+saved+" / "+ids.length()+" 段，可继续补写未通过项");
                return;
            }
            put(next,"process",complete);
            Works.attach(next,pending);
            ui.markProcessProvider(next);
            ui.markMappingProvider(next);
            put(next,"mapping",ScenePlan.primaryMapping(next));
            put(next,"status","ready");next.remove("mappingMismatch");next.remove("sceneDraft");
            boolean fresh=a(x,"process").length()==0;
            Archive.recordProcess(next,fresh?"generate":"regenerate");
            Archive.recordMapping(next,fresh?"map":"remap");
            ui.replaceSession(x,next);
        });
    }
    void controls(JSONObject x,LinearLayout c){
        int n=ScenePlan.actions(x).length(),done=ScenePlan.accepted(x);
        boolean current=a(x,"process").length()>0;
        if(current&&ScenePlan.enabled(x)){
            int verified=0;
            for(int i=0;i<n;i++){
                JSONObject stage=a(x,"process").optJSONObject(i);
                if(stage!=null&&ScenePlan.matches(stage,at(ScenePlan.actions(x),i)))verified++;
            }
            ui.label(c,"正文核对 · "+verified+" / "+n+" 项行动与成果");
            ui.progress(c,verified*100/Math.max(n,1));
            ui.muted(c,"点正文中的金色短句可查看对应行动。核对确认用词和位置，实际联系是否贴切仍可自行审阅。");
            ui.btn(c,"连贯阅读完整正文",true,()->read(x,a(x,"process"),()->ui.openSession(x)));
            if(a(x,"mapping").length()>0)ui.btn(c,"开始实际行动",false,()->ui.perform(()->ui.activate(x)));
            ui.btn(c,"按行动查找正文位置",false,()->index(x));
        }
        if(current&&!ScenePlan.enabled(x))ui.muted(c,"保留了旧版过程。重新生成后将逐项核对动作和成果。");
        if(x.optInt("cursor")!=0)return;
        boolean draft=x.has("sceneDraft");
        if(draft){
            ui.label(c,"分段草稿 · 已保存 "+done+" / "+n+" 项");
            JSONObject errors=o(o(x,"sceneDraft"),"errors");
            for(Iterator<String> keys=errors.keys();keys.hasNext();){
                String id=keys.next();ui.muted(c,id+" · "+s(errors,id));
            }
            ui.btn(c,"清除分段草稿",false,()->new AlertDialog.Builder(ui).setTitle("清除未完成的草稿？")
                .setMessage("已完成的过程和映射版本不受影响。").setNegativeButton("取消",null)
                .setPositiveButton("清除",(d,w)->ui.perform(()->{JSONObject next=copy(x);next.remove("sceneDraft");ui.replaceSession(x,next);})).show());
        }
        boolean split=o(x,"sceneDraft").optBoolean("splitRepair");
        if(split)ui.label(c,"下次单独补写 · "+Fusion.joinIds(ScenePlan.pending(x)));
        ui.muted(c,"每批最多 "+ScenePlan.BATCH+" 项，预计还需 "+ScenePlan.remainingRequests(x)+" 次请求。分批自动继续并保存。"+(ui.processUsesAzure()?"":"xAI 每批使用联网搜索，可能分别计费。"));
        ui.btn(c,draft?"继续生成待写段落":current?"重新生成正文和主目标映射":"生成全部正文和主目标映射",!current||draft,()->ui.perform(()->run(x)));
    }
    void read(JSONObject x,JSONArray stages,Runnable back){
        ui.screen("完整正文",s(x,"goalTitle"),back,false);
        LinearLayout l=ui.card();
        ui.muted(l,"点带下划线的原句查看现实行动、时机和过关条件。");
        for(int i=0;i<stages.length();i++)paragraph(l,x,at(stages,i));
        ui.btn(l,"返回",false,back);
    }
    void index(JSONObject x){
        ui.screen("行动与原文",s(x,"goalTitle"),()->ui.openSession(x),false);
        JSONArray acts=ScenePlan.actions(x),stages=a(x,"process");
        for(int i=0;i<acts.length();i++){
            JSONObject act=at(acts,i),stage=stages.optJSONObject(i);LinearLayout c=ui.card();
            ui.label(c,s(act,"milestone")+" · "+s(act,"id"));
            ui.heading(c,s(act,"action"));
            if(stage==null||!ScenePlan.matches(stage,act)){ui.muted(c,"本段未通过核对");continue;}
            ui.muted(c,s(stage,"id")+" · "+s(stage,"phase")+" · "+s(stage,"placement"));
            ui.paragraph(c,"“"+s(stage,"cue")+"”");
            ui.muted(c,s(stage,"effect"));
            ui.btn(c,"对照完整段落和计划",false,()->detail(x,stage,act));
            if(x.optInt("cursor")==0&&!x.has("sceneDraft"))
                ui.btn(c,"调整切入时机 · 只重写此段",false,()->rewrite(x,act,stage));
        }
    }
    void rewrite(JSONObject x,JSONObject act,JSONObject stage){
        ui.screen("调整切入时机",s(act,"action"),()->index(x),false);
        LinearLayout c=ui.card();ui.paragraph(c,s(stage,"narrative"));
        ui.muted(c,"保持计划顺序，改写这一段和对应主目标映射。该段的深入调整和次要目标需重新核对，旧版仍可从历史恢复。");
        Spinner where=ui.select(c,"希望在什么时刻引出行动",ScenePlan.PLACEMENT,s(stage,"placement"));
        EditText note=ui.edit(c,"想让哪处联系更强（可选）","","例如 先出现漏项，再用清单发现原因",true);
        ui.btn(c,"让 AI 单独改写",true,()->ui.perform(()->{
            String provider=ui.processProvider();
            if(!s(x,"processProviderUsed").isEmpty()&&!provider.equals(s(x,"processProviderUsed")))
                throw new IllegalArgumentException("请先切回生成这份过程的服务");
            JSONObject next=ScenePlan.rewriteDraft(x,s(act,"id"),ui.val(where),ui.val(note));
            ui.runProcessAi(ScenePlan.pending(next),"改写 "+s(act,"id"),ui.renderProcess(next),response->{
                JSONObject candidate=copy(next);
                ui.markProcessProvider(candidate);ui.markMappingProvider(candidate);
                ScenePlan.finishRewrite(candidate,response,provider);
                ui.replaceSession(x,candidate);
            });
        }));
    }
    void detail(JSONObject x,JSONObject stage,JSONObject act){
        LinearLayout panel=ui.vertical();panel.setBackgroundColor(MainActivity.PANEL);
        panel.setPadding(ui.dp(18),ui.dp(18),ui.dp(18),ui.dp(12));
        ui.label(panel,s(act,"milestone")+" · "+s(act,"period"));
        ui.paragraph(panel,s(stage,"narrative"));
        if(!s(stage,"operation").isEmpty())ui.muted(panel,"操作原词 · "+s(stage,"operation"));
        ui.label(panel,"为什么在这里");ui.paragraph(panel,s(stage,"mechanism"));
        ui.label(panel,"转到现实");ui.plans.task(panel,act,GoalPlan.done(ui.goalBy(s(x,"primary")),o(x,"path")).contains(s(act,"id")));
        if(!s(act,"gate").isEmpty())ui.muted(panel,"过关条件 · "+s(act,"gate"));
        ScrollView scroll=new ScrollView(ui);scroll.addView(panel);
        new AlertDialog.Builder(ui).setTitle(s(act,"id")+" · "+s(act,"action")).setView(scroll).setPositiveButton("返回",null).show();
    }
    void paragraph(LinearLayout layout,JSONObject x,JSONObject stage){
        String body=s(stage,"narrative"),cue=s(stage,"cue");
        JSONObject act=find(ScenePlan.actions(x),s(stage,"actionId"));
        if(act==null||!ScenePlan.matches(stage,act)){ui.paragraph(layout,body);return;}
        int start=body.indexOf(cue);
        SpannableString rich=new SpannableString(body);
        rich.setSpan(new ClickableSpan(){
            @Override public void onClick(View v){detail(x,stage,act);}
            @Override public void updateDrawState(TextPaint p){p.setColor(MainActivity.GOLD);p.setUnderlineText(true);}
        },start,start+cue.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        String proof=s(act,"evidence");int hit=body.lastIndexOf(proof);
        if(hit>=0&&!proof.isEmpty())rich.setSpan(new ForegroundColorSpan(MainActivity.GREEN),hit,hit+proof.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView text=ui.txt("",16,MainActivity.WHITE,false);text.setText(rich);
        text.setMovementMethod(LinkMovementMethod.getInstance());ui.add(layout,text,12);
    }
}
