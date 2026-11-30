Object actual = Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, -8);
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("8")) {
    throw new AssertionError("Expected 8 but got " + actual);
}
/exit