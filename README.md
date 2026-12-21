# MITE Patcher

将 Minecraft Java 版 **1.6.4 原版客户端**与 **MITE R196 安装包**合成为一个新 JAR。工具只需要 Java 17 或更高版本，运行时没有第三方依赖。工具 JAR 不含游戏、补丁类或资源包。

## Gradle 插件

插件 ID 为 `dev.mite.patcher`，版本为 `1.1.0`。子项目 `mite-patcher-gradle` 提供 Gradle 任务，根项目保留可独立运行的 CLI。使用已发布的版本时，Gradle 会从社区 Maven 下载插件和核心库。

在使用插件的项目中，把社区仓库加入 `settings.gradle` 开头的 `pluginManagement`。如果已有该配置，请合并仓库声明。

```groovy
pluginManagement {
    repositories {
        maven {
            url = 'https://maven.limingzxc.top/repository/maven-releases/'
            content {
                includeGroup 'dev.mite.patcher'
                includeGroup 'dev.mite'
            }
        }
        gradlePluginPortal()
    }
}
```

在该项目的 `build.gradle` 中声明插件。以下示例从社区仓库解析 R196 安装包。

```groovy
plugins {
    id 'dev.mite.patcher' version '1.1.0'
}

repositories {
    exclusiveContent {
        forRepository {
            maven {
                url = 'https://maven.limingzxc.top/repository/maven-releases/'
                metadataSources { artifact() }
            }
        }
        filter { includeModule 'org.moddedmite', 'mite-installer' }
    }
}

dependencies {
    miteInstaller 'org.moddedmite:mite-installer:1.6.4-R196@zip'
}

mitePatcher {
    // patchSource = file('/path/to/MITE 1.6.4 R196.zip')
    // vanillaJar = file('/path/to/1.6.4.jar')
    // download = true
    // outputJar = layout.buildDirectory.file('game/r196.jar')
}
```

- `./gradlew patchMite` 生成 `build/mite-patcher/1.6.4-MITE.jar`。输入和输出未变时 Gradle 跳过重复合成。
- `./gradlew verifyMite` 自动依赖 `patchMite`，每次执行都检查合成后的文件集合和完整内容。
- 使用 `tasks.named('patchMite').flatMap { it.outputJar }` 将任务输出传给下游任务的输入，Gradle 会自动建立依赖关系。

`miteInstaller` 只解析一个 ZIP，不引入传递依赖。插件先核对 Maven 安装包的大小和 SHA-256，再读取并校验补丁类。它不会执行安装脚本。在新环境中可使用 `./gradlew -PmiteAutoDownload=true verifyMite`，由插件从 Mojang 下载原版客户端并校验合成结果。

仓库维护者确认分发授权后，可将原始 `MITE 1.6.4 R196.zip` 按上述坐标托管，扩展名为 `zip`，classifier 留空。原包大小为 9,562,880 字节，重新压缩会改变校验值。

需要使用已有安装包时，可直接运行 `./gradlew verifyMite -PmitePatchDir="/path/to/MITE 1.6.4 R196.zip"`。显式指定 `patchSource` 或 `patchedJar` 会跳过 Maven 安装包解析。使用本地目录或 ZIP 时只校验补丁类的路径与内容。扩展中显式赋予的值优先。

| 扩展项 | 命令行或环境变量 | 用途 |
| --- | --- | --- |
| `patchSource` | `-PmitePatchDir` 或 `MITE_PATCH_DIR` | R196 目录或 ZIP |
| `patchedJar` | `-PmitePatchedJar` | 校验并导入已有的原始合成 JAR，与补丁目录互斥 |
| `vanillaJar` | `-PvanillaJar` | 显式指定原版客户端，默认查找启动器缓存 |
| `download` | `-PmiteAutoDownload=true` | 只从 Mojang 获取原版，与 `vanillaJar` 和 `--offline` 互斥 |

Gradle 任务会在校验成功后替换自己的输出，务必将 `outputJar` 指向专用的构建路径。原版、解出的补丁类和合成的游戏产物均不应上传到 Maven 仓库、CI 缓存或公开构建附件。

### 可选的映射和访问扩展

`patchMite` 和 `verifyMite` 只需要原始游戏与补丁。若项目还需要命名后的类和编译用的访问扩展，可在项目中配置以下内容。示例沿用 FishLoader 的文件位置。

```groovy
repositories {
    mavenCentral()
    maven { url = 'https://maven.fabricmc.net/' }
}

configurations {
    miteTools
}

dependencies {
    miteTools 'net.fabricmc:tiny-remapper:0.9.0'
    miteTools 'net.fabricmc:mapping-io:0.7.1'
    miteTools 'net.fabricmc:access-widener:2.1.0'
    miteTools 'org.ow2.asm:asm-commons:9.9.1'
    miteTools 'org.ow2.asm:asm-util:9.9.1'
}

mitePatcher {
    mappings = file('src/main/resources/mappings.tiny')
    accessWidener = file('src/main/resources/fishmodloader.accesswidener')
    tools.from(configurations.miteTools)
}
```

- `prepareMite` 依赖 `patchMite`，按 Tiny 映射将 `official` 转为 `named`，生成 `build/generated/mite/1.6.4-MITE.jar`。
- `applyAccessWidener` 依赖 `prepareMite`，生成 `build/generated/1.6.4-MITE-aw.jar`。编译时可通过 `files(tasks.named('applyAccessWidener').flatMap { it.outputJar })` 引入该文件。
- 转换任务在隔离的 Gradle Worker 中使用调用项目的工具依赖。原始核心、映射后核心和编译用核心分别保存。

## CLI 快速使用

在工程目录执行以下命令。Windows 用户请用 `gradlew.bat`，并按本机情况调整路径。

```sh
./gradlew build
java -jar build/libs/mite-patcher.jar \
  --patch "$HOME/Downloads/MITE 1.6.4 Installation Files/1.6.4-MITE/class" \
  --output build/generated/1.6.4-MITE.jar
java -jar build/libs/mite-patcher.jar --verify build/generated/1.6.4-MITE.jar
```

输出位置必须是新文件。重复运行请更换文件名或先移走已有结果。`./gradlew clean` 会清空 `build/`，需要长期保留的文件请输出到该目录以外。

`--patch`（别名 `--patch-dir`）接受原始 `class/`、其父目录 `1.6.4-MITE/`、安装文件根目录、安装包 ZIP 或从 `class/` 开始打包的 ZIP。仅处理 class 文件，不执行安装脚本，不自动安装资源包。

## 选择原版客户端

默认离线，按顺序检查 Minecraft 默认目录中的 `versions/1.6.4/1.6.4.jar` 和启动器的 `cache/SHA-1/17/1703704407101cf72bd88e68579e3696ce733ecd`。遇到文件校验失败时直接停止。首次构建工具时 Gradle 可能需要联网下载构建依赖。

可以指定已有的原版 JAR。

```sh
java -jar build/libs/mite-patcher.jar --minecraft-jar /path/to/1.6.4.jar \
  --patch /path/to/installer.zip --output /path/to/new-r196.jar
```

也可以显式使用 `--download` 从 [Mojang 1.6.4 版本信息](https://piston-meta.mojang.com/v1/packages/b71bae449192fbbe1582ff32fb3765edf0b9b0a8/1.6.4.json) 给出的客户端地址下载到内存。该模式仍需自行提供本地补丁，与 `--minecraft-jar` 互斥。

```sh
java -jar build/libs/mite-patcher.jar --download \
  --patch /path/to/class --output /path/to/new-r196.jar
```

退出码为 0 表示成功，1 表示读写、下载或校验失败，2 表示参数有误。`--help` 显示帮助。

## 合成和校验

1. 检查原版客户端的字节数和 SHA-256，以及 1,186 个 R196 补丁文件的相对路径与内容摘要。
2. 跳过原版的 `META-INF/`，保留原版资源，覆盖 880 个类，添加 306 个类，保留 682 个原版类。
3. 按路径排序，使用固定时间戳和 ZIP 的 STORED 模式写入临时文件。重新读取并核对全部 2,752 个文件的内容后，才将结果移至目标路径。
4. `--verify` 单独检查合成包的文件集合及内容，输出实际 JAR 的 SHA-256。重新压缩的等价内容可以通过检查，但整个 JAR 的哈希可能不同。

| 校验项 | SHA-256 |
| --- | --- |
| 原版 1.6.4 客户端 | `f4513e51c766cdd1d32ca8acd0835d7e16e2851ebea3f2a3b4ce5ae696baf3ae` |
| Maven R196 安装包 ZIP | `fb7ad265d05749e0cd1e54938f6c36ecbe9ea1d4d90d4a04c519615e1e0218c3` |
| R196 补丁内容 | `b553fc8676aa2a04cafe2e96fbf7b9a125e51104d9c890f4155218ec95b1ebfe` |
| 原始合成包内容 | `70f6437b32bf23f044636f7217ae33539bca2e5e708a43a05eda4f1baeb679d2` |
| 工具生成的 JAR 文件 | `93b5528d04e667dd6a172fd72d043a0e668c2e4777c31cce5140f0a016090459` |

内容摘要按相对路径排序，将每个文件的 UTF-8 路径、一个零字节和文件 SHA-256 的 32 个原始字节依次写入 SHA-256。只接受本版本固定的客户端和补丁内容。输出沿用原始类名，不包含第三方启动器、额外汉化、重映射或访问扩展。请保留原始安装包，游戏及生成的 JAR 仅留在本机。

## 测试

`./gradlew test` 默认运行无需游戏的单元测试。提供本机安装文件后可额外运行集成测试，验证目录和 ZIP 输入生成的结果逐字节相同，并检查防覆盖及补丁篡改处理。

```sh
MITE_TEST_CLASSES="/path/to/1.6.4-MITE/class" \
MITE_TEST_CLIENT="/path/to/1.6.4.jar" ./gradlew test
```

省略 `MITE_TEST_CLIENT` 时使用默认启动器目录。测试不会下载游戏。
