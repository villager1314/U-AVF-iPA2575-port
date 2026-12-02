package com.example.winavf;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

final class AvfCompat {
    private AvfCompat() {}

    /** Applies OS metadata if the device exposes this builder method. */
    static void setOsNameIfAvailable(Object builder, String osName) throws ReflectiveOperationException {
        final Method method;
        try {
            method = builder.getClass().getMethod("setOsName", String.class);
        } catch (NoSuchMethodException unavailable) {
            return;
        }
        try {
            method.invoke(builder, osName);
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof RuntimeException exception) throw exception;
            if (cause instanceof Error error) throw error;
            throw failure;
        }
    }
}
