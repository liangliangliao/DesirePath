package com.desirepath.app;

import android.app.*;
import android.content.*;
import android.os.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import android.text.InputType;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import static com.desirepath.app.Jsons.*;

public class MainActivity extends Activity {
    static final int BG=Color.rgb(22,24,39),PANEL=Color.rgb(34,38,56),PANEL2=Color.rgb(45,49,69),GOLD=Color.rgb(222,181,125),WHITE=Color.rgb(245,244,246),MUTED=Color.rgb(177,181,199),GREEN=Color.rgb(120,211,170);
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    Store store;JSONObject data;LinearLayout root,body;String currentTab="goals";Runnable back;boolean busy;String exportSnapshot="";
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE,WindowManager.LayoutParams.FLAG_SECURE);
        store=new Store(this);
        applyScreenshotPolicy();
        try{data=store.load();}catch(Exception e){new AlertDialog.Builder(this).setTitle("无法读取本地记录").setMessage("为避免覆盖原记录，应用将退出。").setPositiveButton("退出",(d,w)->finish()).setCancelable(false).show();return;}
        home();
    }
    void applyScreenshotPolicy(){
        boolean allow=Privacy.allowScreenshots(store.prefs.getBoolean(Privacy.ALLOW_SCREENSHOTS,false));
        if(allow)getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE,WindowManager.LayoutParams.FLAG_SECURE);
    }
    Transport.Progress active;
    @Override protected void onDestroy(){if(active!=null)active.cancel();super.onDestroy();worker.shutdownNow();catalogs.shutdownNow();}
    @Override public void onBackPressed(){if(busy)return;if(back!=null)back.run();else super.onBackPressed();}
    public int dp(float x){return (int)(getResources().getDisplayMetrics().density*x+.5f);}
    GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    TextView txt(String text,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(text);t.setTextColor(color);t.setTextSize(size);t.setLineSpacing(dp(2),1.06f);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    void gap(LinearLayout l,int height){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(height)));}
    void add(LinearLayout l,View v,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(margin);l.addView(v,p);}
    void label(LinearLayout l,String s){add(l,txt(s,13,MUTED,true),5);}
    void paragraph(LinearLayout l,String s){if(!s.isEmpty())add(l,txt(s,15,WHITE,false),10);}
    void muted(LinearLayout l,String s){add(l,txt(s,13,MUTED,false),10);}
    void heading(LinearLayout l,String s){add(l,txt(s,21,WHITE,true),10);}
    void showAnalogy(LinearLayout l,JSONObject stage){
        if(!Fusion.hasAnalogy(stage))return;
        JSONObject analogy=o(stage,"analogy");
        label(l,"同构类比");
        if(!s(analogy,"sharedTrait").isEmpty())muted(l,"共同特点："+s(analogy,"sharedTrait"));
        if(!s(analogy,"effort").isEmpty())muted(l,"努力 ↔ "+s(analogy,"effort"));
        if(!s(analogy,"setback").isEmpty())muted(l,"挫折 ↔ "+s(analogy,"setback"));
        if(!s(analogy,"breakthrough").isEmpty())muted(l,"破局 ↔ "+s(analogy,"breakthrough"));
        if(!s(analogy,"payoff").isEmpty())muted(l,"回报 ↔ "+s(analogy,"payoff"));
    }
    void showAnalogyRecall(LinearLayout l,JSONObject source){
        JSONObject analogy=source==null?null:source.optJSONObject("analogy");
        if(analogy==null||(!Fusion.hasAnalogy(source)&&s(analogy,"sharedTrait").isEmpty()&&s(analogy,"setback").isEmpty()&&s(analogy,"breakthrough").isEmpty()))return;
        if(!s(analogy,"sharedTrait").isEmpty())muted(l,"共同特点："+s(analogy,"sharedTrait"));
        if(!s(analogy,"setback").isEmpty())muted(l,"挫折 ↔ "+s(analogy,"setback"));
        if(!s(analogy,"breakthrough").isEmpty())muted(l,"破局 ↔ "+s(analogy,"breakthrough"));
    }
    LinearLayout card(){LinearLayout l=vertical();l.setPadding(dp(16),dp(16),dp(16),dp(14));l.setBackground(shape(PANEL,18));add(body,l,12);return l;}
    Button button(String text,boolean accent,Runnable action){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(15);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setTextColor(accent?BG:WHITE);b.setBackground(shape(accent?GOLD:PANEL2,13));b.setPadding(dp(12),dp(12),dp(12),dp(12));b.setMinHeight(dp(48));b.setOnClickListener(v->action.run());return b;}
    void btn(LinearLayout l,String s,boolean accent,Runnable r){add(l,button(s,accent,r),9);}
    EditText edit(LinearLayout l,String label,String value,String hint,boolean multiline){
        label(l,label);EditText e=new EditText(this);e.setText(value);e.setHint(hint);e.setHintTextColor(MUTED);e.setTextColor(WHITE);e.setTextSize(15);e.setBackground(shape(PANEL2,12));e.setPadding(dp(12),dp(12),dp(12),dp(12));
        e.setInputType(InputType.TYPE_CLASS_TEXT|(multiline?InputType.TYPE_TEXT_FLAG_MULTI_LINE:InputType.TYPE_TEXT_FLAG_CAP_SENTENCES));e.setSingleLine(!multiline);if(multiline)e.setMinLines(3);add(l,e,12);return e;
    }
    String val(EditText e){return e.getText().toString().trim();}
    Spinner select(LinearLayout l,String label,String[] opts,String selected){
        label(l,label);Spinner spin=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,opts){
            @Override public View getView(int p,View v,android.view.ViewGroup g){TextView t=(TextView)super.getView(p,v,g);t.setTextColor(WHITE);t.setPadding(dp(12),dp(12),dp(12),dp(12));return t;}
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);spin.setAdapter(adapter);int index=Arrays.asList(opts).indexOf(selected);spin.setSelection(Math.max(0,index));spin.setBackground(shape(PANEL2,12));add(l,spin,12);return spin;
    }
    String val(Spinner s){return String.valueOf(s.getSelectedItem());}
    CheckBox check(LinearLayout l,String text,boolean checked){CheckBox c=new CheckBox(this);c.setText(text);c.setTextColor(WHITE);c.setChecked(checked);c.setTextSize(15);add(l,c,4);return c;}
    void progress(LinearLayout l,int pct){ProgressBar p=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);p.setMax(100);p.setProgress(pct);p.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));p.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(PANEL2));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(8));lp.bottomMargin=dp(8);l.addView(p,lp);}
    void screen(String title,String subtitle,Runnable previous,boolean nav){
        back=previous;root=vertical();root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,i)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets a=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(a.left,a.top,a.right,a.bottom);}else v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        setContentView(root);
        LinearLayout header=vertical();header.setPadding(dp(20),dp(15),dp(20),dp(9));root.addView(header);
        if(previous!=null){TextView t=txt("‹  返回",15,GOLD,true);t.setPadding(0,dp(4),0,dp(8));t.setOnClickListener(v->back.run());header.addView(t);}
        TextView titleView=txt(title,28,WHITE,true);header.addView(titleView);if(!subtitle.isEmpty()){gap(header,3);header.addView(txt(subtitle,13,MUTED,false));}
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));body=vertical();body.setPadding(dp(18),dp(10),dp(18),dp(20));scroll.addView(body);
        if(nav){
            LinearLayout bar=new LinearLayout(this);bar.setPadding(dp(7),dp(6),dp(7),dp(8));bar.setBackgroundColor(PANEL);
            String[] tabs={"goals","sessions","history","settings"};String[] names={"目标","旅程","复盘","设置"};
            for(int i=0;i<tabs.length;i++){final String tab=tabs[i];TextView v=txt(names[i],15,tab.equals(currentTab)?GOLD:MUTED,true);v.setGravity(Gravity.CENTER);v.setPadding(0,dp(14),0,dp(14));v.setOnClickListener(w->{currentTab=tab;tab();});bar.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
            root.addView(bar);
        }
        root.requestApplyInsets();
    }
    void tab(){switch(currentTab){case "sessions":sessions();break;case "history":history();break;case "settings":settings();break;default:home();}}
    void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    void err(Exception e){String message=e.getMessage();new AlertDialog.Builder(this).setTitle("无法完成").setMessage(message==null?"操作失败，请重试。":message).setPositiveButton("确定",null).show();}
    void save(){try{store.save(data);}catch(Exception e){throw new IllegalStateException("本地保存失败。请检查存储空间后重试。",e);}}
    void perform(Runnable r){try{r.run();}catch(Exception e){err(e);}}
    JSONObject goalBy(String id){return find(a(data,"goals"),id);}
    String name(String id){JSONObject g=goalBy(id);return g==null?"已不存在":s(g,"title");}
    String date(long time){return time==0?"":new SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.getDefault()).format(new Date(time));}
    final PlanScreens plans=new PlanScreens(this);
    final SceneScreens scenes=new SceneScreens(this);
    final TraitScreens traits=new TraitScreens(this);
    void home(){
        currentTab="goals";screen("DesirePath","目标 · 计划 · 现实行动",null,true);
        JSONArray goals=a(data,"goals");int achieved=0,total=0;
        for(int i=0;i<goals.length();i++){JSONObject g=at(goals,i);if(g.optBoolean("achieved"))achieved++;total+=a(g,"evidence").length();}
        LinearLayout overview=card();label(overview,"我的目标");TextView big=txt(goals.length()+" 个目标    "+achieved+" 个达成",24,GOLD,true);add(overview,big,6);muted(overview,"累计 "+total+" 条现实行动证据");btn(overview,"＋ 新建目标",true,()->goalEditor(null,null));
        JSONArray sessions=a(data,"sessions");
        for(int i=0;i<goals.length();i++){
            JSONObject g=at(goals,i);LinearLayout c=card();heading(c,s(g,"title"));muted(c,Domain.goalState(g)+"  ·  "+PlanScreens.count(g));
            progress(c,Domain.progress(g));paragraph(c,"进度 "+Domain.progress(g)+"%"+(g.optBoolean("achieved")?" · 已确认达成":" · 须实际确认目标达成"));
            if(!s(g,"recentPath").isEmpty())muted(c,"最近旅程："+s(g,"recentPath"));
            btn(c,"查看目标与计划",true,()->goalDetail(g));
            for(int j=sessions.length()-1;j>=0;j--){JSONObject session=at(sessions,j);if(s(g,"id").equals(s(session,"primary"))&&!"completed".equals(s(session,"status"))){btn(c,"继续最近旅程",false,()->openSession(session));break;}}
        }
    }
    void goalEditor(JSONObject g,JSONObject copied){
        screen(g!=null?"编辑目标":copied!=null?"复制历史目标参数":"新建目标","每个目标有独立的行动证据与进度",g==null?this::home:()->goalDetail(g),false);
        LinearLayout c=card();EditText title=edit(c,"目标",g!=null?s(g,"title"):copied!=null?s(copied,"title")+"（新目标）":"","例如：读完一本书",false);
        EditText desc=edit(c,"问题、约束与达成标准",g!=null?s(g,"details"):copied!=null?s(copied,"details"):"","希望解决什么？已有资源、障碍是什么？",true);
        EditText target=edit(c,"未采用详细计划时的进度基数",String.valueOf(g!=null?g.optInt("target",5):copied!=null?copied.optInt("target",5):5),"1–999",false);target.setInputType(InputType.TYPE_CLASS_NUMBER);
        muted(c,"采用详细计划后按计划行动计算进度。达到最终标准后再手动确认目标达成。");
        btn(c,"保存目标",true,()->perform(()->{String t=val(title);if(t.isEmpty())throw new IllegalArgumentException("目标不能为空");int n=Integer.parseInt(val(target));if(n<1||n>999)throw new IllegalArgumentException("证据基准应在 1–999 之间");
            JSONObject item=g;if(item==null){item=Domain.goal(t,val(desc),n,copied==null?Domain.defaultParams():o(copied,"params"));a(data,"goals").put(item);}else{put(item,"title",t);put(item,"details",val(desc));put(item,"target",n);}
            save();goalDetail(item);
        }));
    }
    void goalDetail(JSONObject g){
        screen(s(g,"title"),"目标管理",this::home,false);
        LinearLayout c=card();paragraph(c,s(g,"details"));progress(c,Domain.progress(g));muted(c,Domain.goalState(g)+" · "+a(g,"evidence").length()+" 条证据");
        btn(c,"编辑目标",false,()->goalEditor(g,null));btn(c,"复制参数创建新目标",false,()->goalEditor(null,g));
        btn(c,g.optBoolean("achieved")?"重新打开目标":"确认目标已真正达成",false,()->new AlertDialog.Builder(this).setTitle(g.optBoolean("achieved")?"重新打开？":"你已实际达成目标？").setMessage("这个选择由你根据现实结果确认，而不是根据角色扮演进度判断。").setPositiveButton("确认",(d,w)->perform(()->{put(g,"achieved",!g.optBoolean("achieved"));Domain.achievements(data);save();goalDetail(g);})).setNegativeButton("取消",null).show());
        plans.entry(g);
        traits.goalCard(g);
        JSONArray paths=a(g,"paths");
        if(paths.length()>0){
            LinearLayout legacy=card();heading(legacy,"旧版备选路径");
            muted(legacy,"旧路径与原有旅程可以继续使用。要逐项核对正文，请采用上方的详细计划。");
        }
        for(int i=0;i<paths.length();i++){JSONObject p=at(paths,i);LinearLayout pc=card();heading(pc,s(p,"title"));paragraph(pc,s(p,"reason"));
            if(p.has("strategy")){
                label(pc,"核心方法");paragraph(pc,s(p,"strategy"));muted(pc,s(p,"fit"));
                label(pc,"预计阻碍 · 应对预案");paragraph(pc,s(p,"barrier")+"\n"+s(p,"fallback"));
            }muted(pc,"取舍："+s(p,"tradeoff"));muted(pc,"成功标准："+s(p,"success"));JSONArray acts=a(p,"actions");for(int j=0;j<acts.length();j++){JSONObject action=at(acts,j);Fusion.fillAction(action,j);paragraph(pc,(j+1)+". "+s(action,"action"));muted(pc,"障碍："+s(action,"barrier"));muted(pc,"训练："+s(action,"capability"));muted(pc,"完成态："+s(action,"doneState"));muted(pc,"证据："+s(action,"evidence"));}traits.pathCard(pc,g,p);btn(pc,"选择此路径",true,()->configure(g,p));}
        JSONArray evidence=a(g,"evidence");if(evidence.length()>0){LinearLayout ec=card();heading(ec,"现实证据");for(int i=evidence.length()-1;i>=0;i--){JSONObject e=at(evidence,i);paragraph(ec,s(e,"action"));muted(ec,s(e,"note")+" · "+date(e.optLong("time")));}}
    }
    final class Multi {
        final LinkedHashMap<String,CheckBox> choices=new LinkedHashMap<>(); final EditText other;
        Multi(LinearLayout l,String title,String[] options,JSONArray picked){
            label(l,title);Set<String> known=new HashSet<>(Arrays.asList(options));StringBuilder custom=new StringBuilder();
            for(String op:options)choices.put(op,check(l,op,contains(picked,op)));
            for(int i=0;i<picked.length();i++){String v=picked.optString(i);if(!known.contains(v)){if(custom.length()>0)custom.append("、");custom.append(v);}}
            other=edit(l,"自定义（顿号或逗号分隔）",custom.toString(),"可留空",false);
        }
        JSONArray values(){LinkedHashSet<String> result=new LinkedHashSet<>();choices.forEach((k,v)->{if(v.isChecked())result.add(k);});for(String x:val(other).split("[、,，]"))if(!x.trim().isEmpty())result.add(x.trim());JSONArray a=arr();for(String x:result)a.put(x);return a;}
    }
    void configure(JSONObject g,JSONObject path){
        screen("旅程配置",s(path,"title"),()->goalDetail(g),false);
        JSONObject p=o(g,"params");LinearLayout c=card();heading(c,"角色与过程参数");
        EditText role=edit(c,"角色 / AV 女优名称",s(p,"role"),"JULIA",false);EditText identity=edit(c,"角色身份（职业 / 关系 / 幻想 / 自定义）",s(p,"identity"),"虚构成年角色",false);
        muted(c,"可填写自定义成年角色或 AV 女优名称。选择 xAI 生成过程时，会用该名称和本次主题检索公开作品，并把核对过的链接附在过程下方。选择 Azure 时不会搜索作品。");
        EditText context=edit(c,"目标 / 场景（可选）",s(p,"scene"),"留空使用当前目标："+s(g,"title"),true);
        Multi types=new Multi(c,"性爱类型（多选）",new String[]{"温柔","激烈","捆绑","支配"},a(p,"types"));
        Spinner foreplay=select(c,"前戏时长",new String[]{"短","中","长"},s(p,"foreplay"));
        String[] numbers={"1","2","3","4","5","6","7","8","9","10"};
        Spinner positions=select(c,"姿势数量",numbers,String.valueOf(p.optInt("positions",3)));
        EditText names=edit(c,"自定义姿势名称",s(p,"positionNames"),"可留空，名称以顿号或逗号分隔",true);
        Multi variety=new Multi(c,"花样玩法（多选）",new String[]{"边缘控制","同时刺激","乳交","多次高潮"},a(p,"variety"));
        Spinner initiative=select(c,"双方主动性",new String[]{"用户主导","均衡","女方更主动"},s(p,"initiative"));
        Spinner resistance=select(c,"阻力强度",new String[]{"低","中","高"},s(p,"resistance"));
        Spinner difficulty=select(c,"挑战难度",new String[]{"普通","挑战","极限"},s(p,"difficulty"));
        Spinner emotion=select(c,"当前情绪 / 状态",new String[]{"未选择","疲惫","兴奋","焦虑","平静","抵触","低落","专注"},s(p,"emotion"));
        EditText extra=edit(c,"其他要求（可选）",s(p,"extraRequirements"),"填写本次旅程的补充要求",true);
        LinearLayout linked=card();heading(linked,"关联其他目标");muted(linked,"主目标："+s(g,"title")+"。只有实际共享行动才推进次要目标。");
        LinkedHashMap<String,CheckBox> secondary=new LinkedHashMap<>();
        JSONArray goals=a(data,"goals");for(int i=0;i<goals.length();i++){JSONObject x=at(goals,i);if(!s(x,"id").equals(s(g,"id"))&&!x.optBoolean("achieved"))secondary.put(s(x,"id"),check(linked,s(x,"title"),false));}
        if(secondary.isEmpty())muted(linked,"还没有可关联的其他目标，可先创建目标。");
        btn(linked,"保存配置并进入 AI 生成",true,()->perform(()->{
            if(val(role).isEmpty()||val(identity).isEmpty())throw new IllegalArgumentException("请填写角色及身份");
            JSONArray selectedTypes=types.values();if(selectedTypes.length()==0)throw new IllegalArgumentException("请选择至少一种类型");
            int count=Integer.parseInt(val(positions));String custom=val(names);
            if(!custom.isEmpty()&&custom.split("[、,，\n]+").length>count)throw new IllegalArgumentException("自定义名称数量不能超过所选姿势数量");
            JSONObject config=obj("scene",val(context),"extraRequirements",val(extra),"role",val(role),"identity",val(identity),"types",selectedTypes,"foreplay",val(foreplay),"positions",count,"positionNames",custom,"variety",variety.values(),"initiative",val(initiative),"resistance",val(resistance),"difficulty",val(difficulty),"emotion",val(emotion));
            JSONArray ids=arr();secondary.forEach((id,cb)->{if(cb.isChecked())ids.put(id);});
            JSONObject sess=Domain.session(g,path,config,ids);put(sess,"personalPlan",Traits.plan(data,g,path,val(emotion)));put(g,"params",copy(config));put(g,"recentPath",s(path,"title"));a(data,"sessions").put(sess);save();openSession(sess);
        }));
    }
    void sessions(){
        currentTab="sessions";screen("旅程","继续、暂停或切换多个目标的旅程",null,true);
        JSONArray all=a(data,"sessions");if(all.length()==0){LinearLayout c=card();heading(c,"还没有旅程");muted(c,"打开一个目标，制定计划并采用后创建旅程。");btn(c,"前往目标",true,this::home);}
        for(int i=all.length()-1;i>=0;i--){JSONObject x=at(all,i);LinearLayout c=card();heading(c,s(x,"goalTitle"));paragraph(c,s(o(x,"path"),"title"));muted(c,state(x)+" · "+x.optInt("cursor")+"/"+Fusion.plannedSteps(x)+" 步 · "+date(x.optLong("created")));progress(c,sessionProgress(x));btn(c,"completed".equals(s(x,"status"))?"查看已完成旅程":"打开旅程",true,()->openSession(x));}
    }
    int sessionProgress(JSONObject x){return x.optInt("cursor")*100/Math.max(1,Fusion.plannedSteps(x));}
    String state(JSONObject x){switch(s(x,"status")){case "draft":return "等待生成 / 映射";case "ready":return "待执行";case "active":return "执行中";case "paused":return "已暂停";case "completed":return "已完成";default:return "待处理";}}
    JSONArray linkedGoals(JSONObject x){
        JSONArray output=arr();JSONArray goals=a(data,"goals");
        for(int i=0;i<goals.length();i++){JSONObject g=at(goals,i);String id=s(g,"id");if(id.equals(s(x,"primary"))||contains(a(x,"links"),id))output.put(obj("id",id,"title",s(g,"title"),"details",s(g,"details"),"progress",Domain.progress(g)));}
        return output;
    }
    void activate(JSONObject x){JSONArray all=a(data,"sessions");for(int i=0;i<all.length();i++){JSONObject other=at(all,i);if(other!=x&&"active".equals(s(other,"status")))put(other,"status","paused");}put(x,"status","active");save();openSession(x);}
    String template(){return ProcessTemplate.resolve(store.prefs.getString("processTemplate",null));}
    String renderProcess(JSONObject x){return ProcessTemplate.render(x,template(),!processUsesAzure(),true);}
    void editTemplate(JSONObject session){
        LinearLayout panel=vertical();panel.setPadding(dp(20),dp(10),dp(20),dp(10));
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        muted(panel,"全局设置 · 仅影响此后生成或重新生成的过程。内容保存在本机，生成时发给当前过程服务。");
        muted(panel,ProcessTemplate.HELP);
        EditText editor=edit(panel,"生成指令",template(),"请输入生成要求",true);
        editor.setMinLines(6);
        muted(panel,"可在旅程页预览自动附加的参数和输出格式。");
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("角色扮演过程提示词").setView(scroll).setNegativeButton("取消",null).create();
        btn(panel,"保存提示词",true,()->{
            if(val(editor).isEmpty()){editor.setError("请输入指令或恢复默认");return;}
            SharedPreferences.Editor prefs=store.prefs.edit();
            if(val(editor).equals(ProcessTemplate.DEFAULT))prefs.remove("processTemplate");
            else prefs.putString("processTemplate",val(editor));
            if(!prefs.commit()){toast("保存失败，请检查存储空间");return;}
            dialog.dismiss();toast("已保存，下次生成时生效");
        });
        if(session!=null)btn(panel,"用当前旅程预览 · 不发送",false,()->{
            TextView preview=txt(ProcessTemplate.render(session,val(editor),!processUsesAzure(),true),14,WHITE,false);
            preview.setPadding(dp(16),dp(12),dp(16),dp(12));preview.setTextIsSelectable(true);
            ScrollView view=new ScrollView(this);view.addView(preview);
            new AlertDialog.Builder(this).setTitle("本地预览").setView(view).setPositiveButton("返回编辑",null).show();
        });
        btn(panel,"填入默认提示词（保存后生效）",false,()->{
            editor.setText(ProcessTemplate.DEFAULT);
            editor.setSelection(0);
            scroll.post(()->scroll.scrollTo(0,0));
        });
        dialog.show();
    }
    void openSession(JSONObject x){
        String status=s(x,"status");if("completed".equals(status)){review(x);return;}if("active".equals(status)||"paused".equals(status)){execution(x);return;}
        screen(s(o(x,"path"),"title"),"主目标："+name(s(x,"primary")),this::sessions,false);
        LinearLayout c=card();heading(c,"AI 生成与机制映射");muted(c,providerStatus(x));muted(c,"行动节奏 · "+Planning.loadRule(o(x,"params")));muted(c,"过程按行动机制展开，映射给出触发点；可单独复核是否只是表面对应。");paragraph(c,"角色："+s(o(x,"params"),"role")+" · "+s(o(x,"params"),"difficulty"));
        JSONArray stages=a(x,"process"),rows=a(x,"mapping");
        boolean detailed=ScenePlan.enabled(x);
        if(!x.has("sceneDraft"))traits.sessionPlan(c,x);
        if(processUsesAzure())muted(c,"本次不联网检索作品。");
        else muted(c,"会要求模型按角色名与本次主题搜索，作品链接按搜索结果核对。");
        scenes.controls(x,c);
        if(x.optBoolean("mappingMismatch"))muted(c,"当前映射与恢复后的过程不一致。映射历史仍保留，请重新映射后再执行。");
        if(x.optInt("cursor")==0&&!x.has("sceneDraft"))btn(c,"编辑并预览过程提示词",false,()->editTemplate(x));
        if(stages.length()>0){
            JSONArray beats=rows.length()>0?rows:Fusion.beatsFromStages(stages,a(o(x,"path"),"actions"));
            for(int i=0;i<beats.length();i++){
                JSONObject beat=at(beats,i);LinearLayout sc=card();
                JSONArray groupStages=Fusion.stagesOf(x,beat);
                heading(sc,"第 "+(i+1)+" 步 · "+Fusion.joinIds(Fusion.ids(beat,"actionIds","actionId")));
                for(int j=0;j<groupStages.length();j++){JSONObject stage=at(groupStages,j);label(sc,s(stage,"id")+" · "+s(stage,"title"));if(!Fusion.curveLabel(stage).isEmpty())muted(sc,Fusion.curveLabel(stage));scenes.paragraph(sc,x,stage);showAnalogy(sc,stage);muted(sc,"过程机制："+s(stage,"mechanism"));if(!s(stage,"resistance").isEmpty())muted(sc,"过程阻力："+s(stage,"resistance"));if(!s(stage,"cue").isEmpty())muted(sc,"场景暗号："+s(stage,"cue"));}
                if(i<rows.length())mappingCard(sc,at(rows,i));
            }
            showWorks(x);
            LinearLayout action=card();if(detailed){
                if(rows.length()==0){
                    btn(action,"按已核对的正文恢复主目标映射",true,()->perform(()->{
                        JSONObject next=copy(x);put(next,"mapping",ScenePlan.primaryMapping(next));put(next,"status","ready");
                        next.remove("mappingMismatch");Archive.recordMapping(next,"remap");replaceSession(x,next);
                    }));
                }else{
                    if(a(x,"links").length()>0)muted(action,"主目标已逐项对齐。点击 AI 深化，可为次要目标匹配共享证据。");
                    btn(action,"按计划开始实际行动",true,()->perform(()->activate(x)));
                    btn(action,"AI 深化映射与次要目标",false,()->mapNow(x,0,""));
                    btn(action,"复核对应关系",false,()->auditSaved(x,0));
                }
            }else if(rows.length()==0){muted(action,"第二步：按机制分组映射。每组写明阶段中的触发时刻、场景转折，以及事后如何记录证据。");btn(action,"AI 机制映射",true,()->mapNow(x,0,""));}
            else {btn(action,"开始实际行动",true,()->perform(()->activate(x)));btn(action,"单独复核映射",false,()->auditSaved(x,0));btn(action,"重新映射",false,()->mapNow(x,0,""));}
            btn(action,"查看过程与映射历史",false,()->viewArchive(x,()->openSession(x)));
        }
        if(stages.length()==0&&(a(x,"processHistory").length()>0||a(x,"mappingHistory").length()>0))
            btn(c,"查看过程与映射历史",false,()->viewArchive(x,()->openSession(x)));
    }
    void showWorks(JSONObject holder){
        LinearLayout works=card();heading(works,"相关作品");
        muted(works,Works.summary(holder));
        JSONArray rows=a(holder,"relatedWorks");
        for(int i=0;i<rows.length();i++){
            JSONObject row=at(rows,i);String url=Works.normalize(s(row,"url"));
            if(url.isEmpty())continue;
            TextView link=txt(s(row,"title")+"\n"+url,15,GOLD,true);
            link.setPadding(0,dp(8),0,dp(8));
            link.setOnClickListener(v->openLink(url));
            add(works,link,4);
        }
    }
    void openLink(String url){
        String safe=Works.normalize(url);
        if(safe.isEmpty()){toast("链接无效");return;}
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(safe)));}
        catch(Exception e){toast("无法打开链接");}
    }
    void replaceSession(JSONObject x,JSONObject next){
        JSONArray sessions=a(data,"sessions");
        for(int k=0;k<sessions.length();k++){
            if(at(sessions,k)!=x)continue;
            try{sessions.put(k,next);save();}
            catch(Exception e){
                try{sessions.put(k,x);}catch(JSONException ignored){}
                throw new IllegalStateException("无法保存旅程");
            }
            openSession(next);return;
        }
        throw new IllegalStateException("旅程已变动，请重新打开");
    }
    void mapNow(JSONObject x,int start,String feedback){mapWithPlan(x,x,start,feedback);}
    void mapWithPlan(JSONObject x,JSONObject source,int start,String feedback){
        runRoleAi(mappingRoute(),RoleOutput.mapping(Fusion.remainingBeats(source,start).length()),"生成行动映射",Planning.draft(source,linkedGoals(x),start,feedback),r->{
            JSONArray rows=Planning.validate(r,source,start);
            JSONObject next=copy(source);
            put(next,"mapping",Planning.merged(x,start,rows));
            markMappingProvider(next);
            if(feedback.isEmpty()){
                put(next,"status","ready");
                Archive.recordMapping(next,a(x,"mapping").length()==0?"map":"remap");
            } else {
                a(next,"adjustments").put(obj("cursor",start,"feedback",feedback,"previous",copy(a(x,"mapping")),"revised",rows,"time",System.currentTimeMillis()));
                Archive.recordMapping(next,feedback.startsWith("复核建议：")?"audit-revise":"feedback");
                next.remove("feedbackDraft");
            }
            replaceSession(x,next);
        });
    }
    void auditSaved(JSONObject x,int start){
        JSONArray remaining=arr(),rows=a(x,"mapping"),changes=a(x,"adjustments");
        for(int i=start;i<rows.length();i++)remaining.put(copy(at(rows,i)));
        String feedback=changes.length()==0?"":s(at(changes,changes.length()-1),"feedback");
        runRoleAi(mappingRoute(),RoleOutput.audit(remaining.length()),"可选复核（已保存的映射可继续使用）",Planning.audit(x,linkedGoals(x),start,feedback,remaining),r->{
            String issues=Planning.check(remaining,r);
            JSONObject next=copy(x);
            put(next,"mapping",Planning.merged(x,start,remaining));
            markMappingProvider(next);
            Archive.recordMapping(next,"audit");
            replaceSession(x,next);
            if(!issues.isEmpty())new AlertDialog.Builder(this).setTitle("复核建议").setMessage(issues)
                .setNegativeButton("保留当前映射",null)
                .setPositiveButton("按建议修订",(d,w)->mapNow(next,start,"复核建议："+issues)).show();
            else toast("复核完成");
        });
    }
    void mappingCard(LinearLayout l,JSONObject row){
        traits.showLinks(l,row);
        if(row.has("pace")){label(l,"节奏与工作量");paragraph(l,s(row,"pace"));}
        if(row.has("auditIssue"))paragraph(l,"复核建议 · "+s(row,"auditIssue"));
        if(row.has("auditBasis"))muted(l,"AI 复核依据 · "+s(row,"auditBasis"));
        if(row.has("fallback"))muted(l,"遇阻时 · "+s(row,"fallback"));
        if(!s(row,"cue").isEmpty())muted(l,"场景暗号："+s(row,"cue"));
        showAnalogyRecall(l,row);
        if(!s(row,"trigger").isEmpty()){label(l,"触发时刻");paragraph(l,s(row,"trigger"));}
        if(!s(row,"turn").isEmpty()){label(l,"场景转折");paragraph(l,s(row,"turn"));}
        label(l,"现实行动");paragraph(l,s(row,"instruction"));muted(l,"完成标准："+s(row,"evidence"));
        if(!s(row,"record").isEmpty())muted(l,"事后记录："+s(row,"record"));
        if(!s(row,"adjust").isEmpty()){label(l,"遇到同一阻力时");paragraph(l,s(row,"adjust"));}
        label(l,"对应理由");paragraph(l,s(row,"reason"));JSONArray sec=a(row,"secondary");for(int i=0;i<sec.length();i++){JSONObject x=at(sec,i);muted(l,"可共享 → "+name(s(x,"goalId"))+"："+s(x,"action")+"；"+s(x,"reason")+"；证据："+s(x,"evidence"));}}
    void execution(JSONObject x){
        int i=x.optInt("cursor");JSONArray rows=a(x,"mapping");if(i>=rows.length()){review(x);return;}
        JSONObject row=at(rows,i);Fusion.fillMappingRow(row,x,i);
        JSONArray groupStages=Fusion.stagesOf(x,row),groupActions=Fusion.actionsOf(x,row);
        screen("步骤 "+(i+1)+" / "+rows.length(),name(s(x,"primary"))+"  ·  "+state(x),this::sessions,false);
        LinearLayout summary=card();heading(summary,s(o(x,"path"),"title"));progress(summary,sessionProgress(x));muted(summary,"在触发时刻完成现实行动，并按记录要求留下证据后进入下一步。");
        if(groupStages.length()>0){
            JSONObject current=at(groupStages,0);
            muted(summary,Fusion.curveLabel(current));
            muted(summary,Fusion.curveTrack(a(x,"process"),s(current,"phase")));
        }
        if(a(x,"trials").length()>0&&"paused".equals(s(x,"status")))btn(summary,"查看方法试用记录",false,()->{
            screen("试用记录",s(x,"goalTitle"),()->execution(x),false);traits.summary(x);
        });
        if("paused".equals(s(x,"status"))){back=this::sessions;btn(summary,"继续执行",true,()->perform(()->activate(x)));return;}
        LinearLayout c=card();label(c,"角色扮演过程");
        for(int j=0;j<groupStages.length();j++){JSONObject stage=at(groupStages,j);heading(c,s(stage,"title"));if(!Fusion.curveLabel(stage).isEmpty())muted(c,Fusion.curveLabel(stage));scenes.paragraph(c,x,stage);showAnalogy(c,stage);muted(c,s(stage,"mechanism"));if(!s(stage,"resistance").isEmpty())muted(c,"过程阻力："+s(stage,"resistance"));if(!s(stage,"cue").isEmpty())muted(c,"场景暗号："+s(stage,"cue"));}
        for(int j=0;j<groupActions.length();j++){JSONObject action=at(groupActions,j);muted(c,s(action,"id")+" · "+s(action,"action")+" · 障碍："+s(action,"barrier")+" · 训练："+s(action,"capability"));}
        if(groupStages.length()>0)Fusion.copyAnalogy(row,at(groupStages,0));
        mappingCard(c,row);
        LinearLayout actual=card();heading(actual,"实际完成确认");CheckBox gate=plans.gate(actual,x,row);EditText note=edit(actual,"现实行动证据",s(x,"noteDraft"),s(row,"record").isEmpty()?s(row,"evidence")+"（记录做了什么、结果如何）":s(row,"record"),true);
        JSONArray sec=a(row,"secondary");LinkedHashMap<String,CheckBox> confirmations=new LinkedHashMap<>();
        for(int j=0;j<sec.length();j++){JSONObject link=at(sec,j);String gid=s(link,"goalId");confirmations.put(gid,check(actual,"同步到 "+name(gid)+" — "+s(link,"action")+"（若未达到标准请取消）",true));}
        if(sec.length()>0)muted(actual,"提交即确认勾选目标共用这条证据。未匹配的目标进度保持不变。");btn(actual,"确认本步实际完成",true,()->perform(()->{Set<String> checked=new HashSet<>();confirmations.forEach((k,cb)->{if(cb.isChecked())checked.add(k);});Domain.completeStage(data,x,val(note),checked,gate!=null&&gate.isChecked());x.remove("noteDraft");x.remove("feedbackDraft");save();openSession(x);}));
        traits.rate(x,row,note);
        LinearLayout feedback=card();heading(feedback,"实时反馈 · 动态调整");EditText feed=edit(feedback,"遇到了什么阻力？",s(x,"feedbackDraft"), "例如：当前疲惫，行动需要拆小，或环境有变化",true);
        btn(feedback,"AI 调整未完成阶段",false,()->{
            String value=val(feed);if(value.isEmpty()){toast("请先填写反馈");return;}
            perform(()->{put(x,"noteDraft",val(note));put(x,"feedbackDraft",value);save();mapNow(x,i,value);});
        });
        if(a(x,"links").length()>0){LinearLayout lc=card();heading(lc,"次要目标进度");for(int j=0;j<a(x,"links").length();j++){JSONObject g=goalBy(a(x,"links").optString(j));if(g!=null){muted(lc,s(g,"title")+" · "+Domain.progress(g)+"%");progress(lc,Domain.progress(g));}}}
        btn(feedback,"单独复核剩余映射",false,()->perform(()->{put(x,"noteDraft",val(note));put(x,"feedbackDraft",val(feed));save();auditSaved(x,i);}));
        btn(feedback,"查看过程与映射历史",false,()->perform(()->{put(x,"noteDraft",val(note));put(x,"feedbackDraft",val(feed));save();viewArchive(x,()->execution(x));}));
        back=()->perform(()->{put(x,"noteDraft",val(note));put(x,"feedbackDraft",val(feed));put(x,"status","paused");save();sessions();});
        btn(body,"保存草稿并暂停 / 切换目标",false,back);
    }
    void uiReviewPlan(LinearLayout c,JSONObject plan){
        label(c,"最终结果核对");paragraph(c,s(plan,"success"));muted(c,"实际凭证 · "+s(plan,"proof"));
        muted(c,s(plan,"review"));
    }
    void review(JSONObject x){
        screen("旅程复盘",s(x,"goalTitle")+" · "+s(o(x,"path"),"title"),this::history,false);
        LinearLayout c=card();heading(c,state(x));progress(c,sessionProgress(x));muted(c,"完成时间："+date(x.optLong("completed")));
        JSONArray logs=a(x,"logs");for(int i=0;i<logs.length();i++){JSONObject log=at(logs,i);paragraph(c,(i+1)+". "+s(log,"instruction"));muted(c,"证据："+s(log,"note")+" · "+date(log.optLong("time")));}
        if(ScenePlan.enabled(x)){
            JSONObject plan=o(x,"path");
            uiReviewPlan(c,plan);
        }
        traits.summary(x);
        JSONArray adjustments=a(x,"adjustments");
        if(adjustments.length()>0){
            LinearLayout changes=card();heading(changes,"调整记录");
            for(int k=0;k<adjustments.length();k++){
                JSONObject change=at(adjustments,k);
                int index=change.optInt("cursor");
                label(changes,"步骤 "+(index+1)+" · "+s(change,"feedback"));
                paragraph(changes,"调整前  "+s(at(a(change,"previous"),index),"instruction"));
                paragraph(changes,"调整后  "+s(at(a(change,"revised"),0),"instruction"));
            }
        }
        JSONObject report=x.optJSONObject("review");if(report!=null){LinearLayout rc=card();heading(rc,"AI 复盘报告");label(rc,"总结");paragraph(rc,s(report,"summary"));label(rc,"有效因素");paragraph(rc,s(report,"effective"));label(rc,"瓶颈");paragraph(rc,s(report,"bottleneck"));label(rc,"下次行动建议");paragraph(rc,s(report,"next"));}
        LinearLayout r=card();EditText reflection=edit(r,"你的补充复盘",s(x,"reflection"),"哪些有效、哪些无效、还差什么？",true);
        btn(r,report==null?"生成 AI 复盘与下次建议":"更新 AI 复盘",true,()->{String text=val(reflection);runAi(general(),"基于真实证据复盘",Ai.reviewPrompt(x,text),result->{put(x,"review",Domain.validateReview(result));put(x,"reflection",text);Domain.achievements(data);save();review(x);});});
        btn(r,x.optBoolean("best")?"取消最有效标记":"标记为最有效路径",false,()->perform(()->{boolean toggle=!x.optBoolean("best");JSONArray all=a(data,"sessions");if(toggle)for(int i=0;i<all.length();i++){JSONObject other=at(all,i);if(s(other,"primary").equals(s(x,"primary")))put(other,"best",false);}put(x,"best",toggle);save();review(x);}));
        btn(r,"查看过程与映射历史",false,()->viewArchive(x,()->review(x)));
        btn(r,"执行后手动关联其他目标",false,()->manualLink(x));
        JSONObject g=goalBy(s(x,"primary"));if(g!=null)btn(r,"复制目标和本次参数",false,()->{JSONObject temp=copy(g);put(temp,"params",copy(o(x,"params")));goalEditor(null,temp);});
        if(data.optBoolean("shareEnabled"))btn(r,"匿名分享策略模板",false,()->share(x));
    }
    void manualLink(JSONObject x){
        screen("共享历史证据","仅关联确实已完成并对新目标有效的阶段",()->review(x),false);
        JSONArray all=a(data,"goals"),logs=a(x,"logs");
        if(logs.length()==0){muted(body,"没有已执行阶段可关联。");return;}
        ArrayList<JSONObject> available=new ArrayList<>();ArrayList<String> names=new ArrayList<>();
        for(int i=0;i<all.length();i++){JSONObject g=at(all,i);if(!s(g,"id").equals(s(x,"primary"))){available.add(g);names.add(s(g,"title"));}}
        if(available.isEmpty()){muted(body,"没有其他目标，请先创建目标。");return;}
        LinearLayout c=card();Spinner goal=select(c,"次要目标",names.toArray(new String[0]),names.get(0));
        LinkedHashMap<String,CheckBox> chosen=new LinkedHashMap<>();for(int i=0;i<logs.length();i++){JSONObject log=at(logs,i);chosen.put(s(log,"stageId"),check(c,s(log,"instruction")+" — "+s(log,"note"),false));}
        EditText actual=edit(c,"共享理由与实际证据","","说明这些行动怎样推动所选目标",true);
        btn(c,"确认关联与同步进度",true,()->perform(()->{
            String note=val(actual);if(note.isEmpty())throw new IllegalArgumentException("请输入实际共享理由与证据");
            Set<String> stages=new HashSet<>();chosen.forEach((k,cb)->{if(cb.isChecked())stages.add(k);});if(stages.isEmpty())throw new IllegalArgumentException("请选择实际共享的阶段");
            JSONObject g=available.get(goal.getSelectedItemPosition());String gid=s(g,"id");
            if(!contains(a(x,"links"),gid))a(x,"links").put(gid);
            for(int i=0;i<logs.length();i++){JSONObject log=at(logs,i);if(stages.contains(s(log,"stageId"))){Domain.addEvidence(g,s(x,"id"),s(log,"stageId"),s(log,"instruction"),s(log,"note")+"；共享理由："+note);if(!contains(a(log,"secondary"),gid))a(log,"secondary").put(gid);}}
            JSONArray manual=a(x,"manualLinks");manual.put(obj("goalId",gid,"stages",new JSONArray(stages),"reason",note,"time",System.currentTimeMillis()));put(x,"manualLinks",manual);
            Domain.achievements(data);save();review(x);
        }));
    }
    void viewArchive(JSONObject x,Runnable backTo){
        screen("过程与映射历史","可查看或恢复历史版本。恢复前会先保存当前内容。",backTo,false);
        JSONArray processes=a(x,"processHistory"),mappings=a(x,"mappingHistory");
        if(processes.length()==0&&mappings.length()==0){LinearLayout empty=card();heading(empty,"还没有历史版本");muted(empty,"生成过程或映射后，这里会留下当时的完整记录。");return;}
        if(processes.length()>0){
            LinearLayout head=card();heading(head,"过程版本");muted(head,"每次生成或重新生成都会留下一份，不会覆盖更早的版本。");
            for(int i=processes.length()-1;i>=0;i--){
                JSONObject item=at(processes,i);LinearLayout c=card();
                heading(c,s(item,"id")+" · "+Archive.reasonLabel(s(item,"reason")));
                muted(c,date(item.optLong("time"))+" · "+a(item,"process").length()+" 个阶段"+(s(item,"provider").isEmpty()?"":" · "+Providers.label(s(item,"provider"))));
                btn(c,"查看该过程",false,()->viewProcessRecord(x,item,backTo));
                btn(c,"恢复为当前过程",false,()->confirmRestore(x,item,true,backTo));
            }
        }
        if(mappings.length()>0){
            LinearLayout head=card();heading(head,"映射版本");muted(head,"首次映射、重新映射、反馈修订和复核写回都会留下当时的完整映射。");
            for(int i=mappings.length()-1;i>=0;i--){
                JSONObject item=at(mappings,i);LinearLayout c=card();
                heading(c,s(item,"id")+" · "+Archive.reasonLabel(s(item,"reason")));
                String processId=s(item,"processId");
                muted(c,date(item.optLong("time"))+(processId.isEmpty()?" · 所属过程未知":" · 所属过程 "+processId)+(s(item,"provider").isEmpty()?"":" · "+Providers.label(s(item,"provider"))));
                btn(c,"查看该映射",false,()->viewMappingRecord(x,item,backTo));
                btn(c,"恢复为当前映射",false,()->confirmRestore(x,item,false,backTo));
            }
        }
    }
    void viewProcessRecord(JSONObject x,JSONObject item,Runnable backTo){
        screen("过程 "+s(item,"id"),Archive.reasonLabel(s(item,"reason"))+" · "+date(item.optLong("time")),()->viewArchive(x,backTo),false);
        JSONArray stages=a(item,"process");
        if(stages.length()>0&&at(stages,0).optBoolean("verifiedAction"))
            btn(body,"连贯阅读这个版本",true,()->scenes.read(x,stages,()->viewProcessRecord(x,item,backTo)));
        if(a(item,"personalPlan").length()>0)traits.showPlan(card(),a(item,"personalPlan"));
        for(int i=0;i<stages.length();i++){
            JSONObject stage=at(stages,i);LinearLayout c=card();
            heading(c,s(stage,"id")+" · "+s(stage,"title"));
            if(!Fusion.curveLabel(stage).isEmpty())muted(c,Fusion.curveLabel(stage));
            scenes.paragraph(c,x,stage);
            showAnalogy(c,stage);
            muted(c,"过程机制："+s(stage,"mechanism"));
            if(!s(stage,"resistance").isEmpty())muted(c,"过程阻力："+s(stage,"resistance"));
            if(!s(stage,"cue").isEmpty())muted(c,"场景暗号："+s(stage,"cue"));
        }
        showWorks(item);
        JSONArray mappings=a(x,"mappingHistory");
        boolean linked=false;
        for(int i=0;i<mappings.length();i++){
            JSONObject mapping=at(mappings,i);
            if(!s(item,"id").equals(s(mapping,"processId")))continue;
            if(!linked){LinearLayout head=card();heading(head,"当时对应的映射");linked=true;}
            LinearLayout c=card();
            muted(c,s(mapping,"id")+" · "+Archive.reasonLabel(s(mapping,"reason"))+" · "+date(mapping.optLong("time")));
            btn(c,"查看该映射",false,()->viewMappingRecord(x,mapping,backTo));
        }
    }
    void viewMappingRecord(JSONObject x,JSONObject item,Runnable backTo){
        screen("映射 "+s(item,"id"),Archive.reasonLabel(s(item,"reason"))+" · "+date(item.optLong("time")),()->viewArchive(x,backTo),false);
        String processId=s(item,"processId");
        LinearLayout meta=card();
        muted(meta,processId.isEmpty()?"所属过程未知":"所属过程 "+processId);
        JSONArray stages=a(item,"process");
        if(stages.length()==0&&!processId.isEmpty()){
            JSONObject process=Archive.findProcess(x,processId);
            if(process!=null)stages=a(process,"process");
        }
        for(int i=0;i<stages.length();i++){
            JSONObject stage=at(stages,i);LinearLayout c=card();
            heading(c,s(stage,"id")+" · "+s(stage,"title"));
            if(!Fusion.curveLabel(stage).isEmpty())muted(c,Fusion.curveLabel(stage));
            scenes.paragraph(c,x,stage);
            showAnalogy(c,stage);
            muted(c,"过程机制："+s(stage,"mechanism"));
            if(!s(stage,"cue").isEmpty())muted(c,"场景暗号："+s(stage,"cue"));
        }
        JSONObject works=item;
        if(!item.has("relatedWorks")&&!processId.isEmpty()){
            JSONObject owned=Archive.findProcess(x,processId);
            if(owned!=null)works=owned;
        }
        showWorks(works);
        JSONArray rows=a(item,"mapping");
        for(int i=0;i<rows.length();i++){
            JSONObject row=at(rows,i);LinearLayout c=card();
            heading(c,"第 "+(i+1)+" 步 · "+Fusion.joinIds(Fusion.ids(row,"actionIds","actionId")));
            JSONArray rowStages=Fusion.ids(row,"stageIds","stageId");
            if(rowStages.length()>0){
                JSONObject paired=find(stages,rowStages.optString(0));
                if(paired!=null)Fusion.copyAnalogy(row,paired);
            }
            mappingCard(c,row);
        }
    }
    void confirmRestore(JSONObject x,JSONObject item,boolean process,Runnable backTo){
        String message=process
            ?"恢复前会先把当前过程和映射写入历史。若当前映射不再对应该过程，将保留映射历史并清空当前映射，需要重新映射。"
            :"恢复前会先把当前过程和映射写入历史。恢复映射时会一并恢复它所属的过程，避免两者错位。";
        new AlertDialog.Builder(this).setTitle(process?"恢复该过程为当前版本？":"恢复该映射为当前版本？")
            .setMessage(message).setNegativeButton("取消",null)
            .setPositiveButton("恢复",(d,w)->perform(()->{
                if(process)Archive.restoreProcess(x,item);else Archive.restoreMapping(x,item);
                save();openSession(x);
            })).show();
    }
    void history(){
        currentTab="history";screen("成长与复盘","对比不同路径的实际效果",null,true);
        LinearLayout awards=card();heading(awards,"成就");String[] available={"第一步","持续行动","完整旅程","多目标协同","挑战突破","经验复盘","目标达成"};
        JSONArray unlocked=a(data,"achievements");for(String v:available)add(awards,txt((contains(unlocked,v)?"✓  ":"○  ")+v,15,contains(unlocked,v)?GREEN:MUTED,false),8);
        LinearLayout compare=card();heading(compare,"路径效果对比");JSONArray goals=a(data,"goals"),sessions=a(data,"sessions");
        boolean has=false;
        for(int g=0;g<goals.length();g++){
            JSONObject goal=at(goals,g);boolean show=false;LinkedHashMap<String,int[]> groups=new LinkedHashMap<>();
            for(int j=0;j<sessions.length();j++){JSONObject x=at(sessions,j);if(!s(goal,"id").equals(s(x,"primary"))||x.optInt("cursor")==0)continue;
                String title=s(o(x,"path"),"title");int[] stats=groups.computeIfAbsent(title,k->new int[6]);stats[0]++;stats[5]+=a(x,"adjustments").length();stats[1]+=x.optInt("cursor");stats[2]+=Fusion.plannedSteps(x);if("completed".equals(s(x,"status")))stats[3]++;if(x.optBoolean("best"))stats[4]=1;}
            if(!groups.isEmpty()){has=true;label(compare,s(goal,"title"));for(Map.Entry<String,int[]> e:groups.entrySet()){int[] m=e.getValue();paragraph(compare,e.getKey()+(m[4]>0?"  ★ 最有效":""));progress(compare,100*m[1]/Math.max(1,m[2]));muted(compare,"执行 "+m[1]+"/"+m[2]+" 步 · 完成 "+m[3]+"/"+m[0]+" 次旅程 · 调整 "+m[5]+" 次");}}
        }
        if(!has)muted(compare,"实际执行后显示路径完成率与最有效标记。");
        for(int i=sessions.length()-1;i>=0;i--){JSONObject x=at(sessions,i);LinearLayout c=card();heading(c,s(x,"goalTitle"));paragraph(c,s(o(x,"path"),"title")+(x.optBoolean("best")?" · ★":""));muted(c,state(x)+" · "+date(x.optLong("created")));btn(c,"查看记录",false,()->openSession(x));}
        btn(body,"导出本地历史记录（JSON）",false,this::export);
    }
    void export(){
        new AlertDialog.Builder(this).setTitle("导出敏感历史记录？").setMessage("文件包含计划、草稿、个人特点、试用记录、目标、角色参数、过程、映射、过程与映射历史版本和现实行动证据，不包含 API Key。请保存在安全位置。").setNegativeButton("取消",null).setPositiveButton("选择文件",(d,w)->{
            exportSnapshot=data.toString();Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.setType("application/json");intent.addCategory(Intent.CATEGORY_OPENABLE);intent.putExtra(Intent.EXTRA_TITLE,"DesirePath-history-"+new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.ROOT).format(new Date())+".json");startActivityForResult(intent,71);
        }).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent intent){
        super.onActivityResult(request,result,intent);if(request==71&&result==RESULT_OK&&intent!=null&&intent.getData()!=null){try(OutputStream out=getContentResolver().openOutputStream(intent.getData(),"w")){if(out==null||exportSnapshot.isEmpty())throw new IOException("暂无有效导出数据");out.write(exportSnapshot.getBytes(StandardCharsets.UTF_8));toast("导出成功");}catch(Exception e){err(e);}finally{exportSnapshot="";}}
        else if(request==71)exportSnapshot="";
    }
    void share(JSONObject x){
        if(!data.optBoolean("shareEnabled"))return;
        JSONObject path=o(x,"path");
        StringBuilder template=new StringBuilder("DesirePath 策略模板\n");
        template.append("难度 · ").append(s(o(x,"params"),"difficulty"));
        template.append("\n行动节奏 · ").append(Planning.loadRule(o(x,"params")));
        JSONArray rows=a(x,"mapping");
        for(int i=0;i<rows.length();i++){
            JSONObject row=at(rows,i);
            template.append("\n第 ").append(i+1).append(" 步 · ");
            template.append(row.has("pace")?"按计划节奏执行":"执行并检查证据");
            if(row.has("fallback"))template.append("，遇阻切换到最小行动");
            if(a(row,"secondary").length()>0)template.append("，核对共享成果");
        }
        screen("匿名策略预览","请检查文字，不要包含个人信息",()->review(x),false);
        LinearLayout c=card();
        EditText draft=edit(c,"可编辑的分享内容",template.toString(),"填写匿名策略",true);
        muted(c,"默认不带入目标、原始行动、角色或证据。若添加下方策略，请自行删去可能识别个人身份的细节。");
        if(path.has("strategy"))btn(c,"添加本次策略与遇阻预案供编辑",false,()->draft.append("\n"+s(path,"strategy")+"\n"+s(path,"fallback")));
        btn(c,"检查最终内容",true,()->{
            String content=val(draft);
            if(content.isEmpty()){toast("请填写模板");return;}
            new AlertDialog.Builder(this).setTitle("确认分享以下文字？").setMessage(content).setNegativeButton("返回编辑",null).setPositiveButton("分享",(d,w)->{
                if(!data.optBoolean("shareEnabled"))return;
                Intent send=new Intent(Intent.ACTION_SEND);send.setType("text/plain");send.putExtra(Intent.EXTRA_TEXT,content);startActivity(Intent.createChooser(send,"分享策略"));
            }).show();
        });
    }
    Route general(){return Providers.pathRoute(store.prefs.getBoolean("useAzure",false));}
    String processProvider(){return Providers.normalize(store.prefs.getString(Providers.PROCESS_PROVIDER,Providers.XAI));}
    boolean processUsesAzure(){return Providers.processUsesAzure(processProvider());}
    Route processRoute(){return Providers.processRoute(processProvider());}
    Route mappingRoute(){return Providers.mappingRoute(processProvider());}
    void markProcessProvider(JSONObject x){
        boolean azure=processUsesAzure();
        put(x,"processProviderUsed",azure?Providers.AZURE:Providers.XAI);
        put(x,"searchVerified",!azure);
        if(azure)x.remove("searchVerified");
    }
    void markMappingProvider(JSONObject x){
        put(x,"mappingProviderUsed",processUsesAzure()?Providers.AZURE:Providers.XAI);
    }
    String providerStatus(JSONObject x){
        return Providers.processStatus(a(x,"process").length()>0,s(x,"processProviderUsed"),x.optBoolean("searchVerified"),processProvider());
    }
    boolean azureConfigured(){
        try{return Providers.azureReady(address(Route.AZURE),modelFor(Route.AZURE),!store.getKey("azure").isEmpty());}
        catch(Exception e){return false;}
    }
    void runProcessAi(JSONArray ids,String message,String prompt,Result result){
        runRoleAi(processRoute(),RoleOutput.scenes(ids),message,prompt,result);
    }
    String compatibilityModel="";
    void runRoleAi(Route route,RoleOutput role,String message,String prompt,Result result){
        if(route==Route.AZURE){
            if(!azureConfigured()){new AlertDialog.Builder(this).setTitle("需配置 Azure").setMessage(Providers.missingAzureMessage()).setPositiveButton("前往设置",(d,w)->settings()).setNegativeButton("取消",null).show();return;}
            if(!store.prefs.getBoolean(Providers.AZURE_PROCESS_CONSENT,false)){new AlertDialog.Builder(this).setTitle("需单独授权").setMessage(Providers.missingConsentMessage(true)).setPositiveButton("前往设置",(d,w)->settings()).setNegativeButton("取消",null).show();return;}
        }
        if(route.xai()&&modelFor(route).equals(compatibilityModel))role=role.compatible();
        runAi(route,message,prompt,result,role,null);
    }
    String modelFor(Route route){return route==Route.GENERAL?store.model():store.prefs.getString(route.slot()+"model",route.xai()?"grok-4.7":"");}
    String address(Route route){return route.xai()?Route.GROK:route==Route.AZURE?store.prefs.getString("azureendpoint",""):store.endpoint();}
    interface Source {List<Catalog.Entry> load() throws Exception;}
    interface Pick {void accept(Catalog.Entry entry);}
    final ExecutorService catalogs=Executors.newFixedThreadPool(3);
    final class ModelMenu {
        final Route route;
        final Pick pick;
        final TextView state;
        final Button select;
        final EditText model;
        final LinearLayout owner;
        List<Catalog.Entry> items=new ArrayList<>();
        int revision;
        String title;
        ModelMenu(LinearLayout card,Route route,EditText model,Pick pick){
            this.route=route;this.pick=pick;this.model=model;owner=root;
            state=txt("",13,MUTED,false);
            select=button("选择模型与版本",false,()->showPicker(title,items,e->{
                pick.accept(e);
                state.setText("已选择 "+e.label);
            }));
            add(card,state,6);add(card,select,8);
            clear();
        }
        void clear(){
            revision++;items=new ArrayList<>();select.setEnabled(false);select.setVisibility(View.GONE);
            state.setText("保存密钥后自动加载模型，也可直接填写模型名称。");
        }
        void refresh(boolean open){
            if(route==Route.AZURE){
                clear();
                String project=store.prefs.getString("azureProject","");
                if(project.isEmpty()||!store.prefs.contains("foundrykey")){
                    state.setText("填写项目终结点和项目访问令牌并保存后，自动加载该项目的部署。也可直接填写部署名。");
                    return;
                }
                String encrypted=store.prefs.getString("foundrykey","");
                load("项目部署 · "+project.substring(project.lastIndexOf('/')+1),()->{
                    String token=store.getKey("foundry");
                    if(!encrypted.equals(store.prefs.getString("foundrykey",""))||
                        !project.equals(store.prefs.getString("azureProject","")))throw new IOException("配置已变动，请刷新");
                    return Catalog.deployments(project,token);
                },open);
                return;
            }
            String addr=address(route);
            if(!store.prefs.contains(route.slot()+"key")){clear();return;}
            String encrypted=store.prefs.getString(route.slot()+"key","");
            load(route.xai()?"xAI 模型与版本":"兼容模型",()->{
                String secret=store.getKey(route.slot());
                if(!encrypted.equals(store.prefs.getString(route.slot()+"key",""))||!addr.equals(address(route)))
                    throw new IOException("配置已变动，请刷新");
                return route.xai()?Catalog.xai(secret):Catalog.models(Catalog.directory(addr),secret,false,"");
            },open);
        }
        void load(String heading,Source source,boolean open){
            clear();
            int ticket=revision;
            title=heading;
            state.setText("正在加载 "+heading+"…");
            catalogs.submit(()->{
                try{
                    List<Catalog.Entry> list=source.load();
                    if(list.isEmpty()&&route!=Route.AZURE)throw new IOException("当前凭据未返回模型，请检查读取权限");
                    runOnUiThread(()->{
                        if(ticket!=revision||owner!=root||isFinishing()||isDestroyed())return;
                        items=list;
                        if(list.isEmpty()){state.setText(heading+" · 当前项目没有可见部署");return;}
                        int count=0;String selected="",notice="";
                        for(Catalog.Entry entry:list){
                            if(entry.id.isEmpty()){notice=entry.label;continue;}
                            count++;
                            if(entry.id.equals(val(model)))selected=entry.label;
                        }
                        state.setText(heading+" · "+count+" 项"+(selected.isEmpty()?"":"\n当前 "+selected)+(notice.isEmpty()?"":"\n"+notice));
                        if(route==Route.AZURE&&selected.isEmpty()&&!val(model).isEmpty())
                            state.append("\n当前填写的部署不在项目列表中，请重新选择。");
                        select.setText((route==Route.AZURE?"切换部署与版本（":"更换模型或版本（")+count+"）");
                        select.setVisibility(View.VISIBLE);select.setEnabled(count>0);
                        if(open&&count>0&&!busy)select.performClick();
                    });
                }catch(Exception e){
                    runOnUiThread(()->{
                        if(ticket==revision&&owner==root&&!isDestroyed())
                            state.setText(heading+"加载失败 · "+e.getMessage()+"。可刷新或手动输入。");
                    });
                }
            });
        }
    }
    void showPicker(String title,List<Catalog.Entry> list,Pick pick){
                    LinearLayout panel=vertical();panel.setPadding(dp(16),dp(8),dp(16),dp(4));
                    EditText query=edit(panel,"搜索模型或部署名称","","输入关键词",false);
                    ListView results=new ListView(this);
                    ArrayAdapter<String> labels=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1);
                    results.setAdapter(labels);
                    List<Catalog.Entry> visible=new ArrayList<>();
                    Runnable filter=()->{
                        visible.clear();labels.clear();
                        for(Catalog.Entry e:list)if(e.label.toLowerCase(Locale.ROOT).contains(val(query).toLowerCase(Locale.ROOT))){
                            visible.add(e);labels.add(e.label);
                        }
                    };
                    filter.run();
                    query.addTextChangedListener(new android.text.TextWatcher(){
                        public void beforeTextChanged(CharSequence s,int start,int count,int after){}
                        public void onTextChanged(CharSequence s,int start,int before,int count){filter.run();}
                        public void afterTextChanged(android.text.Editable s){}
                    });
                    panel.addView(results,new LinearLayout.LayoutParams(-1,Math.min(dp(360),getResources().getDisplayMetrics().heightPixels/2)));
                    AlertDialog picker=new AlertDialog.Builder(this).setTitle(title+" · "+list.size()).setView(panel).setNegativeButton("关闭",null).show();
                    results.setOnItemClickListener((p,v,i,id)->{
                        Catalog.Entry entry=visible.get(i);
                        if(entry.id.isEmpty())return;
                        picker.dismiss();perform(()->pick.accept(entry));
                    });
    }
    void profile(Route route,String title){
        String slot=route.slot();
        LinearLayout c=card();heading(c,title);
        boolean azure=route==Route.AZURE;
        if(route.xai())muted(c,"选择 xAI 时，生成使用联网搜索。映射和反馈也可改用 Azure 部署模型。");
        EditText url=route.xai()?null:edit(c,azure?"Azure 资源地址":"Chat Completions 完整地址",address(route),azure?"https://资源名.openai.azure.com":"https://…/v1/chat/completions",false);
        EditText model=edit(c,azure?"部署名称":"模型 ID",modelFor(route),"可先保存密钥再选择",false);
        EditText key=edit(c,"API Key","",store.prefs.contains(slot+"key")?"已保存，留空保留":"请填写密钥",false);
        key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        model.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        ModelMenu menu=new ModelMenu(c,route,model,e->{
            model.setText(e.id);
            if(val(key).isEmpty()&&(url==null||val(url).equals(address(route)))){
                store.prefs.edit().putString(slot+"model",e.id).apply();
                toast("已切换至 "+e.id);
            }else toast("已填入，请保存修改后的配置");
        });
        menu.refresh(false);
        btn(c,"刷新已保存账户的模型",false,()->menu.refresh(true));
        CheckBox consent=check(c,route.xai()?"允许发送启用的个人预案、角色配置、所选路径、关联目标、过程全文与反馈给 xAI，并使用联网搜索":"允许发送计划条件与修订、启用的现实特点、目标、行动证据、所选历史摘要和复盘内容给此服务",store.prefs.getBoolean(slot+"aiConsent",false));
        btn(c,route.xai()?"保存 xAI 并加载模型":"保存兼容配置并加载模型",true,()->perform(()->{
            String endpoint=route.endpoint(url==null?"":val(url));
            if(!endpoint.equals(address(route))&&val(key).isEmpty()&&store.prefs.contains(slot+"key"))throw new IllegalArgumentException("修改地址后请重新输入对应密钥");
            if(val(key).isEmpty()&&!store.prefs.contains(slot+"key"))throw new IllegalArgumentException("请填写 API Key");
            SharedPreferences.Editor prefs=store.prefs.edit().putString(slot+"model",val(model)).putBoolean(slot+"aiConsent",consent.isChecked());
            if(!route.xai())prefs.putString(slot+"endpoint",endpoint).putBoolean("useAzure",false);
            try{if(!val(key).isEmpty())store.encrypt(prefs,slot,val(key));}catch(Exception e){throw new IllegalStateException("密钥保存失败");}
            if(!prefs.commit())throw new IllegalStateException("保存配置失败");
            key.setText("");key.setHint("密钥已保存，留空沿用");
            if(!route.xai())settingsStatus.setText("路径与复盘当前使用兼容接口");
            toast("已保存，正在加载模型");menu.refresh(true);
        }));
        btn(c,route.xai()?"测试已保存的 xAI 联网搜索":"测试已保存的连接",false,()->runAi(route,"测试连接",(route.xai()?"用 web_search 搜索 Android 官网。":"")+"仅返回 JSON {\"ok\":true}",r->{if(!r.optBoolean("ok"))throw new IllegalArgumentException("响应格式不符");toast(route.xai()?"xAI 已完成联网搜索":"连接成功");}));
        btn(c,"清除此密钥",false,()->new AlertDialog.Builder(this).setTitle("清除此服务的密钥？").setNegativeButton("取消",null).setPositiveButton("清除",(d,w)->{try{store.setKey(slot,"");settings();}catch(Exception e){err(e);}}).show());
    }
    TextView settingsStatus;
    void azureProfile(){
        LinearLayout c=card();
        heading(c,"Azure · 项目部署");
        EditText project=edit(c,"Foundry 项目终结点",store.prefs.getString("azureProject",""),"https://资源名.services.ai.azure.com/api/projects/项目名",false);
        project.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        EditText auth=edit(c,"Entra 项目访问令牌（加密保存）","",store.prefs.contains("foundrykey")?"已保存，过期后请更新":"用于读取部署，手动填写部署可留空",false);
        auth.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        auth.setSaveEnabled(false);
        muted(c,"从 Foundry 项目概述复制终结点。仅查询此项目，令牌过期后可在 Azure Cloud Shell 执行下方命令获取新令牌。");
        TextView command=txt("az account get-access-token --resource https://ai.azure.com --query accessToken -o tsv",13,WHITE,false);
        command.setTextIsSelectable(true);add(c,command,6);
        Spinner protocol=select(c,"接口类型",AzureWire.LABELS,AzureWire.LABELS[0]);
        muted(c,"完整接口地址选自动识别。只有资源根地址时，请按部署选择接口。Claude 请使用 services.ai.azure.com 的资源并选 Claude。测试只请求简短回复，可能产生少量费用。");
        EditText url=edit(c,"推理地址（已填项目可留空）",address(Route.AZURE),"https://资源名.openai.azure.com",false);
        url.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        EditText model=edit(c,"部署名称",modelFor(Route.AZURE),"可先保存密钥再选择",false);
        model.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        EditText key=edit(c,"Azure API Key","",store.prefs.contains("azurekey")?"密钥已保存，留空沿用":"请填写 Azure 密钥",false);
        key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        muted(c,"API Key 用于模型推理。切换版本会更新本机使用的部署，不修改云端部署。");
        TextView status=txt("",14,MUTED,false);
        Pick choose=e->{
            if(!e.resource.equals(Catalog.project(val(project)))||!val(auth).isEmpty()||!val(key).isEmpty()||
                    !e.resource.equals(store.prefs.getString("azureProject",""))||
                    !val(url).equals(address(Route.AZURE)))throw new IllegalArgumentException("项目或密钥已更改，请先保存再选择");
            AzureConfig selected=AzureWire.forDeployment(val(url),protocol.getSelectedItemPosition(),e);
            store.prefs.edit().putString("azuremodel",selected.model).putString("azureendpoint",selected.endpoint).apply();
            model.setText(selected.model);url.setText(selected.endpoint);protocol.setSelection(0);
            status.setText("已保存 Azure 选择 · "+selected.model);
            toast("已切换 Azure 部署");
        };
        ModelMenu menu=new ModelMenu(c,Route.AZURE,model,choose);
        project.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                menu.clear();menu.state.setText("保存新项目后加载部署");
            }
            public void afterTextChanged(android.text.Editable s){}
        });
        menu.refresh(false);
        btn(c,"刷新当前项目部署",false,()->{
            if(!val(project).equals(store.prefs.getString("azureProject",""))||!val(auth).isEmpty()){
                toast("请先保存新项目或令牌");return;
            }
            menu.refresh(true);
        });
        CheckBox consent=check(c,"允许将计划条件与修订、启用的现实特点、目标、证据和所选复盘摘要发给此 Azure 服务",store.prefs.getBoolean("azureaiConsent",false));
        btn(c,"保存并启用 Azure",true,()->azureAction(menu,project,auth,protocol,url,model,key,consent,status,false));
        btn(c,"测试当前填写的 Azure 配置",false,()->azureAction(menu,project,auth,protocol,url,model,key,consent,status,true));
        add(c,status,10);
        btn(c,"清除 Azure 密钥与项目令牌",false,()->new AlertDialog.Builder(this).setTitle("清除 Azure 密钥与项目令牌？").setNegativeButton("取消",null).setPositiveButton("清除",(d,w)->{
            try{store.setKey("azure","");store.setKey("foundry","");auth.setText("");auth.setHint("用于读取部署");menu.clear();key.setText("");key.setHint("请填写 Azure 密钥");status.setText("已清除 Azure 密钥与项目令牌");}
            catch(Exception e){status.setText("密钥清除失败");}
        }).show());
    }
    void azureAction(ModelMenu menu,EditText project,EditText auth,Spinner protocol,EditText url,EditText model,EditText key,CheckBox consent,TextView status,boolean probe){
        status.setTextColor(GOLD);
        try{
            String endpoint=val(project).isEmpty()?"":Catalog.project(val(project));
            String token=val(auth).replaceFirst("(?i)^Bearer +","");
            if(endpoint.isEmpty()&&!token.isEmpty())throw new IllegalArgumentException("请填写令牌对应的项目终结点");
            boolean changed=!endpoint.equals(store.prefs.getString("azureProject",""));
            String deployment=changed&&!endpoint.isEmpty()&&val(model).equals(modelFor(Route.AZURE))?"":val(model);
            String inference=Catalog.inference(endpoint,val(url));
            if(changed&&deployment.isEmpty()&&inference.contains("/openai/deployments/"))inference=Catalog.origin(inference);
            AzureConfig config=new AzureConfig(AzureWire.select(inference,protocol.getSelectedItemPosition()),deployment);
            if(probe&&config.model.isEmpty())throw new IllegalArgumentException("请填写 Azure 部署名称");
            String typed=val(key);
            if(typed.isEmpty()&&store.prefs.contains("azurekey")&&!Catalog.origin(config.endpoint).equalsIgnoreCase(Catalog.origin(address(Route.AZURE))))
                throw new IllegalArgumentException("接口已改变，请重新输入此资源对应的密钥");
            String secret=typed.isEmpty()?store.getKey("azure"):typed;
            if(secret.isEmpty())throw new IllegalArgumentException("请填写 Azure API Key");
            if(!probe){
                SharedPreferences.Editor editor=store.prefs.edit().putString("azureendpoint",config.endpoint)
                    .putString("azuremodel",config.model).putBoolean("azureaiConsent",consent.isChecked()).putBoolean("useAzure",true);
                editor.putString("azureProject",endpoint);
                if(changed)editor.remove("foundrykey").remove("foundryiv");
                if(!token.isEmpty())store.encrypt(editor,"foundry",token);
                if(!typed.isEmpty())store.encrypt(editor,"azure",typed);
                if(!editor.commit())throw new IOException("配置写入失败，请检查设备可用空间");
                if(!secret.equals(store.getKey("azure")))throw new IOException("密钥回读失败，请重新填写");
                url.setText(config.endpoint);protocol.setSelection(0);model.setText(config.model);key.setText("");key.setHint("密钥已保存，留空沿用");
                settingsStatus.setText("路径与复盘当前使用 Azure");
                status.setTextColor(GREEN);
                status.setText((config.model.isEmpty()?"密钥已保存，请选择部署":"已保存并启用 "+config.model)+(consent.isChecked()?"":"。业务数据发送尚未授权，勾选后请再保存。"));
                toast("Azure 配置已保存");
                project.setText(endpoint);auth.setText("");
                auth.setHint(store.prefs.contains("foundrykey")?"已保存，过期后请更新":"用于读取部署");
                menu.refresh(true);
                return;
            }
            status.setText("正在测试 "+config.model);
            busy=true;
            ProgressDialog wait=new ProgressDialog(this);
            wait.setMessage("正在测试 Azure 连接…");wait.setCancelable(false);wait.show();
            worker.submit(()->{
                String error=null;
                try{Ai.send(Route.AZURE,config.endpoint,secret,config.model,"Hello",true);}
                catch(java.net.SocketTimeoutException e){error="连接超时，请检查网络或资源防火墙";}
                catch(java.net.UnknownHostException e){error="无法解析主机名，请检查资源地址和网络";}
                catch(IOException e){error=e.getMessage()==null?"网络请求失败":e.getMessage();}
                catch(Exception e){error="返回数据格式异常，请核对所选模型接口";}
                final String result=error;
                runOnUiThread(()->{
                    busy=false;if(isFinishing()||isDestroyed())return;
                    wait.dismiss();status.setTextColor(result==null?GREEN:GOLD);
                    status.setText(result==null?"连接成功 · "+config.model+"。测试不会保存修改。":"连接失败 · "+result);
                    toast(result==null?"Azure 连接成功":"连接失败，详情见测试按钮下方");
                });
            });
        }catch(IllegalArgumentException|IOException e){status.setText(e.getMessage());toast(e.getMessage());}
        catch(Exception e){status.setText("设备无法读写加密密钥，请重新填写密钥后保存");}
    }
    void processProviderCard(){
        LinearLayout c=card();heading(c,"角色过程与映射服务");
        muted(c,"此选择只影响过程生成、重新生成、映射、反馈修订和复核，不影响路径与复盘所用服务。");
        Spinner provider=select(c,"使用",new String[]{"xAI","Azure 部署模型"},processUsesAzure()?"Azure 部署模型":"xAI");
        CheckBox consent=check(c,"允许将启用的个人预案、角色配置、所选路径、关联目标、过程全文与反馈发给 Azure 部署模型",store.prefs.getBoolean(Providers.AZURE_PROCESS_CONSENT,false));
        muted(c,"Azure 使用已保存的部署、地址和密钥。旧的 Azure 授权只覆盖目标、证据和复盘摘要，不能代替这项授权。");
        btn(c,"保存角色过程与映射服务",true,()->perform(()->{
            boolean azure="Azure 部署模型".equals(val(provider));
            if(azure&&!azureConfigured())throw new IllegalArgumentException(Providers.missingAzureMessage());
            if(!store.prefs.edit().putString(Providers.PROCESS_PROVIDER,azure?Providers.AZURE:Providers.XAI)
                    .putBoolean(Providers.AZURE_PROCESS_CONSENT,consent.isChecked()).commit())
                throw new IllegalStateException("保存配置失败");
            toast(azure?"角色过程与映射将使用 Azure":"角色过程与映射将使用 xAI");
            settings();
        }));
    }
    void settings(){
        currentTab="settings";screen("设置","角色过程与映射可选择 xAI 或 Azure",null,true);
        settingsStatus=txt("路径与复盘当前使用 "+(general()==Route.AZURE?"Azure":"兼容接口")+" · 角色过程与映射当前使用 "+Providers.label(processProvider()),15,GOLD,true);
        add(body,settingsStatus,10);
        btn(body,"我的特点 · 困难与优势",false,()->traits.list(this::settings));
        btn(body,"自定义角色扮演过程提示词",false,()->editTemplate(null));
        processProviderCard();
        azureProfile();
        profile(Route.PROCESS,"xAI · 角色过程与映射");
        profile(Route.GENERAL,"其他兼容接口");
        LinearLayout privacy=card();heading(privacy,"本地隐私");muted(privacy,"历史保存在应用私有目录；关闭系统备份、密钥通过 Android Keystore 加密。截图和录屏默认禁止，可用下方开关允许。AI 请求发送到你选择的外部服务，具体留存规则由服务商决定。");
        CheckBox screenshots=check(privacy,"允许截图和录屏",Privacy.allowScreenshots(store.prefs.getBoolean(Privacy.ALLOW_SCREENSHOTS,false)));
        screenshots.setOnCheckedChangeListener((b,checked)->perform(()->{
            if(!store.prefs.edit().putBoolean(Privacy.ALLOW_SCREENSHOTS,checked).commit())throw new IllegalStateException("保存截图设置失败");
            applyScreenshotPolicy();
        }));
        CheckBox share=check(privacy,"启用匿名策略模板分享（默认关闭）",data.optBoolean("shareEnabled"));share.setOnCheckedChangeListener((b,checked)->perform(()->{put(data,"shareEnabled",checked);save();}));btn(privacy,"导出历史数据",false,this::export);
        muted(privacy,"DesirePath V2.6.25");
    }
    interface Result {void accept(JSONObject result);}
    void runAi(Route route,String message,String prompt,Result result){runAi(route,message,prompt,result,null,null);}
    void runPlanAi(String message,String prompt,boolean stream,Result result){
        runAi(general(),message,prompt,result,null,stream?PlanStream.Mode.STREAM:PlanStream.Mode.BUFFERED);
    }
    private void runAi(Route route,String message,String prompt,Result result,RoleOutput role,PlanStream.Mode planMode){
        if(busy)return;
        if(role!=null){
            if(!Providers.processConsent(route==Route.AZURE,store.prefs.getBoolean("xaiaiConsent",false),store.prefs.getBoolean(Providers.AZURE_PROCESS_CONSENT,false))){
                new AlertDialog.Builder(this).setTitle("需配置 AI 服务").setMessage(Providers.missingConsentMessage(route==Route.AZURE)).setPositiveButton("前往设置",(d,w)->settings()).setNegativeButton("取消",null).show();return;
            }
        }else if(!store.prefs.getBoolean(route.slot()+"aiConsent",false)){new AlertDialog.Builder(this).setTitle("需配置 AI 服务").setMessage("AI 推理、生成和映射需调用你选择的服务。请填写配置并同意数据发送。").setPositiveButton("前往设置",(d,w)->settings()).setNegativeButton("取消",null).show();return;}
        final String endpoint=address(route),model=modelFor(route),key;try{key=store.getKey(route.slot());if(key.isEmpty()||model.isEmpty())throw new IllegalArgumentException("请在设置中配置模型和 API Key。");}catch(Exception e){err(e);return;}
        busy=true;
        Transport.Progress progress=new Transport.Progress();
        active=progress;
        ProgressDialog dialog=new ProgressDialog(this);
        dialog.setTitle(message);dialog.setMessage(progress.summary());dialog.setCancelable(false);
        dialog.setButton(DialogInterface.BUTTON_NEGATIVE,"停止等待",(d,w)->{
            if(active!=progress)return;
            progress.cancel();active=null;busy=false;
            toast("已断开本次请求，服务端可能已计费");
        });
        dialog.show();
        Handler clock=new Handler(Looper.getMainLooper());
        clock.post(new Runnable(){
            public void run(){
                if(active!=progress||isDestroyed()||isFinishing())return;
                dialog.setMessage(model+"\n"+progress.summary());
                clock.postDelayed(this,1000);
            }
        });
        worker.submit(()->{
            try{
                JSONObject response=Ai.send(route,endpoint,key,model,prompt,false,progress,planMode,role);
                runOnUiThread(()->{
                    if(active!=progress||isFinishing()||isDestroyed())return;
                    active=null;busy=false;dialog.dismiss();perform(()->result.accept(response));
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(active!=progress||isFinishing()||isDestroyed())return;
                    active=null;busy=false;dialog.dismiss();
                    if(e instanceof IOException){
                        String reason=e.getMessage();
                        if(e instanceof java.net.UnknownHostException)reason="无法解析服务地址，请检查网络";
                        if(!(e instanceof InterruptedIOException)&&!String.valueOf(reason).contains(" 秒"))reason+="\n"+progress.summary();
                        String detail=model+"\n"+reason+"\n服务端可能已经计费。重试只重新发送当前步骤。";
                        if(planMode!=null&&e instanceof InterruptedIOException){
                            detail+="\n本段未完成，已保存的进度不受影响。";
                            if("等待响应头".equals(progress.phase))detail+="若反复在此处断开，可换网络或在设置中切换部署，再从当前步骤继续。";
                        }
                        AlertDialog.Builder failed=new AlertDialog.Builder(this).setTitle(message+" · 请求失败")
                            .setNegativeButton("关闭",null).setPositiveButton("重试此步骤",(d,w)->runAi(route,message,prompt,result,role,planMode));
                        if(role!=null&&role.structured&&route.xai()&&
                            (reason.startsWith("HTTP 400 ")||reason.startsWith("HTTP 422 "))){
                            detail+="\n如果模型不支持结构化输出，兼容重试会在本次打开应用期间对该模型省略格式参数，联网设置保持不变。";
                            failed.setNeutralButton("兼容重试",(d,w)->{
                                compatibilityModel=model;
                                runAi(route,message,prompt,result,role.compatible(),null);
                            });
                        }
                        if(detail.contains("模型返回预览")){
                            TextView view=txt(detail,15,WHITE,false);view.setBackgroundColor(PANEL);view.setTextIsSelectable(true);view.setPadding(dp(20),dp(12),dp(20),dp(12));
                            ScrollView scroll=new ScrollView(this);scroll.addView(view);failed.setView(scroll);
                        }else failed.setMessage(detail);
                        failed.show();
                    }else err(new IOException(message+" · "+e.getMessage()));
                });
            }
        });
    }
}
