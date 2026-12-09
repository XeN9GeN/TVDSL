String beforeOutcome;

try {
    Object value = Class.forName("FunnyProgramBefore").getMethod("main", int[].class, int.class, int.class).invoke(null, (Object) new int[] {5, 1, 7, 3, 9}, 5, 3);
    beforeOutcome = "RETURN:" + String.valueOf(value);
} catch (Throwable error) {
    Throwable cause = error;
    while (cause instanceof java.lang.reflect.InvocationTargetException
            && cause.getCause() != null) {
        cause = cause.getCause();
    }
    beforeOutcome = "THROW:" + cause.getClass().getName();
}

String afterOutcome;

try {
    Object value = Class.forName("FunnyProgram").getMethod("main", int[].class, int.class, int.class).invoke(null, (Object) new int[] {5, 1, 7, 3, 9}, 5, 3);
    afterOutcome = "RETURN:" + String.valueOf(value);
} catch (Throwable error) {
    Throwable cause = error;
    while (cause instanceof java.lang.reflect.InvocationTargetException
            && cause.getCause() != null) {
        cause = cause.getCause();
    }
    afterOutcome = "THROW:" + cause.getClass().getName();
}

if (!beforeOutcome.equals(afterOutcome)) {
    throw new AssertionError(
        "BEFORE/AFTER mismatch: " + beforeOutcome + " != " + afterOutcome
    );
}

if (!afterOutcome.equals("RETURN:71")) {
    throw new AssertionError(
        "Expected RETURN:71 but got " + afterOutcome
    );
}

System.out.println("BEFORE=" + beforeOutcome);
System.out.println("AFTER=" + afterOutcome);
System.out.println("RESULT=" + afterOutcome);
System.out.println("DIFF=PASS");

/exit