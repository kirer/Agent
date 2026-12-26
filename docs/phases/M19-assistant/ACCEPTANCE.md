# M19 验收 · 2026-12-26
- testDebugUnitTest 66 项通过，lintDebug 0 错误、24 警告、1 提示。assembleDebug 和 assembleRelease 通过。离线构建使用本机临时仓库配置。
- 小米 10 Android 12 已恢复 Agent 无障碍，保留其他服务和原加密凭据。最终 Debug 覆盖安装冷启动 2574 ms，设备 base.apk 和本地 APK SHA-256 均为 e1b9965bc8939933471025666582407cad0b801cb6e7b7d22b71dcac781af605。
- 真机通过指定模型问答与指令回填。最终版本生成四项野餐清单，点击第一项，复查 0/4 → 1/4。
- 中间构建对 example.com 与 www.w3.org 发起两项读取，虚拟屏 8、9 依次工作。前者成功，后者触发敏感或安全验证停止，模型未成功汇总，实际显示本地结果。最终版本改善窄表与等待时间，此双站任务未重复验证。
- Android 15 临时独立包使用合成数据验证 [深色首屏](evidence/home.png)、[浅色首屏](evidence/light.png)、[结果](evidence/result.png)、[步骤](evidence/trace.png)、[快捷菜单](evidence/menu.png)、[设置](evidence/newsettings.png) 和 [清单](evidence/checked.png)。重启后勾选进度保留 2/5。演示数据不进入交付 APK。
- 自动技能经过模板脱敏、参数替换、歧义、停用及风险拦截单测。未真机量化节省量，也未验收第三方 MCP 写入及其他厂商虚拟屏。
