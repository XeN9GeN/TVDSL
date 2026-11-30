Object actual = Class.forName("FunnyProgram").getMethod("main", int[].class, int.class).invoke(null, (Object) new int[] {-2, 1, -3, 4, -1, 2, 1, -5, 4}, 9);
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("6")) {
    throw new AssertionError("Expected 6 but got " + actual);
}
/exit