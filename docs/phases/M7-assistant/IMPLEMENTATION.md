# 首轮实现
SessionActionDispatcher 保留控制词，RuntimeManager 统一管理问答和查询，AgentRepository 在事务中更新状态和卡片。OrchestratorAgent 受限规划，商品词检查后保存查询检查点。ProductMcp 依次尝试最多三个已启用的 HTTPS 或本机服务，支持只读 search_products / product_search，参数为 query 字符串，结果需含价格文本。无结果回退到 Android 11+ 的淘宝虚拟屏无障碍节点，要求 Shizuku 和无障碍可用。移除旧固定点击及 ADBKeyboard 脚本。
输入「记住…」「回忆 关键词」「我的记忆」管理本地记忆。两次查价成功后提议固定模板，批准后「查价 商品名」跳过模型规划。任务中断后等待用户继续，旧版通用模型检查点不再自动执行。界面改用蓝灰半透明卡片和快捷入口。
