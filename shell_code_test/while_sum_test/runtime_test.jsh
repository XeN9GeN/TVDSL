Object actual = Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, 5);
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("10")) {
    throw new AssertionError("Expected 10 but got " + actual);
}
/exit