package JVM;

public class JVMTypeMapper {

    public static String toDescriptor(String funnyType) {
        if (funnyType == null) {
            throw new IllegalArgumentException("Type cannot be null");
        }

        return switch (funnyType) {
            case "int" -> "I";
            case "int[]" -> "LImmutableIntArray;";
            default -> throw new IllegalArgumentException("Unsupported Funny type: " + funnyType);
        };
    }
}
