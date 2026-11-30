Object actual = Class.forName("FunnyProgram").getMethod("main", int.class, int.class).invoke(null, 3, 9);
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("6")) {
    throw new AssertionError("Expected 6 but got " + actual);
}
/exit