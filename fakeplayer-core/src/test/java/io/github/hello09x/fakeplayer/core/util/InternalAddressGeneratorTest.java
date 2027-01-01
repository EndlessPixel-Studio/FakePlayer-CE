package io.github.hello09x.fakeplayer.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class InternalAddressGeneratorTest {

  @Test
  void wrapsWithoutZeroOrBroadcastAddress() throws Exception {
    var generator = new InternalAddressGenerator();
    setNext(generator, 0xfffffe - 2);
    assertEquals("127.255.255.252", generator.next().getHostAddress());
    assertEquals("127.255.255.253", generator.next().getHostAddress());
    assertEquals("127.255.255.254", generator.next().getHostAddress());
    assertEquals("127.0.0.1", generator.next().getHostAddress());
    assertEquals("127.0.0.2", generator.next().getHostAddress());
  }

  @Test
  void concurrentAllocationNeverRepeatsOrEscapesRange() throws Exception {
    var generator = new InternalAddressGenerator();
    var threads = 8;
    var perThread = 200;
    setNext(generator, 0xfffffe - threads * perThread / 2);

    var seen = ConcurrentHashMap.<String>newKeySet();
    var duplicates = ConcurrentHashMap.<String>newKeySet();
    var start = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(threads);
    try {
      var futures = new ArrayList<Future<?>>();
      for (int t = 0; t < threads; t++) {
        futures.add(
            pool.submit(
                () -> {
                  start.await();
                  for (int i = 0; i < perThread; i++) {
                    var ip = generator.next().getHostAddress();
                    if (!seen.add(ip)) {
                      duplicates.add(ip);
                    }
                  }
                  return null;
                }));
      }
      start.countDown();
      for (var future : futures) {
        future.get(30, TimeUnit.SECONDS);
      }
    } finally {
      pool.shutdownNow();
    }
    assertTrue(duplicates.isEmpty(), "duplicate addresses: " + duplicates);
    assertEquals(threads * perThread, seen.size());
    assertFalse(seen.contains("127.0.0.0"));
    assertFalse(seen.contains("127.255.255.255"));
  }

  private static void setNext(InternalAddressGenerator generator, int value) throws Exception {
    var field = InternalAddressGenerator.class.getDeclaredField("next");
    field.setAccessible(true);
    ((AtomicInteger) field.get(generator)).set(value);
  }
}
