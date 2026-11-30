var clazz = Class.forName("FunnyProgram");
var method = clazz.getMethod("main", int[].class, int.class, int.class);

int[] input = new int[] {3, 4};

Object result = method.invoke(null, input, 1, 10);

System.out.println("RESULT = " + result);
System.out.println("EXPECTED RESULT = 10");

System.out.println("ORIGINAL ARRAY[1] = " + input[1]);
System.out.println("EXPECTED ORIGINAL ARRAY[1] = 4");

boolean passed = result.equals(10) && input[1] == 4;

System.out.println("ARRAY RETURN TEST = " + (passed ? "PASSED" : "FAILED"));

if (!passed) {
    throw new AssertionError("Array return test failed");
}

/exit