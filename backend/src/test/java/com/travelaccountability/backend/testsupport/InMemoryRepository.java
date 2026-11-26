package com.travelaccountability.backend.testsupport;

import jakarta.persistence.PrePersist;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Minimal in-memory stand-in for a Spring Data repository, used ONLY by API tests so the HTTP,
 * security and orchestration layers can be exercised without a MySQL server. It supports the CRUD
 * methods plus derived {@code findBy / existsBy / deleteBy} queries made of {@code And}-joined
 * property paths (for example {@code findByIdAndUserId}); {@code OrderBy} clauses are ignored.
 * It does NOT validate mappings, constraints or cascades: that remains the job of the opt-in
 * MySQL test.
 */
public final class InMemoryRepository implements InvocationHandler {

	private final Map<Long, Object> store = new ConcurrentSkipListMap<>();
	private final AtomicLong sequence = new AtomicLong();

	private InMemoryRepository() {
	}

	@SuppressWarnings("unchecked")
	public static <R> R create(Class<R> repositoryInterface) {
		return (R) Proxy.newProxyInstance(repositoryInterface.getClassLoader(), new Class<?>[] { repositoryInterface },
				new InMemoryRepository());
	}

	@Override
	public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
		String name = method.getName();
		switch (name) {
			case "save", "saveAndFlush" -> {
				return save(args[0]);
			}
			case "saveAll" -> {
				List<Object> saved = new ArrayList<>();
				for (Object o : (Iterable<?>) args[0]) {
					saved.add(save(o));
				}
				return saved;
			}
			case "findById" -> {
				return Optional.ofNullable(store.get((Long) args[0]));
			}
			case "existsById" -> {
				return store.containsKey((Long) args[0]);
			}
			case "findAll" -> {
				return new ArrayList<>(store.values());
			}
			case "count" -> {
				return (long) store.size();
			}
			case "deleteById" -> {
				store.remove((Long) args[0]);
				return null;
			}
			case "delete" -> {
				store.remove(idOf(args[0]));
				return null;
			}
			case "deleteAll" -> {
				store.clear();
				return null;
			}
			case "flush" -> {
				return null;
			}
			case "toString" -> {
				return "InMemoryRepository" + store.keySet();
			}
			case "hashCode" -> {
				return System.identityHashCode(proxy);
			}
			case "equals" -> {
				return proxy == args[0];
			}
			default -> {
				return derived(method, args);
			}
		}
	}

	private Object save(Object entity) throws Exception {
		Long id = idOf(entity);
		if (id == null) {
			id = sequence.incrementAndGet();
			Field f = idField(entity.getClass());
			f.setAccessible(true);
			f.set(entity, id);
			for (Method m : entity.getClass().getDeclaredMethods()) {
				if (m.isAnnotationPresent(PrePersist.class)) {
					m.setAccessible(true);
					m.invoke(entity);
				}
			}
		}
		store.put(id, entity);
		return entity;
	}

	private Object derived(Method method, Object[] args) throws Exception {
		String name = method.getName();
		String prefix = name.startsWith("findBy") ? "findBy" : name.startsWith("existsBy") ? "existsBy"
				: name.startsWith("deleteBy") ? "deleteBy" : null;
		if (prefix == null) {
			throw new UnsupportedOperationException("InMemoryRepository does not support " + name);
		}
		String criteria = name.substring(prefix.length());
		int order = criteria.indexOf("OrderBy");
		if (order >= 0) {
			criteria = criteria.substring(0, order);
		}
		String[] properties = criteria.split("And");
		List<Object> matches = new ArrayList<>();
		for (Object entity : store.values()) {
			boolean all = true;
			for (int i = 0; i < properties.length; i++) {
				if (!Objects.equals(resolve(entity, camelTokens(properties[i])), args[i])) {
					all = false;
					break;
				}
			}
			if (all) {
				matches.add(entity);
			}
		}
		switch (prefix) {
			case "existsBy" -> {
				return !matches.isEmpty();
			}
			case "deleteBy" -> {
				matches.forEach(e -> store.remove(idOf(e)));
				return null;
			}
			default -> {
				Class<?> returnType = method.getReturnType();
				if (Optional.class.isAssignableFrom(returnType)) {
					return matches.stream().findFirst();
				}
				if (Collection.class.isAssignableFrom(returnType)) {
					return matches;
				}
				return matches.isEmpty() ? null : matches.getFirst();
			}
		}
	}

	private static List<String> camelTokens(String property) {
		List<String> tokens = new ArrayList<>();
		for (String t : property.split("(?=[A-Z])")) {
			if (!t.isEmpty()) {
				tokens.add(t);
			}
		}
		return tokens;
	}

	/** Walks a property path such as [Prerequisite, Task, Id] by greedily matching getter names. */
	private static Object resolve(Object target, List<String> tokens) throws Exception {
		if (target == null || tokens.isEmpty()) {
			return target;
		}
		for (int k = 1; k <= tokens.size(); k++) {
			String property = String.join("", tokens.subList(0, k));
			Method getter = findGetter(target.getClass(), property);
			if (getter != null) {
				Object value = getter.invoke(target);
				return k == tokens.size() ? value : resolve(value, tokens.subList(k, tokens.size()));
			}
		}
		throw new IllegalArgumentException("Cannot resolve " + tokens + " on " + target.getClass());
	}

	private static Method findGetter(Class<?> type, String property) {
		for (String prefix : new String[] { "get", "is" }) {
			try {
				Method m = type.getMethod(prefix + property);
				m.setAccessible(true);
				return m;
			} catch (NoSuchMethodException e) {
				// try next
			}
		}
		return null;
	}

	private static Long idOf(Object entity) {
		try {
			Field f = idField(entity.getClass());
			f.setAccessible(true);
			return (Long) f.get(entity);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Field idField(Class<?> type) {
		try {
			return type.getDeclaredField("id");
		} catch (NoSuchFieldException e) {
			throw new IllegalStateException("Entity without id field: " + type, e);
		}
	}
}
