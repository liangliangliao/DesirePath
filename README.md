# DesirePath · V2.6.8

Azure 仅查询指定的 Foundry 项目部署，不遍历订阅或请求资源级模型目录。填写项目概述中的终结点（`https://资源名.services.ai.azure.com/api/projects/项目名`）、Entra 令牌及推理 API Key，保存后选择部署。令牌可在 Azure Cloud Shell 中运行 `az account get-access-token --resource https://ai.azure.com --query accessToken -o tsv` 获取。令牌在本机加密保存，过期后重新填写。仅手动配置推理时可不填项目与令牌。

xAI 生成进度显示阶段、秒数及接收字符。联网工具最多运行三轮，在支持的 Grok 4.3、4.5、4.6、4.7 上使用 low 推理强度。连接中断只在已经收到完整正文结束标记并通过结构及搜索校验时恢复。停止等待会取消客户端连接，服务端可能已经计费，不自动重发。
Azure 支持 Claude Messages、Foundry 模型推理、Chat Completions（v1 或带部署版本）和 Responses。根地址需按部署选接口，完整地址选自动识别。测试只请求简短回复，不保存修改。保存并启用后，业务数据发送另需勾选授权。
设置支持编辑全局过程生成指令。生成或重生成前可用旅程数据本地预览。填入默认后需要保存。已有结果不自动重算。
原生 Android 目标行动与 AI 多路径推理应用。依据 2026-12-23 的 V2.6 产品方案开发，默认目标为「阅读并真正读完一本书」，默认角色 JULIA。

## 使用
1. 保存后自动读取项目部署与版本。选择版本会保存对应部署名与推理地址，不改动云端。xAI 列表单独按密钥读取。
2. 设置中单独填写 xAI 模型和密钥，再配置 Azure 或其他兼容接口，并分别授权、保存和测试。Azure 使用资源根地址及部署名称，走 OpenAI v1 Chat Completions。xAI 使用官方 https://api.grok.com/v1/responses，生成和重生成强制 web_search 并检查返回记录。映射和反馈只用 xAI，不搜索。路径和复盘用选中的通用服务。搜索可能另计费用。
3. 选择或新建目标，AI 生成 3–5 条路径；选择路径、填写参数，并可关联多个次要目标。
4. 过程生成使用可编辑模板。内置模板优先使用旅程场景，未填写时使用主目标。旧版自定义文本不自动替换。若要恢复内置内容，在设置中选择「填入默认提示词」后保存。映射默认一次请求，本地校验后保存。额外复核可按需单独执行，失败不影响已保存结果。
5. 执行并提交证据。共享行动需用户确认，目标独立进度同步；可暂停、切换、反馈调整。
6. 完成旅程后 AI 复盘，比较完成率、标记有效路径、解锁成就、导出历史。

AI 模型及密钥由用户配置；没有预置或提交密钥。模型拒绝、网络异常和不符合结构的结果不会被伪造为成功。实际内容及供应商限制以服务端响应为准。所有角色均为虚构、自愿的成年人。

## Android 构建
- JDK 17、Gradle 8.9、Android SDK Platform 35、Build Tools 35.0.0、AGP 8.7.3
- Android 8.0 (API 26) 或以上。
- 在有上述工具的环境执行：
  `gradle --no-daemon :app:testDebugUnitTest :app:assembleDebug :app:lintDebug`
- GitHub Actions workflow **DesirePath Android** 可自动构建并上传 debug APK/测试报告。
- APK: `app/build/outputs/apk/debug/app-debug.apk`。Debug APK 用于测试，正式分发需配置签名及验收。

## 数据
数据存储于应用私有目录，Android Keystore 加密 API 密钥；禁用系统备份和截图。导出通过系统文件选择器，明确提示敏感数据。匿名分享默认关闭，仅输出不含目标、角色、反馈或证据的策略模板。AI 调用经过用户授权发送必要数据到自己配置的服务商。

## 验收
参见 [V2.6 功能验收清单](docs/acceptance.md)。
