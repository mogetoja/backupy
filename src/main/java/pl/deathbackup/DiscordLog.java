package pl.deathbackup;

/** Krotkie wiadomosci na Discordzie: wyslano do weryfikacji / zweryfikowano / nadano / odebrano / odrzucono. */
public final class DiscordLog {

    private static final int COLOR_PENDING = 0xF1C40F;
    private static final int COLOR_VERIFIED = 0x3498DB;
    private static final int COLOR_GRANT = 0xF39C12;
    private static final int COLOR_CLAIM = 0x2ECC71;
    private static final int COLOR_REJECT = 0xE74C3C;

    private DiscordLog() {
    }

    private static void post(DeathBackupPlugin plugin, String title, int color, String description) {
        String url = plugin.getConfig().getString("discord-webhook", "");
        if (url == null || url.isBlank()) return;
        Webhook.sendEmbed(plugin, url, title, color, description);
    }

    private static String nick(String n) {
        return n == null || n.isBlank() ? "?" : n;
    }

    /** Administrator z bypass nadal backup od razu. */
    public static void grant(DeathBackupPlugin plugin, String owner, String admin) {
        post(plugin, "Nadano", COLOR_GRANT,
                "Administrator **" + nick(admin) + "** nadal backupa dla gracza **" + nick(owner) + "**.");
    }

    /** Backup potwierdzony przez weryfikatora (i tym samym nadany). */
    public static void verified(DeathBackupPlugin plugin, String owner, String requester, String verifier) {
        post(plugin, "Zweryfikowano", COLOR_VERIFIED,
                "Administrator **" + nick(verifier) + "** zweryfikowal backup gracza **" + nick(owner)
                        + "** (wystawil: **" + nick(requester) + "**). Backup zostal nadany.");
    }

    public static void claim(DeathBackupPlugin plugin, String owner, String admin, String verifier) {
        String ver = verifier == null || verifier.isBlank() ? "" : ", zweryfikowal: **" + verifier + "**";
        post(plugin, "Odebrano", COLOR_CLAIM,
                "Gracz **" + nick(owner) + "** odebral backup nadany przez administratora **" + nick(admin) + "**"
                        + ver + ".");
    }

    public static void pending(DeathBackupPlugin plugin, String owner, String requester) {
        post(plugin, "Wyslano do weryfikacji", COLOR_PENDING,
                "Administrator **" + nick(requester) + "** wyslal backup gracza **" + nick(owner)
                        + "** do weryfikacji.");
    }

    public static void rejected(DeathBackupPlugin plugin, String owner, String requester, String verifier) {
        post(plugin, "Odrzucono", COLOR_REJECT,
                "Administrator **" + nick(verifier) + "** odrzucil backup gracza **" + nick(owner)
                        + "** (wystawil: **" + nick(requester) + "**).");
    }
}
