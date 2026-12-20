package com.alwarp.bootstrap;

import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.JarLibrary;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Paper 系核心的依赖加载器（paper-plugin.yml 的 loader 入口）。
 *
 * 替代 plugin.yml 的 libraries: 声明——Paper 的 LibraryLoader 固定从谷歌
 * Maven Central 镜像下载，国内无法访问会导致插件加载失败。
 *
 * 本加载器在插件类加载之前把运行时依赖下载到 plugins/ALwarp/libraries/
 * 并加入 classpath。下载源按顺序尝试，任一成功即停止：
 * 谷歌镜像（海外快）→ Maven 官方 → 阿里云 → 腾讯云（国内可用）。
 * Spigot 系核心不读取 paper-plugin.yml，继续走 plugin.yml 原路径。
 */
public final class ALwarpLoader implements PluginLoader {

    /** 下载源，按尝试顺序排列。 */
    private static final List<Mirror> MIRRORS = List.of(
            new Mirror("https://maven-central.storage-download.googleapis.com/maven2", "Paper 默认镜像(海外)"),
            new Mirror("https://repo.maven.apache.org/maven2", "Maven Central 官方"),
            new Mirror("https://maven.aliyun.com/repository/public", "阿里云镜像"),
            new Mirror("https://mirrors.cloud.tencent.com/nexus/repository/maven-public", "腾讯云镜像")
    );

    /**
     * 运行时依赖的完整闭包（含传递依赖），sha1 用于完整性校验。
     * 与 pom.xml 中的依赖版本保持一致，升级依赖时需同步更新。
     */
    private static final List<Artifact> ARTIFACTS = List.of(
            new Artifact("org/xerial/sqlite-jdbc/3.42.0.0", "sqlite-jdbc-3.42.0.0.jar",
                    "a4c84376df810062d20c84777b84ec077b5ecdab"),
            new Artifact("com/mysql/mysql-connector-j/8.2.0", "mysql-connector-j-8.2.0.jar",
                    "56d34aea30915904b1c883f1cfae731dd2df6029"),
            new Artifact("com/google/protobuf/protobuf-java/3.21.9", "protobuf-java-3.21.9.jar",
                    "ed1240d9231044ce6ccf1978512f6e44416bb7e7"),
            new Artifact("com/zaxxer/HikariCP/5.1.0", "HikariCP-5.1.0.jar",
                    "8c96e36c14461fc436bb02b264b96ef3ca5dca8c"),
            new Artifact("org/slf4j/slf4j-api/1.7.36", "slf4j-api-1.7.36.jar",
                    "6c62681a2f655b49963a5983b8b0950a6120ae14"),
            new Artifact("redis/clients/jedis/5.1.0", "jedis-5.1.0.jar",
                    "2d0489afae48292829951cb21fecb9fffdccc22e"),
            new Artifact("org/json/json/20231013", "json-20231013.jar",
                    "e22e0c040fe16f04ffdb85d851d77b07fc05ea52"),
            new Artifact("org/apache/commons/commons-pool2/2.12.0", "commons-pool2-2.12.0.jar",
                    "458563f69fbdaebf7daadfe10dc3a22e42a7de50"),
            new Artifact("com/google/code/gson/gson/2.10.1", "gson-2.10.1.jar",
                    "b3add478d4382b78ea20b1671390a858002feb6c"),
            new Artifact("com/fasterxml/jackson/core/jackson-databind/2.16.0", "jackson-databind-2.16.0.jar",
                    "3a6b7f8ff7b30d518bbd65678e9c30cd881f19a7"),
            new Artifact("com/fasterxml/jackson/core/jackson-core/2.16.0", "jackson-core-2.16.0.jar",
                    "899e5cf01be55fbf094ad72b2edb0c5df99111ee"),
            new Artifact("com/fasterxml/jackson/core/jackson-annotations/2.16.0", "jackson-annotations-2.16.0.jar",
                    "dc30995f7428c0a405eba9b8c619b20d2b3b9905")
    );

    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 20000;

    @Override
    public void classloader(PluginClasspathBuilder builder) {
        ComponentLogger log = builder.getContext().getLogger();

        if (isShadedBuild()) {
            log.info("检测到 shaded 完整包构建，运行时依赖已内嵌，跳过下载");
            return;
        }

        Path cacheDir = builder.getContext().getDataDirectory().resolve("libraries");
        try {
            Files.createDirectories(cacheDir);
        } catch (IOException e) {
            throw new IllegalStateException("无法创建依赖缓存目录: " + cacheDir, e);
        }

        List<Path> resolved = new ArrayList<>(ARTIFACTS.size());
        // 成功过的镜像提到队首，后续依赖优先使用同一来源，避免重复撞不可达镜像
        List<Mirror> mirrorOrder = new ArrayList<>(MIRRORS);
        int cached = 0;
        for (Artifact artifact : ARTIFACTS) {
            Path target = cacheDir.resolve(artifact.path()).resolve(artifact.file());
            try {
                Files.createDirectories(target.getParent());
            } catch (IOException e) {
                throw new IllegalStateException("无法创建依赖目录: " + target.getParent(), e);
            }

            if (Files.exists(target) && artifact.sha1().equalsIgnoreCase(sha1(target))) {
                cached++;
            } else {
                try {
                    Files.deleteIfExists(target);
                } catch (IOException ignored) {
                    // 下载成功后的 Files.move 带 REPLACE_EXISTING，可覆盖残留文件
                }
                Mirror used = downloadFromAnyMirror(mirrorOrder, artifact, target, log);
                if (used == null) {
                    throw new IllegalStateException(failureMessage(artifact));
                }
                mirrorOrder.remove(used);
                mirrorOrder.add(0, used);
            }
            resolved.add(target);
        }

        if (cached == ARTIFACTS.size()) {
            log.info("运行时依赖已就绪（{} 个，全部来自本地缓存）", cached);
        } else if (cached > 0) {
            log.info("运行时依赖已就绪（缓存 {} 个，新下载 {} 个）", cached, ARTIFACTS.size() - cached);
        }

        for (Path jar : resolved) {
            builder.addLibrary(new JarLibrary(jar));
        }
    }

    /**
     * shaded 构建把依赖重定位打包进了 jar（redis.clients.jedis → com.alwarp.libs.jedis），
     * 通过重定位后的类名是否存在来区分两种构建。
     */
    private static boolean isShadedBuild() {
        try {
            Class.forName("com.alwarp.libs.jedis.Jedis", false, ALwarpLoader.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }

    private Mirror downloadFromAnyMirror(List<Mirror> order, Artifact artifact, Path target, ComponentLogger log) {
        for (Mirror mirror : order) {
            if (download(mirror, artifact, target)) {
                log.info("依赖下载: {} ← {}", artifact.file(), mirror.name());
                return mirror;
            }
        }
        return null;
    }

    private boolean download(Mirror mirror, Artifact artifact, Path target) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(
                    mirror.url() + "/" + artifact.path() + "/" + artifact.file()).openConnection();
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "ALwarp-DependencyLoader/1.4");

            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return false;
            }

            Path tmp = target.resolveSibling(artifact.file() + ".part");
            try (InputStream in = conn.getInputStream()) {
                Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
            }

            if (!artifact.sha1().equalsIgnoreCase(sha1(tmp))) {
                Files.deleteIfExists(tmp);
                return false;
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException ignored) {
            return false;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String failureMessage(Artifact artifact) {
        return "依赖 " + artifact.file() + " 下载失败：已依次尝试 "
                + MIRRORS.stream().map(Mirror::name).reduce((a, b) -> a + " → " + b).orElseThrow()
                + "，全部不可达。请检查服务器网络；若完全离线，可把能联网机器上的 "
                + "plugins/ALwarp/libraries/ 目录拷贝到本服同名目录后重启。";
    }

    private static String sha1(Path file) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            try (InputStream in = Files.newInputStream(file)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    digest.update(buffer, 0, read);
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException e) {
            return "";
        }
    }

    private record Artifact(String path, String file, String sha1) {
    }

    private record Mirror(String url, String name) {
    }
}
