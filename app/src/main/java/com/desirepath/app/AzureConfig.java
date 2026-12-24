package com.desirepath.app;

import java.net.URI;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class AzureConfig {
    static final Pattern DEPLOYMENT=Pattern.compile("/openai/deployments/([A-Za-z0-9._-]+)(?:/chat/completions)?");
    final String endpoint,model;
    AzureConfig(String raw,String deployment){
        String input=raw.trim();
        if(input.isEmpty())throw new IllegalArgumentException("请填写 Azure 资源地址");
        if(!input.contains("://")&&input.contains("."))input="https://"+input;
        URI uri;
        try{uri=URI.create(input);}catch(Exception e){throw new IllegalArgumentException("地址格式错误，请检查空格和网址");}
        if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||uri.getFragment()!=null)
            throw new IllegalArgumentException("请使用 HTTPS 资源地址，不要在地址内填写密钥");
        String base="https://"+uri.getRawAuthority();
        String path=uri.getRawPath().replaceAll("/+$","");
        String query=uri.getRawQuery();
        if(query!=null&&!query.matches("api-version=([0-9]{4}-[0-9]{2}-[0-9]{2}(-preview)?|preview|v1)"))
            throw new IllegalArgumentException("地址仅支持 api-version 参数，请将密钥填入独立输入框");
        Matcher match=DEPLOYMENT.matcher(path);
        String name=deployment.trim();
        String suffix=query==null?"":"?"+query;
        if(path.matches("/anthropic(/v1(/messages)?)?")){
            endpoint=base+"/anthropic/v1/messages"+suffix;
        }else if(path.matches("/openai(/v1)?/responses")){
            endpoint=base+path+suffix;
        }else if(path.matches("/models(/chat/completions)?")||path.equals("/chat/completions")){
            endpoint=base+(path.equals("/chat/completions")?path:"/models/chat/completions")+
                (query==null?"?api-version=2024-05-01-preview":suffix);
        }else if(match.matches()){
            if(!name.isEmpty()&&!name.equals(match.group(1)))throw new IllegalArgumentException("部署名与网址不一致，请核对或留空以自动提取");
            name=match.group(1);
            endpoint=query!=null&&query.startsWith("api-version=20")?
                base+"/openai/deployments/"+name+"/chat/completions"+suffix:
                base+"/openai/v1/chat/completions"+suffix;
        }else{
            if(!path.matches("(/openai)?(/v1)?(/chat/completions)?"))
                throw new IllegalArgumentException("请填写资源根地址并选择接口，或粘贴完整的 Azure 文本接口地址");
            if(name.isEmpty()&&!deployment.equals(""))throw new IllegalArgumentException("请填写部署名称");
            if(query!=null&&query.startsWith("api-version=20")){
                if(!name.matches("[A-Za-z0-9._-]+"))throw new IllegalArgumentException("请填写正确的部署名称");
                endpoint=base+"/openai/deployments/"+name+"/chat/completions"+suffix;
            }else endpoint=base+"/openai/v1/chat/completions"+suffix;
        }
        model=name;
    }
    static boolean legacy(String endpoint){return URI.create(endpoint).getPath().startsWith("/openai/deployments/");}
    static String error(int status){
        switch(status){
            case 400:return "请核对 API 版本及部署是否支持所选接口";
            case 401:return "密钥无效或与资源不匹配，请核对所属资源";
            case 403:return "请检查资源网络限制、密钥认证与访问权限";
            case 404:return "请核对资源地址、部署名称和 API 版本";
            case 429:return "请求受限，请检查配额或稍后重试";
            default:return "请检查服务状态与接口配置";
        }
    }
}
