# M18 验收

## 已通过

- JVM 单元测试 63 项通过，包含接管互斥、输入与交还顺序、关闭防复活、公开网址限制、敏感表单过滤及结构化组件校验。
- `lintDebug` 通过，0 error。
- `assembleDebug` 通过，APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。
- 手动审查新增文件，未发现真实密钥、令牌或机器绝对路径。

## 未验证

- 小米 10 已连接，但本次未安装 APK，未执行手动接管、定向点击、滑动、交还或网页跨站读取。
- 多页面分页、首次浏览器隐私设置、验证码及真实站点动态正文尚未做设备回归。
- 未验证第三方站点覆盖范围、模型总结事实准确性及结构化组件在真机上的布局。
- M18 状态为 `partial`，不能视为阶段完成。

## 复现

```sh
JAVA_HOME=$(/usr/libexec/java_home -v 17) sh gradlew testDebugUnitTest lintDebug assembleDebug --console=plain
```

若默认 Maven 仓库受网络影响，可在仓库外创建 init 脚本配置本机可用镜像；不要把代理或镜像凭据写入项目。
