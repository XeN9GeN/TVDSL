Object actual = java.util.Arrays.toString((int[]) Class.forName("FunnyProgram").getMethod("main", int[].class, int.class, int.class).invoke(null, (Object) new int[] {3, 4, 5}, 1, 10));
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("[3, 10, 5]")) {
    throw new AssertionError("Expected [3, 10, 5] but got " + actual);
}
/exit