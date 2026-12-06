# 短信同步 · 局域网短信转发

有 SIM 卡的手机收短信，自动转发给同一局域网里没卡的手机；接收端像真收到短信一样入库、弹通知，还开一个 HTTP 接口给 AI 直接取验证码。

全程局域网点对点传输，不经过任何服务器；两台设备靠 UDP 广播互相发现，点一下就自动连上，不用手填 IP。

- 版本：**v1.2.0**
- 平台：Android 6.0+（minSdk 23）
- 包名：`com.yd.smssync.sender` / `com.yd.smssync.receiver`

---

## 下载

| 端 | GitHub | CNB |
|---|---|---|
| 发送端（装在有卡手机） | [smssync-sender.apk](https://github.com/nyzhaodan/sms-sync/raw/main/dist/smssync-sender.apk) | [smssync-sender.apk](https://cnb.cool/huoxingciwei/sms-sync/-/raw/main/dist/smssync-sender.apk) |
| 接收端（装在无卡手机） | [smssync-receiver.apk](https://github.com/nyzhaodan/sms-sync/raw/main/dist/smssync-receiver.apk) | [smssync-receiver.apk](https://cnb.cool/huoxingciwei/sms-sync/-/raw/main/dist/smssync-receiver.apk) |

两端都要装，缺一不可。国内网络建议走 CNB 镜像。

---

## 三步用起来

1. 两台手机连同一个 WiFi。
2. 打开两端 App，在发送端点「**扫描局域网**」，列表里出现接收端后点「连接」。
3. 接收端点「**启动服务**」，并按提示把自己设为默认短信应用（这样短信才会进系统会话并弹通知）。

搞定后，AI 侧取码接口：

```
http://接收端IP:8765/api/latest          # 最近一条验证码
http://接收端IP:8765/api/latest?within=600&kw=银行
http://接收端IP:8765/api/list?limit=20
http://接收端IP:8765/api/health
```

---

## 更新日志

### v1.2.0
- 验证码识别大幅放宽：支持字母数字混合码、带分隔符的码（如 `123-456`）、最长 12 位数字码
- 关键词扩充到 20 多个（动态口令、提取码、passcode、token 等），无关键词时按上下文兜底
- 发送端默认不再按验证码过滤，全部短信都转发，避免漏码
- 新增「关于」页：版本、发布页、下载页
- 修复界面打开自动滚到底部、顶部「关于」点不到的问题

### v1.1.0
- 全新界面：卡片、圆角、状态色点、大按钮
- 局域网自动发现，点一下即连，不用手填 IP
- 发送端改用监听系统短信库，绕开部分 ROM 拦广播的问题

### v1.0.0
- 首个可用版本：短信转发、默认短信应用接管、HTTP 取码接口

---

## 两个已知限制

1. **ROM 拦广播**：部分国产 ROM（小米 MIUI 等）会拦第三方应用的短信广播。发送端已改为直接监听系统短信库，一般能绕过；若仍收不到，把 App 的电池策略设为「无限制」并允许自启动。
2. **熄屏断网**：华为等机型熄屏后会断 WiFi 射频，接收端会暂时从局域网消失。请让接收端**长期插着充电器并保持屏幕常亮**（App 内已设置插电常亮）。

---

## 自己编译

不用 Gradle，纯 `aapt2 + javac + d8 + zipalign + apksigner` 手工打包，零第三方依赖（HTTP 服务端用 ServerSocket 手写）。

```powershell
# 需要 JDK 17 与 Android SDK build-tools 35，路径在 build.ps1 顶部改
.\build.ps1              # 两个都编
.\build.ps1 -App sender  # 只编发送端
```

产物在 `dist/`。签名密钥不入库，首次构建会在 `keystore/sms.jks` 自动生成。

## 目录

```
app-src/common/     两端共用：加密、JSON、验证码提取、网络、UDP 发现
app-src/sender/     发送端：短信库监听、转发队列
app-src/receiver/   接收端：HTTP 服务、默认短信应用、入库与通知
build.ps1           手工构建脚本
tools/              ADB 小工具（读界面、取码）
dist/               已签名的 APK
```