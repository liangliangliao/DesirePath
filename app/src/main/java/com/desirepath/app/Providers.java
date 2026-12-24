package com.desirepath.app;

final class Providers {
    static final String PROCESS_PROVIDER="processProvider";
    static final String AZURE_PROCESS_CONSENT="azureProcessConsent";
    static final String XAI="xai";
    static final String AZURE="azure";

    static String normalize(String saved){
        return AZURE.equals(saved)?AZURE:XAI;
    }
    static boolean processUsesAzure(String saved){
        return AZURE.equals(normalize(saved));
    }
    static Route processRoute(String saved){
        return processUsesAzure(saved)?Route.AZURE:Route.PROCESS;
    }
    static Route mappingRoute(String saved){
        return processUsesAzure(saved)?Route.AZURE:Route.MAPPING;
    }
    static Route pathRoute(boolean useAzure){
        return useAzure?Route.AZURE:Route.GENERAL;
    }
    static boolean azureReady(String endpoint,String model,boolean hasKey){
        return endpoint!=null&&!endpoint.trim().isEmpty()&&model!=null&&!model.trim().isEmpty()&&hasKey;
    }
    static boolean processConsent(boolean azure,boolean xaiConsent,boolean azureProcessConsent){
        return azure?azureProcessConsent:xaiConsent;
    }
    static boolean pathConsent(boolean useAzure,boolean azureConsent,boolean generalConsent){
        return useAzure?azureConsent:generalConsent;
    }
    static String label(String saved){
        return processUsesAzure(saved)?"Azure 部署模型":"xAI";
    }
    static String missingAzureMessage(){
        return "角色过程与映射已选择 Azure，但 Azure 部署尚未配置完整。请到设置填写并保存 Azure 地址、部署名称和密钥。不会改用 xAI。";
    }
    static String missingConsentMessage(boolean azure){
        return azure
            ?"请先在设置中单独同意将角色配置、所选路径、关联目标、过程全文与反馈发送给 Azure，再生成或映射。"
            :"请先在设置中同意将角色配置、所选路径、关联目标、过程全文与反馈发送给 xAI。";
    }
    static String processStatus(boolean hasProcess,String used,boolean searchVerified,String selected){
        if(!hasProcess)return "角色过程与映射将使用 "+label(selected)+(processUsesAzure(selected)?"。Azure 结果不要求联网搜索记录。":"。生成使用 xAI 联网搜索。");
        if(AZURE.equals(used))return "本次过程由 Azure 部署模型生成";
        if(searchVerified)return "xAI · 已确认联网搜索";
        if(XAI.equals(used))return "本次过程由 xAI 生成";
        return "生成使用 xAI 联网搜索，映射仅发送给 xAI";
    }
}
