Object actual = Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, 6);
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("12")) {
    throw new AssertionError("Expected 12 but got " + actual);
}
/exit