# INS 1.0.1

面向 Android 17 的全局悬浮球，包名为 `com.enoogo.imnotstudying`。支持 Android 14 及以上。可直接[下载签名 APK](https://github.com/Enoogo/im-not-studying/releases/download/v1.0.1/INS-1.0.1.apk) 覆盖安装 1.0.0。

## 使用

1. 在 INS 打开悬浮球开关，进入系统设置，选择 INS，允许“显示在其他应用上层”，然后返回 INS。
2. 默认点击悬浮球返回桌面。点击“返回桌面”按钮可以搜索并选择可启动的应用。选中后，点击悬浮球直接打开它。
3. 在“按钮行为”中选择“拍照”，允许在使用应用时访问相机，然后选择前摄或后摄及画质。点一次球拍一张，照片在 `Pictures/INS`。拍摄时请等系统相机指示灯熄灭后再拍下一张。
4. 直接拖动悬浮球，或打开“调节位置”移动水平和垂直滑块。找不到球时可重置位置。拖动直径滑块即时调整窗口，也可以点击右侧的像素数输入 1–1000。球太大挡住设置时，先把球拖开。
5. 颜色支持系统主题、Material 预设和六位 HEX。语言可选跟随系统、English 或中文。

## 本次修复

- 悬浮窗和设置使用同一进程。显示中的窗口立即应用尺寸、颜色、不透明度和行为。圆形触摸区域随尺寸重算。
- 仅在手势开始时判断是否点中圆形，快速拖动也能跟随。松手保存相对位置，屏幕旋转时重新定位。
- 在可见设置页取得授权并启用相机前台服务类型。只有点击拍照时才打开相机。通过 Camera2 完成对焦和测光，无预览窗口。接收到图像后直接把 JPEG 数据写入 MediaStore，写完才发布，失败时提示原因。
- 最高、高、标准分别选用该相机公开的前三档原生 JPEG 输出尺寸（不足三档时使用最小可用档）。不二次编码，也不调用 Pixel Camera。实际可用分辨率取决于设备。
- 待机时不运行相机线程，不轮询前台应用，不持有唤醒锁。系统限制覆盖的窗口可能隐藏悬浮球。INS 不要求网络权限。

## 构建

使用 JDK 17 和 Android SDK 37，在本目录执行 `gradlew.bat :app:assembleDebug`。发布构建使用 `gradlew.bat :app:assembleRelease :app:lintRelease`。如需签名，请设置环境变量 `INS_KEYSTORE` 和 `INS_KEY_PASSWORD`，密钥别名为 `ins`。未指定 `INS_BUILD_DIR` 时，产物在 `app/build/outputs/apk/`。

Material Symbols 来自 Google，采用 [Apache License 2.0](LICENSE-Material-Symbols.txt)。
