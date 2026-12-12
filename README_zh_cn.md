# 我的世界资源包反混淆工具

<p align="center">
  <img src="icon.svg" width="128" height="128" alt="mcpack-deobfuscator 图标">
</p>

<p align="center">
  <a href="README.md"><img src="https://raw.githubusercontent.com/848488489-ff/svg-assets/main/lang/english.svg" alt="English"></a>
  <a href="README_zh_cn.md"><img src="https://raw.githubusercontent.com/848488489-ff/svg-assets/main/lang/chinese.svg" alt="简体中文"></a>
</p>

<p align="center">
  <img src="https://raw.githubusercontent.com/848488489-ff/svg-assets/main/meta/version.svg" alt="版本 v1.3.0">
  <img src="https://raw.githubusercontent.com/848488489-ff/svg-assets/main/licenses/unlicense.svg" alt="许可证 Unlicense">
  <img src="https://raw.githubusercontent.com/848488489-ff/svg-assets/main/meta/jdk-8.svg" alt="Java JDK 8+">
  <img src="https://raw.githubusercontent.com/848488489-ff/svg-assets/main/meta/gui-cli.svg" alt="平台 GUI + CLI">
</p>

我的世界资源包反混淆工具（mcpack-deobfuscator）是一个 **Java** 命令行与
图形界面工具，用于**反混淆**被 **PackSquash 及类似原理混淆器**混淆或保护的
**Minecraft 资源包**——同时支持**基岩版**（`.mcpack`）与 **Java 版**
（`.zip` 资源包）。这类资源包无法被严格校验的解压软件
（7-Zip、WinRAR、Windows 资源管理器、Python 的 `zipfile`）打开，即使游戏
本身能正常读取。本工具能检测混淆、重建干净压缩包、并还原被混淆的文件
内容，让提取出的文件真正能打开。

它还提供完整性**检查**功能，以及可调参数的**混淆**模式（反混淆的逆操作），
用于主动制造这类资源包。

<p align="center">
  <img src="https://raw.githubusercontent.com/848488489-ff/svg-assets/main/meta/bedrock.svg" alt="基岩版 .mcpack">
  <img src="https://raw.githubusercontent.com/848488489-ff/svg-assets/main/meta/java-edition.svg" alt="Java 版 .zip">
</p>

## 支持的混淆器

本工具针对「定向破坏」这一类混淆器，支持（包括但不限于）：

- **PackSquash**——完整支持：既包括容器级损坏，也包括包内 PNG / Ogg / JSON
  文件的内容级混淆。

  <img src="packsquash-rejected.svg" width="300" height="75" alt="PackSquash 已被反混淆">
  <br>
  <img src="packsquash-rejected2.svg" width="600" height="60" alt="PackSquash 保护已被拒绝">

- **类似原理的混淆器**——任何以同类方式保护资源包的工具：本地头与中央
  目录元数据不一致（文件名被改写、大小/CRC-32 被修改）、伪目录条目、伪造
  EOCD 签名、CRC 扰动，以及 PNG / Ogg / JSON 内容混淆。同一套检测与反混淆
  逻辑同样适用。

因为检测是**基于特征而非工具名**，任何这些混淆器保护的资源包都会被自动
识别，无论是由哪个工具产生的。

## 为什么这类资源包打不开

被保护/混淆的资源包其实并没有真正加密，而是被"定向破坏"：**中央目录
（central directory）** 与 **本地文件头（local file header）** 的元数据互相
矛盾。常见的破坏方式包括：

- 本地文件头里的文件名被改写（转成大写，甚至替换成别的名字），与中央目录
  不一致。
- 压缩 / 解压大小、CRC-32 校验值被修改。
- 真实文件被标记为目录（伪目录条目）。
- 在文件偏移 0 处伪造 EOCD 结束签名。

严格校验的解压软件 —— 7-Zip、WinRAR、Windows 资源管理器、Python 的
`zipfile` —— 会比较两份元数据，发现不一致后拒绝解压（报"文件名字不一致"、
"CRC-32 校验失败"等）。而 JVM 的 `java.util.zip.ZipFile` 不做这种一致性
校验：它通过中央目录定位条目，直接读取原始字节，所以资源包在 Minecraft
里依然能正常工作。

某些混淆器还会进一步破坏**文件内容本身**，让严格校验的解压软件在解压出
数据后仍然报错：

- **PNG 混淆**：把一个随机的密钥异或进每个数据块的 CRC-32，以及 IDAT 的
  zlib 流末尾的 Adler-32。数据块本身未变，因此无需知道密钥即可还原：
  解压 IDAT 流、重算 Adler-32、重算每个数据块的 CRC-32。
- **Ogg 混淆**：首页流的序列号被改写（+1）、每个 granule 位置被映射为
  `i64::MIN + granule`、Vorbis 识别头的码率字段被强制置 -1。反混淆会还原
  序列号、反映射 granule，并重算 Ogg 页的 CRC-32。
- **JSON 压缩**：空白被删除。反混淆会重新格式化（Prettify）文件，使其可读、
  可编辑。

<p align="center">
  <img src="content-restore-zh.svg" width="640" alt="内容级还原：PNG、Ogg、JSON 被还原">
</p>

## 功能

<p align="center">
  <img src="https://raw.githubusercontent.com/848488489-ff/svg-assets/main/status/check-integrity.svg" alt="检查 完整性">
  <img src="https://raw.githubusercontent.com/848488489-ff/svg-assets/main/status/deobfuscate-packsquash.svg" alt="反混淆 PackSquash">
  <img src="https://raw.githubusercontent.com/848488489-ff/svg-assets/main/status/obfuscate-tunable.svg" alt="混淆 可调参数">
</p>

- **检查**：全面检测——条目数、本地头与中央目录元数据差异（文件名、大小、
  CRC）、伪目录条目、伪造 EOCD 签名、数据 CRC-32 校验、无法读取的条目——
  并给出 完好 / 疑似混淆保护 / 已损坏 的结论。它还会扫描资源包内的
  PNG / Ogg / JSON 文件，检测 PackSquash 内容混淆特征，并给出专门的
  **PACKSQUASH** 结论：PNG 数据块 CRC-32 损坏、Ogg 头部序列号被改写 /
  granule 被映射 / 码率被置 -1，以及混淆特有的 CRC 指纹（本地头与中央目录
  的 CRC 字段互相一致，但都与真实数据不符——因为同一个密钥被异或进了两个
  字段）。
- **反混淆**：重建干净压缩包。用 `ZipFile`（随机读取）读出数据，
  再通过 `ZipOutputStream` 重新写出，让它重新生成一套完全一致的元数据。
  输出的压缩包任何解压软件都能打开。它还会对包内的 `.png`、`.ogg`/`.oga`、
  `.json`/`.mcmeta`/`.jsonc` 与 `.nbt` 条目按上述方式还原 / 校验，使提取
  出的文件能正常打开。
- **混淆**：反混淆的逆操作。可调参数：改名方式（none / upper / digit /
  random）、影响条目比例、伪装目录、白名单（不触碰的条目）、伪 EOCD 前缀、
  中央目录大小扰动、CRC-32 扰动、随机种子，以及**内容混淆**——对包内的
  PNG / Ogg / JSON 文件内容施加混淆（PNG 块 CRC-32 与 IDAT Adler-32 异或
  一个密钥、Ogg 序列号 / granule / 码率字段被改写、JSON 被压缩成单行）。
  内容混淆可**按类型单独开启**：PNG / Ogg / JSON 分别选择，例如只混淆 Ogg
  （`--content-ogg`），让图片仍正常而声音损坏。会去除 data descriptor，
  让本地头携带真实大小——这正是让严格解压软件拒绝、而 JVM（信任中央
  目录）仍能读取的关键。

<p align="center">
  <img src="workflow-deobfuscate-zh.svg" width="760" alt="反混淆工作流程：被混淆资源包、检查、反混淆、干净资源包">
</p>

## 使用方法

图形界面（三个标签页：检查 / 反混淆 / 混淆；把 ZIP 拖进标签页，或点击
选择）：

    java -jar mcpack-deobfuscator.jar

命令行：

    java -jar mcpack-deobfuscator.jar --check <输入.zip>
    java -jar mcpack-deobfuscator.jar --deobfuscate <输入.zip> <输出.zip>
    java -jar mcpack-deobfuscator.jar --obfuscate <输入.zip> <输出.zip>
        [--name <none|upper|digit|random>] [--percent <0-100>]
        [--fake-dir <0-100>] [--eocd] [--crc] [--no-sizes]
        [--content|--content-png|--content-ogg|--content-json]
        [--seed <n>] [--whitelist <a,b,c>]

`--seed` 接受十进制或 `0x` 前缀十六进制，覆盖完整的 64 位无符号范围
（0 .. 18446744073709551615），以对应位模式存储。相同种子与相同参数
的混淆运行会得到相同的破坏方案。

### 白名单（不触碰的条目）

白名单里列出的条目在混淆时**完全跳过**：不改名、不扰动大小、不伪装目录、
不混淆内容。

- **格式**：每个条目是压缩包内的**完整条目名**或**路径前缀**。GUI 用
  列表（输入框 + 添加/删除按钮）逐条加入；命令行用逗号分隔，
  `--whitelist <a,b,c>`。
- **匹配规则**：精确匹配条目名，或作为路径前缀匹配其下所有条目。
  例如 `assets/minecraft/textures/item/diamond_sword.png` 保护这一个文件
  （连同它的 `.mcmeta`），`assets/minecraft/textures` 保护整个目录。
- **缺失校验**：白名单条目如果在压缩包中**不存在**（既无精确匹配也无
  前缀匹配），混淆会**报错并中止**，列出缺失条目——避免你以为某文件已
  被保护、实际却因拼写错误而没保护。
- **示例**（保护一张图片，其余全部混淆 PNG）：

    java -jar mcpack-deobfuscator.jar --obfuscate pack.zip out.zip \
        --content-png --whitelist assets/minecraft/textures/item/diamond_sword.png

界面语言与命令行输出遵循同一套语言模式：GUI 有语言选择器（自动 / 英文 / 中文），CLI 用 `--lang <chinese|english>`；两者共用同一套本地化文本。

### 检测与反混淆混淆的包

被 PackSquash 混淆的资源包会被自动识别，并给出专门的 `check.packsquash`
结论以及分项统计：

    $ java -jar mcpack-deobfuscator.jar --check "pack.zip"
    verdict: check.packsquash
    entries=909 nameMismatch=908 sizeMismatch=908 crcFieldMismatch=0 fakeDirs=2 forgedEocd=true badCrc=906 unreadable=0 jvmReadable=true
    obfuscated=true png=675 ogg=6 json=124 crcFingerprint=906
      675 个 PNG 的块 CRC-32 损坏（如 assets/minecraft/textures/block/stone.png）
      6 个 OGG 头部被混淆
      906 个条目符合 PackSquash CRC 指纹（本地头与中央目录 CRC 一致但与数据不符）
      124 个 JSON 疑似被压缩（minify）

反混淆时既重建 ZIP 容器，也还原被混淆的文件内容，使提取出的文件真正可用：

    $ java -jar mcpack-deobfuscator.jar --deobfuscate "pack.zip" out.zip
    ok=909 skipped=0 fakeDirs=2 bytes=6272438
    content: pngFixed=676 oggFixed=6 jsonPrettified=125 nbtChecked=0 nbtBad=0

反混淆后再次检查会得到 `check.ok`，所有混淆计数归零。

## 可选「检查配置文件」（绝不强制必须用）

`--check` **可以完全不用任何配置**（全部检查开启）。可选传 `--config <file>`；简单的 **UTF-8 `key=value` `.properties`** 文件（无需 JSON schema、无必填 key、支持 `#`/`!` 注释、空行忽略）可单独覆盖各项检查。**不强制必须用配置文件**——纯 CLI 照常可用。

    java -jar mcpack-deobfuscator.jar --check pack.mcpack
    java -jar mcpack-deobfuscator.jar --check pack.mcpack --config check.properties

`check.properties`（所有 key 可选，默认 `true`；`check.strict` 默认 `false`）：

    check.metadata=true      # 本地头/中央目录 名/大小/CRC 字段差异
    check.crc=true           # 数据 CRC-32 校验
    check.fake-dirs=true     # 真实文件伪装目录
    check.forged-eocd=true   # 偏移 0 处伪造 EOCD 签名
    check.packsquash=true    # PackSquash 内容混淆检测
    check.png=true           # PNG 内容混淆扫描
    check.ogg=true           # Ogg 内容混淆扫描
    check.json=true          # JSON 压缩扫描
    check.strict=false       # 任一发现 => 已损坏结论

### 检查配置文件本身

校验配置文件（不检查压缩包）。拒绝：文件不存在、UTF-8 BOM、非法 UTF-8、U+FFFD、`key=value` 格式违规、重复 key、**未知 key**、非法布尔；成功时打印生效设置：

    java -jar mcpack-deobfuscator.jar --check-config check.properties

这是**新增的可检查配置**；不会强迫你用它。（参考 `java-deobfuscator` 的可选 transformer，但**更简单，且不是强制 `--config`**。）

## 构建

需要 JDK 8 或更高版本。

- Windows：`gradlew.bat build`
- Linux / macOS：`./gradlew build`

产物：`build/libs/mcpack-deobfuscator.jar`。已含 Gradle wrapper，无需单独安装 Gradle。

## 许可证

[Unlicense](LICENSE) —— 本软件已贡献至公有领域。
