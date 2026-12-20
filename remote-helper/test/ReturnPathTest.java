package br.com.casatv.remote;

/** Replays the TV's source IDs without changing any channels on a real TV. */
public final class ReturnPathTest {
    private static final ReturnPath path = new ReturnPath();
    private static int checks;

    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("case " + (checks + 1));
        checks++;
    }

    private static int menu(int current, int previous) {
        path.reset();
        path.window(ReturnPath.HOME, ReturnPath.HOME + ".MainActivity");
        int token = path.token();
        path.remember(token, current, previous);
        return token;
    }

    private static void tv() {
        path.window(ReturnPath.TV, ReturnPath.ACTIVITY);
    }

    public static void main(String[] args) {
        int token = menu(13, 21);
        tv();
        tv();
        check(path.consume(token, 0, 21, true));
        tv();
        check(!path.consume(token, 0, 21, true)); // no loop
        token = menu(21, 13);
        tv();
        check(path.consume(token, 0, 21, true));
        for (int actual : new int[]{-1, 1, 2, 3, 4, 5, 13, 21}) {
            token = menu(13, 21);
            tv();
            check(!path.consume(token, actual, 21, true));
        }
        for (int previous : new int[]{-1, 0, 1, 2, 3, 4, 5, 13}) {
            token = menu(13, previous);
            tv();
            check(!path.consume(token, 0, 21, true));
        }
        token = menu(13, 21);
        tv();
        check(!path.consume(token, 0, 0, true));
        token = menu(13, 21);
        tv();
        check(!path.consume(token, 0, 21, false));
        token = menu(13, 21);
        path.window("com.cvte.tv.globalui", "com.cvte.tv.globalui.InputSourceActivity");
        tv();
        check(!path.consume(token, 0, 21, true));
        token = menu(13, 21);
        tv();
        path.reset(); // screen off or another button
        path.remember(token, 13, 21);
        check(!path.consume(token, 0, 21, true));
        int newer = menu(13, 21);
        tv();
        check(!path.consume(token, 0, 21, true));
        check(path.consume(newer, 0, 21, true));
        System.out.println("ReturnPath OK (" + checks + ")");
    }
}
