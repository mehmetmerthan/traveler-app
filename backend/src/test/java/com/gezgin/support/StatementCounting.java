package com.gezgin.support;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Counts the JDBC statements the application prepares or creates (TESTING section 7, performance tests): import
 * {@link Config} into a test class, set {@link #STATEMENTS} to zero before the call and read it after. Same technique as
 * {@code VisitMapIT}.
 */
public final class StatementCounting {

    /** Statements prepared or created on the connections of the application since the last reset. */
    public static final AtomicInteger STATEMENTS = new AtomicInteger();

    private StatementCounting() {}

    @TestConfiguration
    public static class Config {
        @Bean
        static BeanPostProcessor statementCountingDataSource() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (bean instanceof DataSource dataSource && !Proxy.isProxyClass(bean.getClass())) {
                        return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {DataSource.class},
                                (proxy, method, args) -> {
                                    Object result = invoke(dataSource, method, args);
                                    return result instanceof Connection connection ? countingConnection(connection) : result;
                                });
                    }
                    return bean;
                }
            };
        }

        private static Connection countingConnection(Connection connection) {
            InvocationHandler handler = (proxy, method, args) -> {
                if (method.getName().equals("prepareStatement") || method.getName().equals("createStatement")) {
                    STATEMENTS.incrementAndGet();
                }
                return invoke(connection, method, args);
            };
            return (Connection) Proxy.newProxyInstance(StatementCounting.class.getClassLoader(),
                    new Class<?>[] {Connection.class}, handler);
        }

        private static Object invoke(Object target, java.lang.reflect.Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(target, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }
    }
}
