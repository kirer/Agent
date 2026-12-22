# 新电脑开发环境

本文给出不同操作系统复现构建的步骤。仓库提交 Gradle wrapper、版本目录和工具链约束，不提交机器路径和凭据。

## 依赖

- Git。
- JDK 17。`JAVA_HOME` 指向 JDK 17。
- Android SDK，包含 `platforms/android-36`、`build-tools/36.0.0` 和 `platform-tools`。
- `adb` 在 `PATH` 中，或位于 `$ANDROID_HOME/platform-tools`。
- 可选的 Android Studio，仅用于本地调试，不是命令行构建的必需项。

## 环境变量

Windows PowerShell 示例：

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-17...'
$env:ANDROID_HOME = 'C:\Users\<you>\AppData\Local\Android\Sdk'
$env:Path = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;$env:Path"
```

macOS 或 Linux 示例：

```sh
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"
```

如果 SDK 不在环境变量中，可以在本机创建 `local.properties` 并写入 `sdk.dir=...`。该文件已被忽略，不得提交。

## 获取代码

```sh
git clone <remote-url> agent
cd agent
git switch main
git pull --ff-only
```

远端尚未配置时，使用已有仓库的本地路径。

## 检查环境

```powershell
java -version
adb version
adb devices -l
.\gradlew.bat --version
```

macOS 或 Linux 使用 `./gradlew --version`。Gradle wrapper 会自动下载固定的 Gradle 版本。

## 运行默认检查

Windows:

```powershell
.\scripts\verify.ps1
```

macOS 或 Linux:

```sh
./scripts/verify.sh
```

脚本执行单元测试、lint 和 Debug APK 构建。构建产物位于 `app/build/outputs/apk/debug/app-debug.apk`。

如果本机需要 HTTP 代理访问 Gradle 分发或 Maven 仓库，在运行命令前设置 `GRADLE_OPTS` 或本机 Gradle 用户目录中的代理属性。代理地址属于本机配置，不提交到仓库。本次 Windows 验证使用了 `GRADLE_OPTS=-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890`，其他电脑按实际代理修改。

## 连接真机

1. 在设备上启用开发者选项和 USB 调试。
2. 用数据线连接电脑，并在设备上允许这台电脑调试。
3. 运行 `adb devices -l`，确认设备状态为 `device`。
4. 运行 [verification.md](verification.md) 的安装和启动步骤。

小米 MIUI 设备如果返回 `INSTALL_FAILED_USER_RESTRICTED: Install canceled by user`，先在开发者选项中打开 **USB安装**。执行 `adb install` 时手机可能弹出 **USB安装提示**，需要在倒计时内点击 **继续安装**。当前验证机已开启 USB安装，后续真机验证可继续使用；不需要时可在开发者选项中关闭。

当前项目验证设备为小米 12，型号 `2201123C`，Android 13，MIUI 14。其他设备需要重新记录系统版本和能力矩阵。

## 常见问题

- `JAVA_HOME` 指向旧 JDK 时，Gradle 会报版本不兼容。切换到 JDK 17。
- 找不到 Android SDK 时，检查 `ANDROID_HOME` 或本机 `local.properties`。不要把本机路径写入版本库。
- 设备显示 `unauthorized` 时，在设备上重新确认 USB 调试授权。
- 构建下载依赖失败时，先检查网络和代理配置，再重试。不要把本机 Gradle 缓存路径提交到仓库。
