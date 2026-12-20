
package JVM;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public final class FunnyProgramRunner {

    private static final String PROGRAM_CLASS_NAME = "FunnyProgram";
    private static final String ARRAY_CLASS_NAME = "ImmutableIntArray";

    private FunnyProgramRunner() {
    }

    public static String run(
            Path outputDirectory,
            Path runtimeJar,
            String entry,
            List<String> arguments
    ) throws Exception {

        Objects.requireNonNull(outputDirectory);
        Objects.requireNonNull(runtimeJar);
        Objects.requireNonNull(arguments);

        Path output = outputDirectory.toAbsolutePath().normalize();
        Path runtime = runtimeJar.toAbsolutePath().normalize();

        Path classFile = output.resolve(PROGRAM_CLASS_NAME + ".class");

        if (!Files.isDirectory(output)) {
            throw new IllegalArgumentException("Каталог не найден: " + output);
        }

        if (!Files.isRegularFile(classFile)) {
            throw new IllegalArgumentException("FunnyProgram.class не найден: " + classFile);
        }

        if (!Files.isRegularFile(runtime)) {
            throw new IllegalArgumentException("Runtime JAR не найден: " + runtime);
        }

        if (entry == null || entry.isBlank()) {
            throw new IllegalArgumentException("Имя функции не должно быть пустым");
        }

        URL[] classPath = {output.toUri().toURL(), runtime.toUri().toURL()};

        try (URLClassLoader classLoader = new URLClassLoader(classPath, ClassLoader.getPlatformClassLoader())) {

            Class<?> programClass = Class.forName(PROGRAM_CLASS_NAME, true, classLoader);
            Class<?> immutableArrayClass = Class.forName(ARRAY_CLASS_NAME, true, classLoader);

            Method method = findEntryMethod(programClass, entry, arguments.size());

            Object[] invocationArguments = convertArguments(method.getParameterTypes(), arguments, immutableArrayClass);

            Object result;

            try {
                result = method.invoke(null, invocationArguments);
            }
            catch (InvocationTargetException exception) {
                Throwable cause = exception.getCause();

                if (cause instanceof Exception e) {
                    throw e;
                }

                if (cause instanceof Error e) {
                    throw e;
                }

                throw new RuntimeException(cause);
            }

            return formatResult(result, method.getReturnType(), immutableArrayClass);
        }
    }

    private static Method findEntryMethod(Class<?> programClass, String entry, int argumentCount) throws NoSuchMethodException {
        Method match = null;

        for (Method method : programClass.getDeclaredMethods()) {

            if (!method.getName().equals(entry) || !Modifier.isPublic(method.getModifiers()) || !Modifier.isStatic(method.getModifiers())
                    || method.getParameterCount() != argumentCount) {
                continue;
            }

            if (match != null) {
                throw new IllegalArgumentException("Несколько подходящих функций: " + entry);
            }

            match = method;
        }

        if (match == null) {
            throw new NoSuchMethodException("Функция '" + entry + "' с " + argumentCount + " аргументами не найдена");
        }

        return match;
    }

    private static Object[] convertArguments(Class<?>[] parameterTypes, List<String> arguments,
            Class<?> immutableArrayClass) throws Exception {

        Object[] converted = new Object[parameterTypes.length];

        for (int i = 0; i < parameterTypes.length; i++) {

            String argument = arguments.get(i);

            if (argument == null) {
                throw new IllegalArgumentException("Аргумент " + (i + 1) + " равен null");
            }

            Class<?> type = parameterTypes[i];

            if (type == int.class) {
                try {
                    converted[i] = Integer.parseInt(argument.trim());
                }
                catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Аргумент " + (i + 1) + " должен быть int: " + argument, e);
                }

            }
            else if (type == immutableArrayClass) {

                int[] values = parseIntArray(argument, i + 1);

                Method factory = immutableArrayClass.getMethod("of", int[].class);

                converted[i] = factory.invoke(null, (Object) values);

            }
            else {
                throw new IllegalArgumentException("Неподдерживаемый тип параметра: " + type.getTypeName());
            }
        }

        return converted;
    }

    private static int[] parseIntArray(String argument,int argumentNumber) {
        String value = argument.trim();

        if (value.length() < 2 || value.charAt(0) != '[' || value.charAt(value.length() - 1) != ']') {

            throw new IllegalArgumentException("Массив должен иметь формат [1,2,3]: " + argument);
        }

        String contents = value.substring(1, value.length() - 1).trim();

        if (contents.isEmpty()) {
            return new int[0];
        }

        String[] parts = contents.split(",", -1);
        int[] values = new int[parts.length];

        for (int i = 0; i < parts.length; i++) {
            try {
                values[i] = Integer.parseInt(parts[i].trim());
            }
            catch (NumberFormatException e) {
                throw new IllegalArgumentException("Некорректное число в аргументе массива " + argumentNumber + ": " + parts[i], e);
            }
        }
        return values;
    }

    private static String formatResult(Object result, Class<?> returnType, Class<?> immutableArrayClass) throws Exception {
        if (returnType == void.class) {
            return "void";
        }

        if (returnType == int.class) {
            return String.valueOf(result);
        }

        if (returnType == int[].class) {
            return Arrays.toString((int[]) result);
        }

        if (immutableArrayClass.isInstance(result)) {
            Method lengthMethod = immutableArrayClass.getMethod("length");

            Method getMethod = immutableArrayClass.getMethod("get", int.class);

            int length = ((Number) lengthMethod.invoke(result)).intValue();

            int[] values = new int[length];

            for (int i = 0; i < length; i++) {
                values[i] = ((Number) getMethod.invoke(result, i)).intValue();
            }

            return Arrays.toString(values);
        }

        throw new IllegalStateException("Неподдерживаемый тип результата: " + returnType.getTypeName());
    }
}