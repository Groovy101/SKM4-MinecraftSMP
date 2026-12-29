package dev.skm4.tv;

/** The game is closing. MCEF would now end every jcef_helper.exe on the computer, also those of other programs and of a second game; only our own are ended. */
public final class Quit {
    private Quit() {}
    public static volatile boolean closing;

    public static void endOwnHelpers() {
        ProcessHandle.current().descendants()
                .filter(p -> p.info().command().map(c -> c.replace('\\', '/').substring(c.replace('\\', '/').lastIndexOf('/') + 1).startsWith("jcef_helper")).orElse(false))
                .toList().forEach(ProcessHandle::destroyForcibly);
    }
}
