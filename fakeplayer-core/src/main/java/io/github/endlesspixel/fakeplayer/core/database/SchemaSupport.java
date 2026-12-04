package io.github.endlesspixel.fakeplayer.core.database;

import io.github.hello09x.devtools.database.jdbc.JdbcTemplate;
import java.sql.SQLException;
import java.util.List;
import org.jetbrains.annotations.NotNull;

public final class SchemaSupport {

  private SchemaSupport() {}

  /** MySQL error 1061 (ER_DUP_KEYNAME): the index already exists. */
  private static final int MYSQL_DUPLICATE_KEY_NAME = 1061;

  /** 建唯一索引; MySQL 没有 create index if not exists, 重复建索引的错误要吞掉 */
  public static void createUniqueIndex(
      @NotNull JdbcTemplate jdbc,
      @NotNull DatabaseType type,
      @NotNull String name,
      @NotNull String table,
      @NotNull List<String> columns) {
    try {
      jdbc.execute(type.createUniqueIndex(name, table, columns));
    } catch (RuntimeException e) {
      // SQLite 走的是 if not exists, 报错说明是真的失败
      if (type.supportsIndexIfNotExists()) {
        throw e;
      }
      // MySQL 没有 IF NOT EXISTS, 只能容忍"索引已存在", 但其它错误 (表不存在/列错误/连接失败)
      // 必须抛出来, 否则索引静默没建成, 后续会写入重复数据。
      if (!isDuplicateIndexError(e)) {
        throw e;
      }
    }
  }

  private static boolean isDuplicateIndexError(@NotNull Throwable error) {
    for (var cause = error; cause != null; cause = cause.getCause()) {
      if (cause instanceof SQLException sqlException
          && sqlException.getErrorCode() == MYSQL_DUPLICATE_KEY_NAME) {
        return true;
      }
      if (cause == cause.getCause()) {
        break;
      }
    }
    return false;
  }
}
