Object actual = Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, 6);
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("4")) {
    throw new AssertionError("Expected 4 but got " + actual);
}
/exit