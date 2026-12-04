package io.github.endlesspixel.fakeplayer.core.database;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import io.github.hello09x.devtools.database.exception.DataAccessException;
import io.github.hello09x.devtools.database.jdbc.JdbcTemplate;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.Test;

class SchemaSupportTest {

  private static final List<String> COLUMNS = List.of("name");

  private static JdbcTemplate jdbcThrowing(RuntimeException error) {
    var jdbc = mock(JdbcTemplate.class);
    doThrow(error).when(jdbc).execute(anyString());
    return jdbc;
  }

  private static DataAccessException wrapping(SQLException sqlException) {
    return new DataAccessException("failed", sqlException);
  }

  @Test
  void mysqlIgnoresDuplicateIndexError() {
    // MySQL error 1061 = duplicate key name (index already exists)
    var jdbc = jdbcThrowing(wrapping(new SQLException("Duplicate key name", "42000", 1061)));
    assertDoesNotThrow(
        () -> SchemaSupport.createUniqueIndex(jdbc, DatabaseType.MYSQL, "idx", "t", COLUMNS));
  }

  @Test
  void mysqlRethrowsMissingTableError() {
    // MySQL error 1146 = table doesn't exist - must not be swallowed
    var error = wrapping(new SQLException("Table doesn't exist", "42S02", 1146));
    var jdbc = jdbcThrowing(error);
    var thrown =
        assertThrows(
            RuntimeException.class,
            () -> SchemaSupport.createUniqueIndex(jdbc, DatabaseType.MYSQL, "idx", "t", COLUMNS));
    assertSame(error, thrown);
  }

  @Test
  void mysqlRethrowsConnectionFailure() {
    var error = wrapping(new SQLException("Connection refused", "08001", 0));
    var jdbc = jdbcThrowing(error);
    var thrown =
        assertThrows(
            RuntimeException.class,
            () -> SchemaSupport.createUniqueIndex(jdbc, DatabaseType.MYSQL, "idx", "t", COLUMNS));
    assertSame(error, thrown);
  }

  @Test
  void mysqlRethrowsNonSqlRuntimeException() {
    var error = new IllegalStateException("unrelated bug");
    var jdbc = jdbcThrowing(error);
    var thrown =
        assertThrows(
            RuntimeException.class,
            () -> SchemaSupport.createUniqueIndex(jdbc, DatabaseType.MYSQL, "idx", "t", COLUMNS));
    assertSame(error, thrown);
  }

  @Test
  void sqliteAlwaysRethrowsEvenDuplicateIndex() {
    // SQLite uses "if not exists", so any error is genuine
    var error = wrapping(new SQLException("already exists", "23000", 1061));
    var jdbc = jdbcThrowing(error);
    var thrown =
        assertThrows(
            RuntimeException.class,
            () -> SchemaSupport.createUniqueIndex(jdbc, DatabaseType.SQLITE, "idx", "t", COLUMNS));
    assertSame(error, thrown);
  }

  @Test
  void noExceptionWhenIndexCreated() {
    var jdbc = mock(JdbcTemplate.class);
    assertDoesNotThrow(
        () -> SchemaSupport.createUniqueIndex(jdbc, DatabaseType.MYSQL, "idx", "t", COLUMNS));
    assertDoesNotThrow(
        () -> SchemaSupport.createUniqueIndex(jdbc, DatabaseType.SQLITE, "idx", "t", COLUMNS));
  }
}
