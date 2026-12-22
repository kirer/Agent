# M18 交接

- 分支：`feat/m18-handoff`；当前实现已提交，提交号以 `git log` 为准。
- 已验证：63 项单测、lintDebug、assembleDebug 通过，见 [验收](ACCEPTANCE.md) 与 [实现](IMPLEMENTATION.md)。
- 未验证：本次 APK 未装到已连接的小米 10；手动接管、定向输入、网页读取、分页及结果组件均需真机验收。
- 阻塞：无代码阻塞；设备验收未执行，阶段保持 `partial`。
- 下一步：安装本次 Debug APK，依次验证手动接管后暂停、触摸送达、交还后重读、公开网页提取及结构化结果显示。
- 复现：`JAVA_HOME=$(/usr/libexec/java_home -v 17) sh gradlew testDebugUnitTest lintDebug assembleDebug --console=plain`。
