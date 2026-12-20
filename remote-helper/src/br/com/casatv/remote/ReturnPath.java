package br.com.casatv.remote;

/** Main-thread state for a single direct transition from the launcher to live TV. */
final class ReturnPath {
    static final String TV = "com.cvte.tv.setting";
    static final String ACTIVITY = TV + ".TvSettingActivity";
    static final String HOME = "com.gathin.tvhome";
    static final int DIGITAL = 21;
    enum Step { IDLE, MENU, CHECK }
    private Step step = Step.IDLE;
    private int generation;
    private boolean digital;

    Step step() { return step; }
    int token() { return generation; }

    void reset() {
        generation++;
        step = Step.IDLE;
        digital = false;
    }

    void window(CharSequence pkg, CharSequence name) {
        if (name != null && HOME.contentEquals(pkg) && (HOME + ".MainActivity").contentEquals(name)) {
            if (step != Step.MENU) {
                reset();
                step = Step.MENU;
            }
        } else if (name != null && TV.contentEquals(pkg) && ACTIVITY.contentEquals(name)) {
            if (step == Step.MENU) step = Step.CHECK;
        } else if (step != Step.IDLE) {
            reset();
        }
    }

    void remember(int token, int current, int last) {
        // Android apps run on input 13. On some transitions the tuner is still active.
        if (generation == token && step != Step.IDLE) {
            digital = current == DIGITAL || (current == 13 && last == DIGITAL);
        }
    }

    boolean consume(int token, int current, int lastTv, boolean tvFocused) {
        if (generation != token || step != Step.CHECK) return false;
        boolean restore = digital && current == 0 && lastTv == DIGITAL && tvFocused;
        reset();
        return restore;
    }
}
