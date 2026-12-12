public class Program {
	static int adjust(int value) {
		int result = 0;
		result = doubleIfBig(value, result);
		return result;
	}

	private static int doubleIfBig(int value, int result) {
		if (value > 1) {
			result = value * 2;
		}
		return result;
	}

	public static void main(String[] args) {
		int result = adjust(2);
		if (result != 4) {
			throw new AssertionError(result);
		}
	}
}
