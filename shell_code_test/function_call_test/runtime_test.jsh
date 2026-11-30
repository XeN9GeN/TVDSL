Object actual = Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, 5);
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("11")) {
    throw new AssertionError("Expected 11 but got " + actual);
}
/exit