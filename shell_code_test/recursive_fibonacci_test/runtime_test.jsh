Object actual = Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, 10);
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("55")) {
    throw new AssertionError("Expected 55 but got " + actual);
}
/exit