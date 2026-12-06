package com.github.madrigaleschat.devevents.eclipse.testing;

import java.lang.reflect.Proxy;
import java.util.Map;

/** Builds interface fakes whose methods return canned values by method name. */
public final class Fakes {

  /** Thrown from a canned answer. */
  public record Throw(Throwable error) {}

  private Fakes() {}

  /**
   * A fake of {@code type}. Each method returns the value mapped to its name; a {@link Throw} value
   * throws its error. Unmapped methods return {@code false}, {@code 0} or {@code null}.
   */
  public static <T> T of(Class<T> type, Map<String, Object> answers) {
    Object proxy =
        Proxy.newProxyInstance(
            type.getClassLoader(),
            new Class<?>[] {type},
            (self, method, args) -> {
              String name = method.getName();
              if (name.equals("equals")) {
                return self == args[0];
              }
              if (name.equals("hashCode")) {
                return System.identityHashCode(self);
              }
              if (name.equals("toString")) {
                return "Fake " + type.getSimpleName();
              }
              if (answers.containsKey(name)) {
                Object answer = answers.get(name);
                if (answer instanceof Throw thrown) {
                  throw thrown.error();
                }
                return answer;
              }
              Class<?> returns = method.getReturnType();
              if (returns == boolean.class) {
                return false;
              }
              if (returns == int.class) {
                return 0;
              }
              if (returns == long.class) {
                return 0L;
              }
              if (returns == double.class) {
                return 0.0;
              }
              return null;
            });
    return type.cast(proxy);
  }
}
