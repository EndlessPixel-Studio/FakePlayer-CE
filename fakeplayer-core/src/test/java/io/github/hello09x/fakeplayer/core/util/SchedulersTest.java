package io.github.hello09x.fakeplayer.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class SchedulersTest {

  @Test
  void timedOutCallbackCannotMutateStateEvenIfTheSchedulerDeliversIt() throws Exception {
    var queued = new AtomicReference<Runnable>();
    var mutations = new AtomicInteger();
    var handle = mock(TaskHandle.class);
    var result =
        Schedulers.submit(
            (callback, fail) -> {
              queued.set(callback);
              return handle;
            },
            mutations::incrementAndGet,
            10);

    var error = assertThrows(ExecutionException.class, () -> result.get(5, TimeUnit.SECONDS));
    assertInstanceOf(TimeoutException.class, error.getCause());
    queued.get().run();
    assertEquals(0, mutations.get());
    verify(handle, org.mockito.Mockito.timeout(1000)).cancel();
  }

  @Test
  void cancelledCallbackCannotMutateState() {
    var queued = new AtomicReference<Runnable>();
    var mutations = new AtomicInteger();
    var handle = mock(TaskHandle.class);
    var result =
        Schedulers.submit(
            (callback, fail) -> {
              queued.set(callback);
              return handle;
            },
            mutations::incrementAndGet,
            30_000);

    result.cancel(false);
    queued.get().run();
    assertEquals(0, mutations.get());
    verify(handle).cancel();
  }
}
