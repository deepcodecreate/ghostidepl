package ir.ghostide.composepreview;

import androidx.compose.runtime.Composer;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

final class ComposeInvoker {
  private static final int PARAMS_PER_CHANGED_INT = 10;
  private static final int PARAMS_PER_DEFAULT_INT = 32;

  private ComposeInvoker() {}

  static Method findComposableMethod(Class<?> clazz, String functionName) {
    Method best = null;
    for (Method method : clazz.getDeclaredMethods()) {
      if (!method.getName().equals(functionName)) continue;
      Class<?>[] types = method.getParameterTypes();
      int composerIndex = composerIndex(types);
      if (composerIndex < 0) continue;
      boolean valid = true;
      for (int i = composerIndex + 1; i < types.length; i++) {
        if (types[i] != int.class && types[i] != Integer.class) {
          valid = false;
          break;
        }
      }
      if (!valid) continue;
      if (best == null || method.getParameterCount() < best.getParameterCount()) {
        best = method;
      }
    }
    if (best != null) best.setAccessible(true);
    return best;
  }

  static void invoke(Class<?> clazz, Method method, Composer composer) throws Throwable {
    Class<?>[] types = method.getParameterTypes();
    int composerIndex = composerIndex(types);
    if (composerIndex < 0) {
      throw new IllegalStateException("Composable method has no Composer parameter: " + method.getName());
    }
    Object target = null;
    if (!Modifier.isStatic(method.getModifiers())) {
      target = resolveInstance(clazz);
    }
    int realParams = composerIndex;
    Object[] args = new Object[types.length];
    for (int i = 0; i < realParams; i++) {
      args[i] = defaultValue(types[i]);
    }
    args[composerIndex] = composer;

    int changedInts = realParams == 0 ? 1 : (int) Math.ceil(realParams / (double) PARAMS_PER_CHANGED_INT);
    int changedStart = composerIndex + 1;
    int changedEnd = Math.min(changedStart + changedInts, types.length);
    for (int i = changedStart; i < changedEnd; i++) {
      args[i] = 0;
    }
    for (int i = changedEnd; i < types.length; i++) {
      args[i] = -1;
    }

    try {
      method.invoke(target, args);
    } catch (InvocationTargetException e) {
      Throwable cause = e.getTargetException();
      throw cause != null ? cause : e;
    }
  }

  private static Object resolveInstance(Class<?> clazz) throws Throwable {
    try {
      Field instance = clazz.getDeclaredField("INSTANCE");
      if (Modifier.isStatic(instance.getModifiers()) && clazz.isAssignableFrom(instance.getType())) {
        instance.setAccessible(true);
        Object value = instance.get(null);
        if (value != null) return value;
      }
    } catch (NoSuchFieldException ignored) {
    }
    try {
      Constructor<?> ctor = clazz.getDeclaredConstructor();
      ctor.setAccessible(true);
      return ctor.newInstance();
    } catch (InvocationTargetException e) {
      Throwable cause = e.getTargetException();
      throw cause != null ? cause : e;
    }
  }

  private static int composerIndex(Class<?>[] types) {
    for (int i = 0; i < types.length; i++) {
      if (types[i].getName().equals("androidx.compose.runtime.Composer")) return i;
    }
    return -1;
  }

  private static Object defaultValue(Class<?> type) {
    if (!type.isPrimitive()) return null;
    if (type == int.class) return 0;
    if (type == boolean.class) return false;
    if (type == float.class) return 0f;
    if (type == double.class) return 0d;
    if (type == long.class) return 0L;
    if (type == byte.class) return (byte) 0;
    if (type == short.class) return (short) 0;
    if (type == char.class) return '\0';
    return null;
  }
}
