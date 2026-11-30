Object actual = Class.forName("FunnyProgram").getMethod("main", int.class, int.class).invoke(null, 2, 3);
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("1")) {
    throw new AssertionError("Expected 1 but got " + actual);
}
/exit