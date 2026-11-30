Object actual = Class.forName("FunnyProgram").getMethod("main", int.class, int.class).invoke(null, 1071, 462);
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("21")) {
    throw new AssertionError("Expected 21 but got " + actual);
}
/exit