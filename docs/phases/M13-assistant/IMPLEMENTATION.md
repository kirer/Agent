# M13 使用及实现
- 设置中为可信的 MCP 服务器单独启用写入。支持 create_note、append_note、update_note、create_task、add_todo、create_todo、update_task、complete_task、create_event 和 update_event。要求非破坏性、显式非只读、标量输入。写操作单独审批，派发前事务记录 DISPATCHED_UNKNOWN。仅 structuredContent 含 success=true 与有效 id 自动确认，其余提示核对。禁止将写入嵌入批次、读取、重复任务或技能。
- 虚拟屏按应用和显示 ID 导航。设置可增加包名。支持输入搜索词、限定导航点击、滚动、等待文本及读取。整条路径展示在审批卡。第三方应用需要 Shizuku，调试测试页不需要。屏幕使用 PUBLIC、OWN_CONTENT_ONLY 和 PRESENTATION，关闭帧复制，仍需注意其他应用可发现显示设备。
- 在设置开启「提取偏好」后，本地匹配用户第一人称陈述，敏感模式与引用过滤，加密去重。可用 /memory forget 删除。「回答时参考偏好」单独开关，只控制是否把自动偏好用于回答；关闭提取开关会同时停用自动偏好检索。每日 Token 门限按模型已报告用量在请求前检查，非货币计费硬上限。
- READ 工具定义变更时，按端点、名称与读写属性匹配唯一候选，限制一次修复一处。重新验证用户参数并试跑，保留旧版本，新版本需卡片审核。拒绝目标变更或写入升级。
