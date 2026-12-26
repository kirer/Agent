# 需求追踪

本表把 [方案.md](../方案.md) 的关键要求映射到阶段和验证。详细用例和验收证据写在对应阶段的 `ACCEPTANCE.md`。

| ID | 需求 | 方案位置 | 阶段 | 验证方向 |
| --- | --- | --- | --- | --- |
| R-01 | 全应用严格单会话，固定 `sessionId = "main"`，无业务二级页 | 第 1、11 节 | M2 起 | 导航和界面测试；设备点击证据 |
| R-02 | 四类 `SessionItem` 和卡片原地更新 | 第 1.2、8 节 | M2 | Room 测试；时间线 UI 测试 |
| R-03 | 斜杠指令确定性处理，不调用模型 | 第 1.3 节 | M2 | 单元测试；假网关零调用断言 |
| R-04 | 并发多任务时模糊文本弹选择卡，口头确认不能代替按钮 | 第 1.3、11 节 | M2、M5 | 指代消解测试；审批负例 |
| R-05 | 主会话与 `job_traces` 双轨隔离 | 第 3.1、11 节 | M2、M5 | 上下文装配断言；轨迹隔离测试 |
| R-06 | `ModelGateway` 分级、脱敏、Schema 校验、预算熔断和账本 | 第 3.2、11 节 | M2 | 假网关单测；超预算和脱敏用例 |
| R-07 | API 凭据存入 Keystore，不进入 APK、日志和仓库 | 第 3.2 节 | M2 | 静态扫描；日志断言 |
| R-08 | 外部观察封装为不可信数据，结构隔离 | 第 4.1 节 | M2、M3 | 注入文本负例 |
| R-09 | 确定性策略门禁，模型不能直接调用 Driver | 第 4.1 节 | M3 | 越权调用和策略拒绝测试 |
| R-10 | 审批规范化 SHA-256、一次性消费、过期和版本失效 | 第 4.2 节 | M3 | 哈希稳定性测试；字段变更失效测试 |
| R-11 | 派发前 TOCTOU 复核，目标变化立即中止 | 第 4.2、11 节 | M3、M4 | 窗口变化用例；派发前指纹断言 |
| R-12 | 六级风险分类和对应审批或接管策略 | 第 4.3 节 | M3、M4 | 分类表和策略测试 |
| R-13 | 统一 `ExecutionDriver` 的 `probe`、`execute`、`inspect`、`verify`、`pauseToCheckpoint`、`cancel` | 第 5.1 节 | M4 | 接口契约测试；假 Driver 测试 |
| R-14 | 稳定 `AppAdapter` 与可热更 `AdapterRuleBundle`，签名、版本、原子替换和回滚 | 第 5.2 节 | M4 | 规则包校验和回滚测试 |
| R-15 | `EchoWindowTracker` 区分自身事件和用户介入，可靠 `PAUSED_BY_USER` | 第 5.3、11 节 | M4 | Echo 窗口测试；真机触控证据 |
| R-16 | 前台服务合规，WorkManager 只做可延迟任务 | 第 5.4 节 | M2、M5 | 清单检查；生命周期测试 |
| R-17 | `FLAG_SECURE` 和 WebView 节点缺失时接管或降级 | 第 5.4 节 | M4 | 探针矩阵；设备证据 |
| R-18 | `/doctor` 检测无障碍、通知监听、自启动、省电、后台弹出、Shizuku 和 RemoteInput | 第 5.4、11 节 | M1、M2 | 真机体检证据；设置跳转返回测试 |
| R-19 | 等待态强制释放前台和通知锁，依赖任务显式唤醒 | 第 6.1、11 节 | M5 | 锁状态测试；依赖唤醒测试 |
| R-20 | 任务状态机、崩溃恢复、`DISPATCHED_UNKNOWN` 不盲目重放 | 第 6.2、11 节 | M2、M5 | 状态迁移测试；重启恢复测试 |
| R-21 | 参数化 Skill 生命周期、`inputSchema`、`outputBindings`、`dryRunStopStep` | 第 7 节 | M6 | Skill 校验和试跑测试 |
| R-22 | 定位器优先级、单步自愈只生成候选、副作用重审批 | 第 7、11 节 | M6 | 自愈边界测试；试跑零提交证据 |
| R-23 | Room 表与唯一事实来源，迁移可升级 | 第 8 节 | M2 起 | 迁移测试；仓库事务测试 |
| R-24 | 脱敏 `/export` 诊断包，无验证码、正文、令牌和密钥 | 第 1、5.4、11 节 | M6 | 导出内容扫描测试 |
| R-25 | 真机能力矩阵，VirtualDisplay 未通过前冻结 | Phase 0 | M1 | 设备探针结果和证据 |
| R-26 | Android 15 和 HyperOS 专项能力明确验证或标注未验证 | Phase 0、11 节 | M1、M2 | 能力矩阵和交接记录 |

## 验证状态

阶段完成后，在对应阶段 `ACCEPTANCE.md` 记录每个相关 ID 的 PASS、FAIL、BLOCKED 或 UNVERIFIED。本表只维护映射，不替代真实验收。

## M7

主会话派单、商品 MCP、虚拟屏回退、记忆及技能见 [实现](phases/M7-assistant/IMPLEMENTATION.md) 与 [验收](phases/M7-assistant/ACCEPTANCE.md)。设备验收待完成。

## M8 至 M12

任务图、MCP、虚拟屏、记忆和 Skill 见 [实现](phases/M8-M12/IMPLEMENTATION.md) 与 [验收](phases/M8-M12/ACCEPTANCE.md)。

## M13

虚拟屏、MCP 读写、自动记忆、Skill 修复见 [实现](phases/M13-assistant/IMPLEMENTATION.md) 与 [真机验收](phases/M13-assistant/ACCEPTANCE.md)。

## M14

会话操作、主题、体检和短任务服务生命周期见 [实现](phases/M14-interface/IMPLEMENTATION.md) 和 [验收](phases/M14-interface/ACCEPTANCE.md)。

M14 键盘避让 e29294f 见 [真机回归](phases/M14-interface/ACCEPTANCE.md)。

## M15

短期上下文与重试见 [验收](phases/M15-context/ACCEPTANCE.md)。

## M16 浏览器
[验收](phases/M16-browser/ACCEPTANCE.md)

## M17 自动执行与过程卡

见 [实现](phases/M17-progress/IMPLEMENTATION.md) 与 [验收](phases/M17-progress/ACCEPTANCE.md)。

## M18 人工接管与网页 AUI

见 [需求](phases/M18-handoff/REQUIREMENTS.md)、[设计](phases/M18-handoff/DESIGN.md)、[实现](phases/M18-handoff/IMPLEMENTATION.md)、[验收](phases/M18-handoff/ACCEPTANCE.md) 与 [交接](phases/M18-handoff/HANDOFF.md)。

## M19 会话交互与技能复用

主界面、模型迁移和自动技能见 [实现](phases/M19-assistant/IMPLEMENTATION.md) 和 [真机与模拟器验收](phases/M19-assistant/ACCEPTANCE.md)。

## M20 导航

移除加号、任务树、小窗接管与设置管理见[实现](phases/M20-navigation/IMPLEMENTATION.md)及[验收](phases/M20-navigation/ACCEPTANCE.md)。

## M21 可靠性

计划解析、跨屏检查及模型服务见[实现](phases/M21-reliability/IMPLEMENTATION.md)和[验收](phases/M21-reliability/ACCEPTANCE.md)。

## M22 权限整合

见[实现](phases/M22-permissions/IMPLEMENTATION.md)与[验收](phases/M22-permissions/ACCEPTANCE.md)。

## M23 应用访问权限

见[实现](phases/M23-app-access/IMPLEMENTATION.md)和[验收](phases/M23-app-access/ACCEPTANCE.md)。

## M24 应用列表菜单

见[验收](phases/M24-access-menu/ACCEPTANCE.md)。

## M25 应用搜索与 dsh-Go 借鉴

见[验收](phases/M25-app-search/ACCEPTANCE-dsh-go-borrow.md)、[交接](phases/M25-app-search/HANDOFF.md)与[分析](research/dsh-go-analysis.md)。
