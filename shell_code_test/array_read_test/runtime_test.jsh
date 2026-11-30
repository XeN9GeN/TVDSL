Object actual = Class.forName("FunnyProgram").getMethod("main", int[].class, int.class).invoke(null, (Object) new int[] {4, 7, 9}, 1);
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("7")) {
    throw new AssertionError("Expected 7 but got " + actual);
}
/exit