package io.github.hello09x.fakeplayer.core.util.update;

import com.google.gson.Gson;
import io.github.hello09x.devtools.core.version.InvalidVersionException;
import io.github.hello09x.devtools.core.version.Version;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Duration;
import java.util.Comparator;
import java.util.Locale;
import java.util.regex.Pattern;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class UpdateChecker {

  /** 本项目的版本号格式, 例如 {@code fp.build13} */
  private static final Pattern BUILD_NUMBER = Pattern.compile("fp\\.build(\\d+)");

  /** 查最新版本的请求超时 */
  private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

  /**
   * 发布信息缓存有效期。
   *
   * <p>命令层与定时检查各自 new 一个 checker, 共享这份缓存可避免短时间内重复打 GitHub API。
   */
  private static final Duration RELEASE_CACHE_TTL = Duration.ofMinutes(5);

  private static final ReleaseCache releaseCache =
      new ReleaseCache(Clock.systemUTC(), RELEASE_CACHE_TTL);

  private static final Gson gson = new Gson();

  private final String author;

  private final String repository;

  /** 是否跳过证书校验 (给证书链有问题的内网镜像 / 代理用) */
  private final boolean ignoreSslErrors;

  public UpdateChecker(@NotNull String author, @NotNull String repository) {
    this(author, repository, false);
  }

  /**
   * @param author 仓库作者
   * @param repository 仓库名
   * @param ignoreSslErrors 是否跳过证书与主机名校验
   */
  public UpdateChecker(
      @NotNull String author, @NotNull String repository, boolean ignoreSslErrors) {
    this.author = author;
    this.repository = repository;
    this.ignoreSslErrors = ignoreSslErrors;
  }

  /**
   * 比较版本号。
   *
   * <p>本项目使用 {@code fp.buildN} 格式, 因此直接比较 N 的大小; 若任意一侧不是该格式, 则回退到通用的版本号比较。
   *
   * @param local 当前版本号
   * @param remote 远端版本号
   * @return 远端版本是否更新
   */
  public static boolean isNew(@NotNull String local, @NotNull String remote) {
    var localBuild = parseBuildNumber(local);
    var remoteBuild = parseBuildNumber(remote);
    if (localBuild != null && remoteBuild != null) {
      return localBuild < remoteBuild;
    }

    Version a, b;
    try {
      a = Version.parse(local);
      b = Version.parse(remote);
    } catch (InvalidVersionException e) {
      return false;
    }

    return a.compareTo(b) < 0;
  }

  /**
   * 解析 {@code fp.buildN} 中的 N
   *
   * @param version 版本号
   * @return N, 不符合该格式时返回 {@code null}
   */
  public static @Nullable Long parseBuildNumber(@NotNull String version) {
    var matcher = BUILD_NUMBER.matcher(version.trim().toLowerCase(Locale.ROOT));
    if (!matcher.find()) {
      return null;
    }

    try {
      return Long.parseLong(matcher.group(1));
    } catch (NumberFormatException e) {
      return null;
    }
  }

  /**
   * 检查是否有更新
   *
   * @param current 当前版本号
   * @return 检查结果
   */
  public @NotNull Result check(@NotNull String current) throws IOException {
    var release = this.getLastRelease();
    var latest = stripTagPrefix(release.getTagName());
    return new Result(
        current,
        latest,
        latest != null && isNew(current, latest),
        release.getHtmlUrl(),
        release.getBody(),
        release);
  }

  /**
   * 统计一次发布中所有附件的下载次数总和。
   *
   * @param release 发布信息
   * @return 下载次数总和, 没有附件时为 {@code 0}
   */
  public static long totalDownloads(@NotNull Release release) {
    var assets = release.getAssets();
    if (assets == null) {
      return 0;
    }
    return assets.stream().mapToLong(Release.Asset::getDownloadCount).sum();
  }

  /**
   * 截断更新日志到指定行数, 供渲染器整段一次处理。
   *
   * <p>不能逐行调用渲染器: 代码块围栏、跨行链接等结构会被拆散, 行内的加粗/斜体状态也会在换行处丢失。
   *
   * @param body release body
   * @param maxLines 最多保留的行数
   * @return 截断后的文本
   */
  public static @NotNull String truncateChangelog(@NotNull String body, int maxLines) {
    var lines = body.split("\\R", -1);
    if (lines.length <= maxLines) {
      return body;
    }
    return String.join("\n", java.util.Arrays.copyOf(lines, maxLines));
  }

  /**
   * 去掉 tag 上可能存在的 {@code v} 前缀
   *
   * @param tag tag, 例如 {@code v1.2.3} 或 {@code fp.build16}
   * @return 版本号, tag 为空时返回 {@code null}
   */
  public static @Nullable String stripTagPrefix(@Nullable String tag) {
    if (tag == null || tag.isBlank()) {
      return null;
    }
    return switch (tag.charAt(0)) {
      case 'v', 'V' -> tag.substring(1);
      default -> tag;
    };
  }

  /**
   * 读取最新一次发布。
   *
   * @return 发布信息
   * @throws IOException 网络或解析失败
   */
  public @NotNull Release getLastRelease() throws IOException {
    // key 带上 ignoreSslErrors, 避免不同配置的实例互相串缓存
    var key = this.author + "/" + this.repository + "/" + this.ignoreSslErrors;
    return releaseCache.get(key, this::fetchLastRelease);
  }

  /** 缓存未命中时真正去 GitHub 拉一次发布信息。 */
  private @NotNull Release fetchLastRelease() throws IOException {
    var url =
        new URL(
            String.format(
                "https://api.github.com/repos/%s/%s/releases/latest",
                this.author, this.repository));
    var connection = HttpSupport.open(url, REQUEST_TIMEOUT, this.ignoreSslErrors);
    try {
      var code = connection.getResponseCode();
      try (var in = code == 200 ? connection.getInputStream() : connection.getErrorStream()) {
        var body = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        if (code != 200) {
          throw new IllegalStateException("Not 200 response: " + code + ": " + body);
        }
        return gson.fromJson(body, Release.class);
      }
    } finally {
      connection.disconnect();
    }
  }

  /**
   * 把发布页上的 jar 下载到指定目录。
   *
   * <p>用于 Paper 系的 {@code plugins/update} 机制: 核心在下次启动时会把该目录里的 jar 覆盖到 {@code plugins/} 下,
   * 省得管理员手动替换文件。
   *
   * @param release 发布信息
   * @param directory 目标目录 (通常是 {@code plugins/update})
   * @param timeout 下载超时时间
   * @return 写入的文件
   * @throws IOException 下载或写文件失败
   * @throws IllegalStateException 发布页上没有可下载的 jar
   */
  public @NotNull Path download(
      @NotNull Release release, @NotNull Path directory, @NotNull Duration timeout)
      throws IOException {
    var asset = findJarAsset(release);

    Files.createDirectories(directory);
    var target = directory.resolve(asset.getName());
    var temp = directory.resolve(asset.getName() + ".part");

    var connection =
        HttpSupport.open(new URL(asset.getBrowserDownloadUrl()), timeout, this.ignoreSslErrors);
    try {
      var code = connection.getResponseCode();
      if (code != 200) {
        throw new IllegalStateException(
            "Not 200 response: " + code + " while downloading " + asset.getName());
      }
      try (var in = connection.getInputStream()) {
        Files.copy(in, temp, StandardCopyOption.REPLACE_EXISTING);
      }
    } catch (IOException | RuntimeException e) {
      Files.deleteIfExists(temp);
      throw e;
    } finally {
      connection.disconnect();
    }

    // 先清掉目录里的旧版本, 否则核心会把两个版本都当成插件处理
    this.deleteOtherJars(directory, target);
    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
    return target;
  }

  private @NotNull Release.Asset findJarAsset(@NotNull Release release) {
    var assets = release.getAssets();
    if (assets == null) {
      throw new IllegalStateException("The release has no assets");
    }
    return assets.stream()
        .filter(asset -> asset.getName() != null && asset.getName().endsWith(".jar"))
        .filter(asset -> asset.getBrowserDownloadUrl() != null)
        // 优先选本插件自己的 jar, 避免把校验文件之类的附件下下来
        .min(Comparator.comparingInt(asset -> asset.getName().startsWith("fakeplayer") ? 0 : 1))
        .orElseThrow(() -> new IllegalStateException("The release has no downloadable jar"));
  }

  private void deleteOtherJars(@NotNull Path directory, @NotNull Path keep) throws IOException {
    try (var files = Files.list(directory)) {
      for (var file : files.toList()) {
        var name = file.getFileName().toString();
        if (file.equals(keep) || !name.startsWith("fakeplayer") || !name.endsWith(".jar")) {
          continue;
        }
        Files.deleteIfExists(file);
      }
    }
  }

  /**
   * 一次更新检查的结果
   *
   * @param current 当前版本号
   * @param latest 远端最新版本号, 发布页没写 tag 时为 {@code null}
   * @param outdated 远端是否更新
   * @param url 发布页地址
   * @param body 更新日志
   * @param release 原始发布信息, 下载更新包时用
   */
  public record Result(
      @NotNull String current,
      @Nullable String latest,
      boolean outdated,
      @Nullable String url,
      @Nullable String body,
      @NotNull Release release) {}
}
