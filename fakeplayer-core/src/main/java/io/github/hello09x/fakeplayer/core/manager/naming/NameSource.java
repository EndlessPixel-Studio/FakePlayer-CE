package io.github.hello09x.fakeplayer.core.manager.naming;

import java.util.TreeSet;

public class NameSource {

  /** 接下来可以使用的名称序号 (有序且天然去重) */
  private final TreeSet<Integer> names;

  /** 容量 */
  private int capacity;

  public NameSource(int initializeCapacity) {
    this.capacity = Math.max(0, initializeCapacity);
    this.names = new TreeSet<>();
    for (int i = 0; i < this.capacity; i++) {
      names.add(i);
    }
  }

  public NameSource() {
    this(0);
  }

  /**
   * 获取一个可使用的名称序号
   *
   * @return 名称序号
   */
  public synchronized int pop() {
    if (names.isEmpty()) {
      var newCapacity = Math.max(1, capacity * 2);
      for (int i = capacity; i < newCapacity; i++) {
        names.add(i);
      }
      this.capacity = newCapacity;
    }
    return names.pollFirst();
  }

  /**
   * 归还一个名称序号
   *
   * @param i 名称序号
   */
  public synchronized void push(int i) {
    if (i < 0 || i >= capacity) {
      return;
    }
    // TreeSet.add 自带去重并保持有序, 替代 LinkedList.contains O(n) 加全表 sort
    names.add(i);
  }

  public synchronized void sort() {
    // TreeSet 始终保持有序
  }
}
