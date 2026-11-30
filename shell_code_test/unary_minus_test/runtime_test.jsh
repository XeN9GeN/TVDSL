Object actual = Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, 3);
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("7")) {
    throw new AssertionError("Expected 7 but got " + actual);
}
/exit