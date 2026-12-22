# 淘宝洗碗机价格端到端验收（用户纠正架构）

日期：2026-12-22

## 输入

在主会话输入框输入并发送：`帮我搜下洗碗机价格`。

## 结果

- `OrchestratorAgent.dispatch` 识别淘宝价格查询，创建 jobId `a37f6bfb-7a09-4e4c-904e-375f3249ae46` 的任务 `淘宝搜索洗碗机价格`，主会话回复 `已派发子任务（jobId=a37f6bfb）：在虚拟屏打开淘宝搜索洗碗机价格。`。
- `TaobaoPriceSubagent` 创建虚拟屏 `displayId=16`，通过 Shizuku 启动淘宝，点击搜索栏，ADBKeyboard 广播输入“洗碗机”，搜索后截图并交视觉模型读取结果。
- 主会话收到并显示 `洗碗机搜索结果（来自虚拟屏淘宝子任务）：...`，包含可见商品与价格，例如美的 M10 ¥1726.5、LISSOME 到手价 1899 等（被截断的价格明确标注不可见）。
- 数据库任务行 status=`SUCCEEDED`，task_events 有 SUBAGENT_DISPATCHED / SUBAGENT_STARTED / SUBAGENT_RESULT。

## 证据

- [taobao-dishwasher-e2e-mainchat.png](evidence/taobao-dishwasher-e2e-mainchat.png)
- [taobao-dishwasher-e2e.txt](evidence/taobao-dishwasher-e2e.txt)
- [taobao-dishwasher-e2e-db.txt](evidence/taobao-dishwasher-e2e-db.txt)
- [taobao-search-dishwasher.png](evidence/taobao-search-dishwasher.png)

## 运行前提

- Shizuku v13.6.0 已安装、已启动并授予 Agent 权限（用于跨 display 启动淘宝）。
- ADBKeyboard 已安装并设为当前输入法（用于向虚拟屏搜索框发送 Unicode 文本）。
- 这证明本机测试链路；换机需要重新安装/授权这两个前置。
