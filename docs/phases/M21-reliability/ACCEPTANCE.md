# M21 验收 · 2026-12-26
- testDebugUnitTest 71 项通过。lintDebug 0 错误、26 警告、1 提示。assembleDebug、assembleRelease 通过。小米 10 Android 12 覆盖安装 Debug 冷启动 2421 ms。
- 真实 Magpie 网关获取模型后弹出可搜索列表，含 auto/hy4.1-flash。三处输入框等高，密钥为密码字段。退出保留原配置，未覆盖凭据或切换模型。
- M20 失败指令 Use virtual screen browser to read https://example.com and summarize in Chinese 本次命中本地网页路由。小米浏览器 BrowserActivity 属于虚拟屏 11，主屏 0 保留 TaskActivity。通过真机 Agent 接管按钮进入全屏，ADB 向主屏预览滑动，Agent 转发后虚拟屏获得输入焦点。主屏留白点击恢复焦点，交还按钮后恢复读取。子任务 1/1，展开确认接管后当前网页，主 Agent 给出结论与来源。
- 95 秒内 410 次按屏检查窗口焦点，浏览器在显示屏 0 获得焦点 0 次。释放后只剩 0，浏览器无活动记录。显示屏冲突走单测。未覆盖所有 ROM 和应用自主跳转，采样不能排除采样间隙的瞬时行为。
- 真实模型规划三步独立计算和依赖汇总。详情由 1/2 变为 2/3，最终 3/3，结果包含 42、48 与差值 6。样本不足以估算全部复杂任务成功率。
