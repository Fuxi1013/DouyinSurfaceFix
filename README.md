# DouyinSurfaceFix

一个 LSPosed（Xposed）模块，用于修复**抖音短视频（com.ss.android.ugc.aweme）车机/手表提取版**在部分 Android 11 设备上的两个问题：

1. **打开一直转圈**：应用网络初始化死锁，feed/设置请求永远发不出去；
2. **切后台回来黑屏 / 有声无画面**：视频 Surface 被应用提前 `release()`，回到前台后不再重建。

> 仅针对抖音生效（作用域 `com.ss.android.ugc.aweme`），不改 UI、不去广告、不上传任何数据。

### 3) 把「青少年」标签换成「同城」

车机版的顶部标签来自 `AwemeSettingsIncSDK.getTabDataList()`，每项是
`CarplayTabInfo(tabDef, tabTitle, isDefault)`。被服务端标记为未成年的账号，第一项是
`("teen", "青少年")`；成人账号是 `("nearby", "同城")`。标签页和 Fragment 都由这同一份列表生成。

模块 hook 了 `CarplayTabInfo.getTabDef()` / `getTabTitle()`：把 `tabDef == "teen"` 改写成
`"nearby"`、标题改成 `"同城"`。这样标签栏变成 **同城 / 关注 / 推荐**，并且第一页真的会加载
同城 feed（feed type 7，event `homepage_nearby`），不是只改个字。

### 4) 右侧操作栏下移 + 拉开间距

右侧点赞/评论/收藏/更多/头像这一列（`right_menu_ll`）原本贴着屏幕最顶端，方形表盘上很挤。
模块在每次 `bind` 后做三件事：

- 整列下移 24px，头像不再顶在最上面；
- 每个按钮比上一个再低 3px，形成间隔（`avatar_layout` / `digg_layout` /
  `comment_layout` / `collect_layout` / `interactive_layout`）；
- 底部的悬浮音乐按钮（`music_cover_container`）下移并缩到 0.8，避免和变高的操作栏重叠。

### 5) 设置页底部署名

在设置页（`CarplaySettingActivity`）滚动内容的最末尾追加一行灰色小字：

> 此版本修改者：芙席

实现方式：hook 该 Activity 的 `onResume`，找到最后一项 `si_car_play_user_protocal` 的父布局，
在其末尾 `addView` 一个 TextView（带 tag 防重复添加）。




## 问题与修复

### 1) 一直转圈（网络初始化死锁）

抖音启动时会走一条异步初始化链：

```
NetInitializer.initTTNetAndCookieManagerAsync()
        └── initCookieManager()  ->  WebView / CookieManager
                └── initTTNet()  ->  TTNetInit.setTTNetDepend(...)
```

`NetInitializer.waitingForNetInitialize()` 是 `synchronized` 的，内部 `task.f()` 等上面这条链的 Future。部分设备上 CookieManager/WebView 初始化会卡住、Future 永远不完成，于是：

- 该线程**持有着 `NetInitializer.class` 类锁**死等；
- 其它所有要联网的线程全部阻塞；
- `TTNetInit.sITTNetDepend` 永远是 null，请求报 `sITTNetDepend is null` / `ERR_TTNET_APP_TIMED_OUT`；
- UI 一直转圈。

模块做两件事：

- Hook `TTNetInit.getTTNetDepend()`：为空时主动反射调用 `NetInitializer.initTTNet(context)`，并（在非主线程上）最多等待 6 秒让它就绪；
- Hook `NetInitializer.waitingForNetInitialize()`：TTNet 就绪后直接跳过等待，**释放类锁**。

### 2) 切后台黑屏 / 有声无画面（Surface 泄漏）

`CarplaySurfaceView` 在 `surfaceDestroyed` 里会调用一个私有静态方法 `a(CarplaySurfaceView)`：

```java
if (v.a != null) { v.a.release(); v.a = null; }   // a 是 Surface 字段
```

但 `v.a` 是 `SurfaceHolder.getSurface()` 返回的 **SurfaceView 自己的 Surface**，应用侧 `release()` 之后框架层的 native handle 被关掉，回到前台 SurfaceView 不再重建，`VideoControlViewHolder` 的 Surface 字段为 null，播放器只能出声、画面全黑。

模块做三件事：

- Hook 上面那个静态方法：**清空应用缓存字段但跳过 `release()`**；
- Hook `VideoControlViewHolder.doOnReady(...)`：执行前若 Surface 为空/无效，就从该 ViewHolder 自己的 `CarplaySurfaceView` / `KeepSurfaceTextureView` 重新取一个有效 Surface 填回去；
- Hook `onPageResume` / `onFragmentResume` / `surfaceCreated`：延迟 400ms / 1100ms / 2200ms 重试补挂 Surface 并重新 dispatch 播放。

## 版本兼容

抖音各版本的字段名是混淆的（例如 9.9.90 的 Surface 字段叫 `d`，9.9.1504 叫 `k`），所以模块**按类型查找字段**：

| 目标 | 查找方式 |
|---|---|
| Surface | `android.view.Surface` 类型的字段 |
| SurfaceView | `CarplaySurfaceView` 类型的字段 |
| TextureView | `KeepSurfaceTextureView` 类型的字段 |
| doOnReady | 返回 void、参数为 `(boolean, 非boolean)` 的方法 |
| dispatch | 返回 void、参数为 `(boolean)` 或 `(boolean, boolean)` 的方法 |
| 顶部标签 | `CarplayTabInfo.getTabDef()` / `getTabTitle()`（把 teen 映射为 nearby） |

已实测：抖音 9.9.90（`carplay_xiaoai`）与 9.9.1504（小天才提取版），小天才 Z11 / Android 11 / armeabi-v7a，416×468。

日志 TAG：`AwemeFix`，正常加载会打印 `module loaded (v3)`。

## 构建

需要：

- JDK 17（设置 `JAVA_HOME`）
- Android SDK（设置 `ANDROID_HOME` 或 `ANDROID_SDK_ROOT`），含 build-tools（aapt2 / d8 / zipalign / apksigner）与任一 platform 的 `android.jar`

在仓库根目录执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
```

产物为 `DouyinSurfaceFix.apk`（使用脚本内生成的 debug keystore 签名）。

也可以直接用 Android Studio 新建一个 no-activity 工程，把 `src/`、`AndroidManifest.xml`、`res/`、`assets/` 放进对应目录后打包；模块不需要任何界面。

## 安装

```bash
adb install -r DouyinSurfaceFix.apk
# 启用并勾选抖音作用域
adb shell su -c '/data/adb/modules/riru_lsposed/lspd-cli activate com.fuxi.douyinsurfacefix --scope com.ss.android.ugc.aweme --force-stop'
```

没有 `lspd-cli` 的话，在 LSPosed 管理器里启用模块、勾选抖音、强制停止抖音后重开即可。

停用：

```bash
adb shell su -c '/data/adb/modules/riru_lsposed/lspd-cli disable com.fuxi.douyinsurfacefix'
```

## 说明

- 模块只 hook 抖音进程内的几个方法，不修改 APK、不联网、不采集数据。
- 抖音版本更新后类名/方法签名可能变化，届时需要按上面的“类型查找”思路适配。
- 本项目仅供学习交流，请勿用于商业用途；使用风险自负。

## License

MIT
