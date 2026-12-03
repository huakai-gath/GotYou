# GotYou

Android 端 GitHub 仓库聚合与排名器：按主题检索 GitHub 上的 AI / 安全相关仓库，抓取并分档排名，本地保存 star 历史，支持令牌池轮换与 MCP 中转，全程免费额度。

## 它做什么

围绕一组可配置的主题（见 [`assets/config.json`](assets/config.json)）持续检索 GitHub 仓库，默认覆盖：

- 破甲 / 无审查 LLM（jailbreak / uncensored / abliteration …）
- 提示词 / 越狱库（prompt-engineering / prompt-injection / system prompt leak …）
- Skill / Agent 技能（claude-skills / agent-skills …）
- MCP（mcp-server / mcp-client …）
- CLI 编码代理（opencode / codex cli / gemini cli …）
- 反代 / 网关（llm-gateway / reverse-proxy / one-api …）
- 爬虫 / 抓取（crawler / scraper / playwright …）
- 逆向 / 破解（reverse-engineering / frida / ghidra / crackme …）

每个主题可自行增删关键词。检索结果按 star 分档（100..800 / 800..3000 / 3000..10000 / >10000）排名，二档精筛会拉取 README 全文判断相关性，star 快照写入本地 SQLite，可回看单仓库的 star 趋势。

## 特性

- 主题分组检索，关键词与分组都在 `config.json` 里可配
- star 分档排名 + 二档 README 相关性精筛
- 令牌池轮换：多账号细粒度令牌，按 `X-RateLimit-Reset` 单独冷却、自动换号
- README 走 `raw.githubusercontent.com` 通道，实测不耗 Search/Core 额度
- 可选 MCP over HTTP 客户端，把请求转给自建中转 / 内网网关
- 后台定时抓取（前台服务 + 通知），本地 SQLite 存 star 历史
- 纯 Android Java 手写 UI，无第三方依赖；命令行 aapt/d8/zipalign/apksigner 构建

## 技术栈

- 纯 Java（Android SDK），不依赖 Gradle 或任何第三方库
- 数据层：SQLite（`assets/seed.db` 为内置种子数据）
- UI：自定义 View（玻璃拟态卡片、流式背景、右滑返回等）
- 构建：`javac` + D8 + `aapt` + `zipalign` + `apksigner`

## 目录结构

```
src/com/princess/ghfetch/      主逻辑与界面
src/com/princess/ghfetch/ui/   自定义 UI 组件
assets/config.json             主题分组与关键词
assets/seed.db                 内置种子数据（仓库 + star 快照）
res/                           字符串与网络安全配置
AndroidManifest.xml
build.sh                       命令行构建脚本
```

## 构建

依赖：JDK 8+、Android SDK 的 `android.jar`（API 34）、`aapt` / `zipalign` / `apksigner`、R8 的 `r8.jar`。

`build.sh` 顶部把 `SDK_JAR` / `R8_JAR` / `KS` 三个路径改成你自己的构建环境，签名密码通过环境变量传入：

```sh
export KS_PASS=你的密钥库密码
export KEY_ALIAS=你的密钥别名      # 默认 ghrank
./build.sh
```

密钥库文件不入库；`.gitignore` 已排除 `*.keystore` / `*.jks` / `signing.env`。

## 使用

1. 构建并安装 APK（或直接打开内置数据浏览）。
2. 首次打开即可用内置种子数据浏览；点「抓取」会从 GitHub Search API 拉最新仓库。
3. 想提高额度：设置 → 令牌池，添加多个 GitHub 细粒度令牌（Public repositories read-only，Metadata 只读），App 会自动轮换。

## 免责声明

本项目仅用于安全研究、信息聚合与个人学习。检索的仓库话题含越狱、逆向等方向，相关技术请仅在获得授权的环境与合规用途下使用；使用者对自身行为负责。

## License

[MIT](LICENSE)
