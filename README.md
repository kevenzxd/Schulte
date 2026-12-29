# Schulte

Android 原生舒尔特方格游戏，使用 Kotlin 和 Jetpack Compose。可用于训练视觉搜索和调试游戏模型。

## 开始游戏

选择 3×3 至 6×6 的棋盘、数字、英文或中文数字，以及黑白或随机彩色显示。按顺序点击，英文在 Z 后继续 AA 至 AJ。点击「提示」会让目标格出现明暗交替的灰色涂层，点中后自动消失。

## 构建和运行

用 Android Studio 打开仓库根目录。需要 Android SDK Platform 35、JDK 17 或 21 和 Android 8.0 以上设备。命令行构建使用仓库自带的 Gradle Wrapper。

```sh
./gradlew assembleDebug
./gradlew installDebug
```

默认使用 src/standalone 下的离线演示实现。通关点「下一关」可预览模拟插屏，同一进程间隔 60 秒。离线版不下载配置、不上传事件。提示记录保存在应用私有文件 files/hint_usage.jsonl，含关号、棋盘、字符、显示方式、目标字符和使用时间等。调试包可以这样查看记录。

```sh
adb shell run-as com.oxsdk.schulte cat files/hint_usage.jsonl
```

## 可选的 SDK 联调

如本地已有兼容的 OxSDK Java 源码，可通过 Gradle 参数替换演示实现。源码根目录需包含 com/oxsdk/local/OxSDK.java。请将本机路径保留在命令行或用户级 Gradle 配置中。

```sh
./gradlew assembleDebug -PoxSdkSourceDir=../OxSDK-Android/src/main/java
adb reverse tcp:8766 tcp:8766
```

联调模式默认连接本地 8766 端口，支持 -PoxMode=private 或 -PoxMode=functions 和 -PoxServer 指定其他服务地址。独立游戏与原生 SDK 样例共用 com.oxsdk.schulte 包名。
