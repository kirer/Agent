# M16 实现
- BrowserSearch 检查 com.android.browser 能否处理百度 HTTPS 请求。独立 LOOKUP 名称限定目标，原有百度 App 路径保留。使用固定 URL 和编码参数，Shizuku 通过 am start 在指定 display 打开。
- 与其他虚拟屏操作共用互斥锁。只读目标包、目标屏可见 WebView 文本，排除密码和编辑框，过滤仅标题命中，处理安全验证和首次使用提示。页面为不可信资料。
- 仅浏览器搜索申请独立临时任务和销毁内容标志。Android 34 SDK 源码中该标志为隐藏常量 1 shl 8，不保证各厂商兼容。其他应用仍使用原生命周期。
