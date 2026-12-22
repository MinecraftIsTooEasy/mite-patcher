# mite-patcher

将 Minecraft Java 版 1.6.4 原版客户端与 MITE R196 补丁合成为一个 JAR，并校验文件内容。需要 Java 17 或更高版本。请自行准备 R196 安装包，工具不会执行安装脚本或安装资源包。

## 命令行

在仓库根目录构建工具，将示例中的路径换成本地文件路径。

```sh
./gradlew :jar
java -jar build/libs/mite-patcher.jar \
  --minecraft-jar /path/to/1.6.4.jar \
  --patch "/path/to/MITE 1.6.4 R196.zip" \
  --output build/1.6.4-MITE.jar
```

- 省略 `--minecraft-jar` 时，工具会在本地启动器目录中查找原版客户端。也可以将该参数及其路径换成 `--download`，从 Mojang 下载原版客户端。
- `--patch` 支持安装包 ZIP 或解压后的 `class/` 目录。
- `--output` 必须指向尚不存在的文件。

单独校验已合成的 JAR 可运行以下命令。

```sh
java -jar build/libs/mite-patcher.jar --verify build/1.6.4-MITE.jar
```

## Gradle 插件

在使用插件的项目中，将社区仓库加入 `settings.gradle` 的插件仓库列表。

```groovy
pluginManagement {
    repositories {
        maven { url = 'https://maven.limingzxc.top/repository/maven-releases/' }
        gradlePluginPortal()
    }
}
```

在 `build.gradle` 中启用插件并指定本地安装包。

```groovy
plugins {
    id 'dev.mite.patcher' version '1.1.0'
}

mitePatcher {
    patchSource = file('MITE 1.6.4 R196.zip')
}
```

运行 `./gradlew patchMite` 生成 `build/mite-patcher/1.6.4-MITE.jar`。运行 `./gradlew verifyMite` 会先执行合成任务，再校验生成的 JAR。若本机没有原版客户端，可添加 `-PmiteAutoDownload=true` 从 Mojang 下载。

## 许可证

本项目采用 [MIT 许可证](LICENSE)。第三方内容保留各自的许可条款。
