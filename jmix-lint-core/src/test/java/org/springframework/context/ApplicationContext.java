package org.springframework.context;

/** Test stub with the same name as the real type. */
public interface ApplicationContext {
    <T> T getBean(Class<T> requiredType);
}
