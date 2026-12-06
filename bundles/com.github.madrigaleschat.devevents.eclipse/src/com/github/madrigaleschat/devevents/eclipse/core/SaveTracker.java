package com.github.madrigaleschat.devevents.eclipse.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;

/** Works out which editors a save command saved. */
public final class SaveTracker {

  private SaveTracker() {}

  /** The items that were dirty before the command and are clean after it. */
  public static <T> List<T> saved(Collection<T> dirtyBefore, Predicate<T> stillDirty) {
    List<T> saved = new ArrayList<>();
    for (T item : dirtyBefore) {
      if (!stillDirty.test(item)) {
        saved.add(item);
      }
    }
    return saved;
  }
}
