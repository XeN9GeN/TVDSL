Object actual = Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, 5);
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("120")) {
    throw new AssertionError("Expected 120 but got " + actual);
}
/exit