package com.shitianyaa.nagramx.videotimer;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 宿主对象与类反射调用边界。
 */
final class HostBridge {
    private static final Object INVOCATION_FAILED = new Object();

    public interface MethodPredicate {
        boolean test(Method method);
    }

    public interface Logger {
        void log(String message, Throwable throwable);
    }

    private final ClassLoader classLoader;
    private final Logger logger;
    private volatile Map<String, String> classNames = Collections.emptyMap();
    private volatile Map<String, List<String>> fieldAliases = Collections.emptyMap();
    private volatile Map<String, List<Method>> methodAliases = Collections.emptyMap();

    HostBridge(ClassLoader classLoader, Logger logger) {
        this.classLoader = classLoader;
        this.logger = logger != null ? logger : (msg, t) -> {};
    }

    Class<?> loadClass(String name) {
        try {
            return Class.forName(classNames.getOrDefault(name, name), false, classLoader);
        } catch (ClassNotFoundException e) {
            return null;
        } catch (Throwable t) {
            logger.log("加载类 " + name + " 失败", t);
            return null;
        }
    }

    void bindClasses(Map<String, String> names) {
        classNames = names != null
                ? Collections.unmodifiableMap(new HashMap<>(names))
                : Collections.emptyMap();
    }

    void bindMemberAliases(NagramNames aliases) {
        fieldAliases = aliases == null ? Collections.emptyMap() : aliases.fields;
        methodAliases = aliases == null ? Collections.emptyMap() : aliases.resolveMethods(this);
    }

    static String aliasKey(String className, char kind, String logicalName) {
        return className + '#' + kind + '#' + logicalName;
    }

    static String methodArityAliasKey(String className, int parameterCount, String logicalName) {
        return className + "#M" + parameterCount + '#' + logicalName;
    }

    String resolveClassName(String logicalName) {
        return classNames.getOrDefault(logicalName, logicalName);
    }

    void report(String message, Throwable failure) {
        logger.log(message, failure);
    }

    Method findMethod(Class<?> type, String name, int parameterCount, MethodPredicate predicate) {
        List<Method> found = collectMethods(type, name, parameterCount, predicate, true);
        return found.isEmpty() ? null : found.get(0);
    }

    List<Method> findMethods(Class<?> type, String name, int parameterCount, MethodPredicate predicate) {
        return collectMethods(type, name, parameterCount, predicate, false);
    }

    private List<Method> collectMethods(
            Class<?> type,
            String name,
            int parameterCount,
            MethodPredicate predicate,
            boolean firstOnly
    ) {
        if (type == null || name == null) return Collections.emptyList();
        List<Method> out = new ArrayList<>();
        List<Method> bound = boundMethods(type, name, parameterCount);
        if (!bound.isEmpty()) {
            for (Method method : bound) {
                if (predicate == null || predicate.test(method)) out.add(method);
            }
            if (firstOnly && out.size() > 1) {
                logger.log("Nagram DexKit 方法绑定不唯一：" + type.getName() + "." + name, null);
                return Collections.emptyList();
            }
            return out;
        }
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            Method[] methods;
            try {
                methods = current.getDeclaredMethods();
            } catch (Throwable t) {
                logger.log("枚举 " + current.getName() + "." + name + " 方法失败", t);
                continue;
            }
            for (Method m : methods) {
                if (m.getName().equals(name) &&
                        (parameterCount < 0 || m.getParameterTypes().length == parameterCount) &&
                        (predicate == null || predicate.test(m))) {
                    makeAccessible(m);
                    out.add(m);
                    if (firstOnly) return out;
                }
            }
        }
        return out;
    }

    private List<Method> boundMethods(Class<?> type, String name, int parameterCount) {
        if (methodAliases.isEmpty()) return Collections.emptyList();
        Set<Method> found = new LinkedHashSet<>();
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            String key = parameterCount < 0 ? aliasKey(current.getName(), 'M', name)
                    : methodArityAliasKey(current.getName(), parameterCount, name);
            List<Method> candidates = methodAliases.get(key);
            if (candidates != null) {
                for (Method method : candidates) {
                    if (method.getDeclaringClass().isAssignableFrom(type)) found.add(method);
                }
            }
        }
        return new ArrayList<>(found);
    }

    private List<String> fieldCandidateNames(String ownerClassName, String logicalName) {
        Set<String> names = new LinkedHashSet<>();
        addAliasCandidates(names, aliasKey(ownerClassName, 'F', logicalName));
        names.add(logicalName);
        return new ArrayList<>(names);
    }

    private void addAliasCandidates(Set<String> target, String key) {
        List<String> aliased = fieldAliases.get(key);
        if (aliased != null) {
            target.addAll(aliased);
        }
    }

    Method findMethod(Class<?> type, String name, int parameterCount) {
        return findMethod(type, name, parameterCount, null);
    }

    Method findMethod(Class<?> type, String name) {
        return findMethod(type, name, 0, null);
    }

    /**
     * 名字优先，形状回退。
     *
     * <p>原版 NagramX 保留成员名，直接按名命中；被 R8 改名（或成员被内联后
     * 只剩同形状的其它方法）时，退化为按形状谓词定位，且仅当候选唯一才采用。</p>
     */
    Method findMethodOrShape(Class<?> type, String name, int parameterCount, MethodPredicate shape) {
        Method byName = findMethod(type, name, parameterCount, shape);
        if (byName != null || !boundMethods(type, name, parameterCount).isEmpty()) return byName;
        return findUniqueByShape(type, name, shape);
    }

    /** 忽略方法名枚举全部候选（含父类）。 */
    List<Method> findMethodsByShape(Class<?> type, MethodPredicate predicate) {
        List<Method> out = new ArrayList<>();
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            Method[] methods;
            try {
                methods = current.getDeclaredMethods();
            } catch (Throwable t) {
                logger.log("枚举 " + current.getName() + " 方法失败", t);
                continue;
            }
            for (Method m : methods) {
                if (predicate == null || predicate.test(m)) {
                    out.add(m);
                }
            }
        }
        return out;
    }

    /** 忽略方法名，仅当候选唯一时采用；候选不唯一时记录歧义并返回 null，不做猜测。 */
    Method findUniqueByShape(Class<?> type, String label, MethodPredicate shape) {
        if (type == null || shape == null) return null;
        List<Method> hits = findMethodsByShape(type, shape);
        if (hits.size() == 1) {
            Method method = hits.get(0);
            makeAccessible(method);
            return method;
        }
        if (hits.size() > 1) {
            StringBuilder sb = new StringBuilder();
            int shown = Math.min(hits.size(), 6);
            for (int i = 0; i < shown; i++) {
                Method method = hits.get(i);
                if (sb.length() > 0) sb.append(", ");
                sb.append(method.getName()).append(descriptorOf(method));
            }
            if (hits.size() > shown) sb.append(", ...");
            logger.log("形状定位 " + type.getName() + "." + label + " 命中 " + hits.size()
                    + " 个候选，放弃：" + sb, null);
        }
        return null;
    }

    /** 按字段类型查找（用于被 R8 搬到默认包的内部类型做锚点）。 */
    Field findFieldByType(Class<?> type, Class<?> fieldType) {
        if (type == null || fieldType == null) return null;
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                for (Field f : current.getDeclaredFields()) {
                    if (f.getType() == fieldType) {
                        makeAccessible(f);
                        return f;
                    }
                }
            } catch (Throwable t) {
                logger.log("枚举 " + current.getName() + " 字段失败", t);
            }
        }
        return null;
    }

    static String descriptorOf(Method method) {        if (method == null) return "<null>";
        StringBuilder sb = new StringBuilder("(");
        for (Class<?> p : method.getParameterTypes()) {
            sb.append(p.getSimpleName()).append(',');
        }
        sb.append(")->").append(method.getReturnType().getSimpleName());
        return sb.toString();
    }

    Method findMethod(Class<?> type, String name, Class<?>... parameterTypes) {
        int count = parameterTypes != null ? parameterTypes.length : 0;
        return findMethod(type, name, count, m -> {
            Class<?>[] types = m.getParameterTypes();
            if (types.length != count) return false;
            for (int i = 0; i < count; i++) {
                if (!types[i].equals(parameterTypes[i])) return false;
            }
            return true;
        });
    }

    /** DexKit binds a complete DEX prototype, including the return type of bridge methods. */
    Method findDeclaredMethod(Class<?> owner, String name, List<String> paramTypeNames, String returnType) {
        if (owner == null) return null;
        try {
            Method found = null;
            for (Method method : owner.getDeclaredMethods()) {
                if (!method.getName().equals(name) || !method.getReturnType().getName().equals(returnType)
                        || !matchesTypes(method.getParameterTypes(), paramTypeNames)) continue;
                if (found != null) {
                    logger.log("DexKit 方法描述不唯一：" + owner.getName() + "." + name + paramTypeNames, null);
                    return null;
                }
                found = method;
            }
            if (found != null) makeAccessible(found);
            return found;
        } catch (LinkageError | SecurityException e) {
            logger.log("读取 DexKit 方法失败：" + owner.getName() + "." + name, e);
            return null;
        }
    }

    private static boolean matchesTypes(Class<?>[] actual, List<String> names) {
        if (actual.length != names.size()) return false;
        for (int i = 0; i < actual.length; i++) {
            if (!actual[i].getName().equals(names.get(i))) return false;
        }
        return true;
    }

    /** 读取字段值，字段为 null 时返回 null。 */
    Object getFieldOrDefault(Object instance, Field field, Object fallback) {
        if (instance == null || field == null) return fallback;
        Object value = getField(instance, field);
        return value != null ? value : fallback;
    }

    Field findField(Class<?> type, String name) {
        return findField(type, name, null);
    }

    Field findField(Class<?> type, String name, String expectedTypeName) {
        if (type == null || name == null) return null;
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            for (String candidate : fieldCandidateNames(current.getName(), name)) {
                try {
                    Field f = current.getDeclaredField(candidate);
                    if (expectedTypeName != null && !f.getType().getName().equals(expectedTypeName)) {
                        continue;
                    }
                    makeAccessible(f);
                    return f;
                } catch (NoSuchFieldException ignored) {
                    continue;
                } catch (Throwable t) {
                    logger.log("查找 " + current.getName() + "." + name + " 字段失败", t);
                    return null;
                }
            }
        }
        return null;
    }

    Object newInstance(Class<?> type, Object... args) {
        if (type == null) return null;
        Constructor<?> constructor = findConstructor(type, args);
        return newInstanceWithConstructor(type, constructor, args);
    }

    Object newInstance(String className, Object... args) {
        return newInstance(loadClass(className), args);
    }

    /** 参数按类型自动重排后实例化对象（适配 R8 参数顺序重排）。 */
    Object newInstanceAdaptive(Class<?> type, Object... args) {
        if (type == null) return null;
        Constructor<?> exact = findConstructor(type, args);
        if (exact != null) return newInstanceWithConstructor(type, exact, args);
        int length = args != null ? args.length : 0;
        try {
            for (Constructor<?> ctor : type.getDeclaredConstructors()) {
                Class<?>[] paramTypes = ctor.getParameterTypes();
                if (paramTypes.length != length) continue;
                Object[] aligned = alignArgs(paramTypes, args);
                if (aligned != null) {
                    return newInstanceWithConstructor(type, ctor, aligned);
                }
            }
        } catch (Throwable t) {
            logger.log("自适应枚举 " + type.getName() + " 构造方法失败", t);
        }
        return null;
    }

    Object newInstanceAdaptive(String className, Object... args) {
        return newInstanceAdaptive(loadClass(className), args);
    }

    private Object newInstanceWithConstructor(Class<?> type, Constructor<?> constructor, Object[] args) {
        if (constructor == null) return null;
        try {
            makeAccessible(constructor);
            return constructor.newInstance(args);
        } catch (Throwable t) {
            Throwable cause = (t instanceof InvocationTargetException)
                    ? ((InvocationTargetException) t).getTargetException()
                    : t;
            logger.log("实例化 " + type.getName() + " 失败", cause);
            return null;
        }
    }

    boolean setStaticField(Class<?> type, String name, Object value) {
        Field field = findField(type, name);
        if (field == null) return false;
        try {
            field.set(null, value);
            return true;
        } catch (Throwable t) {
            logger.log("写入静态字段 " + field.getDeclaringClass().getName() + "." + field.getName() + " 失败", t);
            return false;
        }
    }

    Object getField(Object instance, String name) {
        if (instance == null) return null;
        Field field = findField(instance.getClass(), name);
        return getField(instance, field);
    }

    Object getField(Object instance, Field field) {
        if (instance == null || field == null) return null;
        try {
            return field.get(instance);
        } catch (Throwable t) {
            logger.log("读取字段 " + field.getDeclaringClass().getName() + "." + field.getName() + " 失败", t);
            return null;
        }
    }

    boolean setField(Object instance, String name, Object value) {
        if (instance == null) return false;
        Field field = findField(instance.getClass(), name);
        return setField(instance, field, value);
    }

    boolean setField(Object instance, Field field, Object value) {
        if (instance == null || field == null) return false;
        try {
            field.set(instance, value);
            return true;
        } catch (Throwable t) {
            logger.log("写入字段 " + field.getName() + " 失败", t);
            return false;
        }
    }

    Object getStaticField(Class<?> type, String name) {
        Field field = findField(type, name);
        return getStaticField(field);
    }

    Object getStaticField(Field field) {
        if (field == null) return null;
        try {
            return field.get(null);
        } catch (Throwable t) {
            logger.log("读取静态字段 " + field.getDeclaringClass().getName() + "." + field.getName() + " 失败", t);
            return null;
        }
    }

    Object invoke(Object instance, Method method, Object... args) {
        return invokeOrDefault(instance, method, null, args);
    }

    boolean invokeVoid(Object instance, Method method, Object... args) {
        return invokeOrDefault(instance, method, INVOCATION_FAILED, args) != INVOCATION_FAILED;
    }

    private Object invokeOrDefault(Object instance, Method method, Object fallback, Object[] args) {
        if (method == null) return fallback;
        try {
            makeAccessible(method);
            return method.invoke(instance, args);
        } catch (Throwable t) {
            Throwable cause = (t instanceof InvocationTargetException)
                    ? ((InvocationTargetException) t).getTargetException()
                    : t;
            logger.log("调用 " + method.getDeclaringClass().getName() + "." + method.getName() + " 失败", cause);
            return fallback;
        }
    }

    Object invokeNamed(Object instance, String name, Object... args) {
        if (instance == null) return null;
        Method method = findCompatibleMethod(instance.getClass(), name, args);
        if (method == null) return null;
        return invoke(instance, method, args);
    }

    Object invokeStatic(Class<?> type, String name, Object... args) {
        Method method = findCompatibleMethod(type, name, args);
        if (method == null) return null;
        return invoke(null, method, args);
    }

    /** 支持参数按类型重排的实例方法调用（优先精确匹配，不匹配时按唯一类型重排）。 */
    Object invokeAdaptive(Object instance, String name, Object... args) {
        if (instance == null) return null;
        return invokeAdaptiveInternal(instance.getClass(), instance, name, args);
    }

    /** 支持参数按类型重排的静态方法调用。 */
    Object invokeStaticAdaptive(Class<?> type, String name, Object... args) {
        if (type == null) return null;
        return invokeAdaptiveInternal(type, null, name, args);
    }

    private Object invokeAdaptiveInternal(Class<?> targetType, Object instance, String name, Object[] args) {
        Method exact = findCompatibleMethod(targetType, name, args);
        if (exact != null) return invoke(instance, exact, args);
        int length = args != null ? args.length : 0;
        boolean requireUnique = !boundMethods(targetType, name, length).isEmpty();
        Method selected = null;
        Object[] selectedArgs = null;
        for (Method candidate : findMethods(targetType, name, length, null)) {
            Object[] aligned = alignArgs(candidate.getParameterTypes(), args);
            if (aligned == null) continue;
            if (!requireUnique) return invoke(instance, candidate, aligned);
            if (selected != null) return null;
            selected = candidate;
            selectedArgs = aligned;
        }
        return selected == null ? null : invoke(instance, selected, selectedArgs);
    }

    boolean hasMethod(Class<?> type, String name, int parameterCount) {
        return findMethod(type, name, parameterCount, null) != null;
    }

    private Method findCompatibleMethod(Class<?> type, String name, Object[] args) {
        int length = args != null ? args.length : 0;
        return findMethod(type, name, length, method -> canAssignAll(method.getParameterTypes(), args));
    }

    private Constructor<?> findConstructor(Class<?> type, Object[] args) {
        int length = args != null ? args.length : 0;
        try {
            for (Constructor<?> ctor : type.getDeclaredConstructors()) {
                Class<?>[] parameterTypes = ctor.getParameterTypes();
                if (parameterTypes.length == length && canAssignAll(parameterTypes, args)) {
                    return ctor;
                }
            }
        } catch (Throwable t) {
            logger.log("枚举 " + type.getName() + " 构造方法失败", t);
        }
        return null;
    }

    private boolean canAssignAll(Class<?>[] parameterTypes, Object[] args) {
        int length = parameterTypes.length;
        int argCount = args != null ? args.length : 0;
        if (length != argCount) return false;
        for (int i = 0; i < length; i++) {
            Object arg = args[i];
            Class<?> param = parameterTypes[i];
            if (arg == null) {
                if (param.isPrimitive()) return false;
            } else if (!box(param).isAssignableFrom(arg.getClass())) {
                return false;
            }
        }
        return true;
    }

    Object[] alignArgs(Class<?>[] parameterTypes, Object[] args) {
        int length = parameterTypes.length;
        int argCount = args != null ? args.length : 0;
        if (length != argCount) return null;
        if (canAssignAll(parameterTypes, args)) return args;
        if (length == 0) return args;

        Object[] out = new Object[length];
        boolean[] filled = new boolean[length];
        boolean[] used = new boolean[length];

        // 阶段1：精确匹配非 null 参数类型，防止父类参数抢占子类实参槽位
        for (int p = 0; p < length; p++) {
            Class<?> boxed = box(parameterTypes[p]);
            for (int a = 0; a < length; a++) {
                if (!used[a] && args[a] != null && boxed.equals(args[a].getClass())) {
                    out[p] = args[a];
                    filled[p] = true;
                    used[a] = true;
                    break;
                }
            }
        }
        // 阶段2：按可赋值兼容匹配剩余非 null 参数，同类型相对顺序保持不变
        for (int p = 0; p < length; p++) {
            if (filled[p]) continue;
            Class<?> boxed = box(parameterTypes[p]);
            for (int a = 0; a < length; a++) {
                if (!used[a] && args[a] != null && boxed.isAssignableFrom(args[a].getClass())) {
                    out[p] = args[a];
                    filled[p] = true;
                    used[a] = true;
                    break;
                }
            }
        }
        // 阶段3：将剩余 null 参数填入未占用的非原始类型参数位
        for (int p = 0; p < length; p++) {
            if (filled[p]) continue;
            if (parameterTypes[p].isPrimitive()) return null;
            int nullIndex = -1;
            for (int a = 0; a < length; a++) {
                if (!used[a] && args[a] == null) {
                    nullIndex = a;
                    break;
                }
            }
            if (nullIndex < 0) return null;
            out[p] = null;
            filled[p] = true;
            used[nullIndex] = true;
        }
        return out;
    }

    private void makeAccessible(Object member) {
        try {
            if (member instanceof Method) {
                ((Method) member).setAccessible(true);
            } else if (member instanceof Field) {
                ((Field) member).setAccessible(true);
            } else if (member instanceof Constructor<?>) {
                ((Constructor<?>) member).setAccessible(true);
            }
        } catch (Throwable t) {
            logger.log("设置反射访问权限失败", t);
        }
    }

    private Class<?> box(Class<?> type) {
        if (type == boolean.class) return Boolean.class;
        if (type == byte.class) return Byte.class;
        if (type == char.class) return Character.class;
        if (type == short.class) return Short.class;
        if (type == int.class) return Integer.class;
        if (type == long.class) return Long.class;
        if (type == float.class) return Float.class;
        if (type == double.class) return Double.class;
        return type;
    }
}
