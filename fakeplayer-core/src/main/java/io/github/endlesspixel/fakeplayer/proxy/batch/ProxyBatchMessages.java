package io.github.endlesspixel.fakeplayer.proxy.batch;

import io.github.endlesspixel.fakeplayer.proxy.protocol.ProxySyncProtocol;
import io.github.hello09x.fakeplayer.core.i18n.MessageResources;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

/** 代理端命令文案, 复用后端的 message*.properties 资源。 */
public final class ProxyBatchMessages {

  private static final Map<Locale, ProxyBatchMessages> CACHE = new ConcurrentHashMap<>();

  private final Properties properties;

  private ProxyBatchMessages(Properties properties) {
    this.properties = properties;
  }

  public static ProxyBatchMessages forLocale(Locale locale) {
    var key = locale == null ? Locale.ENGLISH : locale;
    return CACHE.computeIfAbsent(
        key,
        ignored ->
            new ProxyBatchMessages(
                MessageResources.load(ProxyBatchMessages.class.getClassLoader(), key)));
  }

  public String usage() {
    return get("fakeplayer.proxy.command.usage");
  }

  public String noServers() {
    return get("fakeplayer.proxy.command.no-servers");
  }

  public String unknownServer(String server) {
    return format(get("fakeplayer.proxy.command.unknown-server"), server);
  }

  public String listHeader(int serverCount, int fakeCount) {
    return format(get("fakeplayer.proxy.command.list.header"), serverCount, fakeCount);
  }

  public String listEntry(String server, int count, String names) {
    return format(get("fakeplayer.proxy.command.list.entry"), server, count, names);
  }

  public String listNoData(String server) {
    return format(get("fakeplayer.proxy.command.list.no-data"), server);
  }

  public String listNone() {
    return get("fakeplayer.proxy.command.list.none");
  }

  public String secretMissing() {
    return get("fakeplayer.proxy.command.secret-missing");
  }

  public String invalidCommand() {
    return get("fakeplayer.proxy.command.invalid-command");
  }

  public String busy() {
    return get("fakeplayer.proxy.command.busy");
  }

  public String result(String server, ProxySyncProtocol.ResultStatus status) {
    return format(get("fakeplayer.proxy.command.result"), server, statusText(status));
  }

  public String summary(int total, int succeeded, int failed) {
    return format(get("fakeplayer.proxy.command.summary"), succeeded, total, failed);
  }

  public String statusText(ProxySyncProtocol.ResultStatus status) {
    return get("fakeplayer.proxy.command.status." + status.name().toLowerCase(Locale.ROOT));
  }

  private String get(String key) {
    return properties.getProperty(key, key);
  }

  private static String format(String template, Object... args) {
    var result = template;
    for (int i = 0; i < args.length; i++) {
      result = result.replace("{" + i + "}", String.valueOf(args[i]));
    }
    return result;
  }
}
