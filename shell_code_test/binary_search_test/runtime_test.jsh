Object actual = Class.forName("FunnyProgram").getMethod("main", int[].class, int.class, int.class).invoke(null, (Object) new int[] {1, 3, 5, 7, 9, 11, 13, 15}, 8, 11);
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("5")) {
    throw new AssertionError("Expected 5 but got " + actual);
}
/exit