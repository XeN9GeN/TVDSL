Object actual = Class.forName("FunnyProgram").getMethod("main", int[].class, int.class, int.class).invoke(null, (Object) new int[] {5, 1, 7, 3, 9}, 5, 3);
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("71")) {
    throw new AssertionError("Expected 71 but got " + actual);
}
/exit