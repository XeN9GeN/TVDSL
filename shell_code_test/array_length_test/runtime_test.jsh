Object actual = Class.forName("FunnyProgram").getMethod("main", int[].class).invoke(null, (Object) new int[] {2, 4, 6});
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("3")) {
    throw new AssertionError("Expected 3 but got " + actual);
}
/exit