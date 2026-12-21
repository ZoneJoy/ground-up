# Ground Up

> 从地面开始，一步一步往上。

一枚记录高中每次考试成绩的 Android App（外加同一个单文件网页版）。离线可用，数据全部留在本机。

名字来自“从籍籍无名开始，一步一步积累成绩，一步一步往上攀，直到顶峰”的想法——也是对蛋堡那首《Start It Underground》的致敬。

## 下载

- **APK**：[Releases 最新版](https://github.com/ZoneJoy/ground-up/releases/latest)（Android 7.0+）
- **网页版**：https://zonejoy.github.io/ground-up/

## 截图

<p align="center">
  <img src="screenshots/01-home.png" width="220" alt="总览">
  <img src="screenshots/04-analysis.png" width="220" alt="分析">
  <img src="screenshots/20-radar.png" width="220" alt="学科均衡度">
</p>
<p align="center">
  <img src="screenshots/12-summary-editor.png" width="220" alt="考试总结">
  <img src="screenshots/26-splash-groundup.png" width="220" alt="开屏">
</p>

截图里的成绩是演示数据。

## 功能

- **按年级记成绩**：高一自动九科、高二高三按选科；每场记录可单独选年级，支持补录以前的考试
- **总分口径可选**：全部科目计入，或“只算高考 6 科”（政史地照常填、只记录不计数）
- **总览**：目标进度、各科对照目标、排名及变化、近 5 次总分趋势
- **分析**：总分 / 得分率趋势、单科趋势、**学科均衡度雷达图**（这次各科得分率 vs 自己最近几场的平均水平，不和学校比）、优先加强 / 保持优势 / 学习建议
- **每场考试的总结**：记录卡片和详情页都有入口；支持文字、图片（自动压到 1600px 内，多选）和文档（PDF / Word / 文本等，单个 ≤ 15MB）；图片可全屏看，文档可保存到「下载/DSH-Go」
- **备份**：导出 / 导入 JSON，图片和文档一起打包带走
- **外观**：深色 / 浅色 / 跟随系统；开屏动画、抽屉动画、轻量过渡动效；Android 13 主题图标
- **操作**：系统返回键逐层后退（关弹层 → 回总览 → 退出）

## 项目结构

```
docs/index.html                单文件网页版（也是 APK 里加载的页面）
android/
  src/com/dsh/grades/         MainActivity.java：WebView 外壳 + 原生桥
  AndroidManifest.xml
  res/                        图标（自适应 / 单色主题图标 / 各密度 PNG）、主题色
  build.sh                    不依赖 Gradle 的打包脚本（aapt + d8 + apksigner）
icons/                        图标设计源文件、生成脚本和预览图
screenshots/                  截图
```

技术上是「一个 HTML 单页 + 一层很薄的 Android WebView 外壳」：页面放在 `assets/www/index.html`（构建时从 `docs/index.html` 复制），通过虚拟源 `https://app.local` 提供给 WebView，所以 localStorage / IndexedDB / 文件行为都和浏览器一致。

## 构建

需要 JDK 17+、`aapt`（aapt v1）、`zipalign`、`apksigner`，以及 Android SDK 的 `android-34` 平台 jar 和 build-tools 里的 `lib/d8.jar`。签名用自己的 keystore，**不要提交到仓库**。

```bash
cd android
ANDROID_JAR=/path/to/android-34/android.jar \
D8_JAR=/path/to/build-tools/lib/d8.jar \
KEYSTORE=/path/to/your.keystore KEY_ALIAS=youralias \
KS_PASS=... KEY_PASS=... \
bash build.sh
# 产物：android/build/ground-up.apk
```

`VERSION_CODE` / `VERSION_NAME` 可用环境变量覆盖，默认与仓库内页面版本一致。

## 数据与隐私

- 成绩、总结、附件只保存在设备本地（`localStorage` + `IndexedDB`），没有联网上传
- 导出的备份是本地 JSON 文件，附件以 base64 内嵌
- 本仓库不含任何真实成绩、姓名或设备信息；截图中的数据为虚构演示数据

## 致谢与许可

- 开屏使用的 DeepSeek Harness 标识归其所有；ZoneJoy 标识为本项目出品方标识
- 项目代码以 [MIT](LICENSE) 许可发布
