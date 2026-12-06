package pl.deathbackup;

import org.bukkit.Bukkit;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.logging.Level;

/** Wysylanie krotkich wiadomosci na webhook Discorda (asynchronicznie, nie blokuje serwera). */
public final class Webhook {

    private Webhook() {
    }

    /** Prosty embed: tytul (status), opis i kolor. */
    public static void sendEmbed(DeathBackupPlugin plugin, String url, String title, int color, String description) {
        if (url == null || url.isBlank()) return;

        String json = "{\"embeds\":[{"
                + "\"title\":\"" + escape(title) + "\","
                + "\"description\":\"" + escape(description) + "\","
                + "\"color\":" + color + ","
                + "\"timestamp\":\"" + Instant.now() + "\","
                + "\"footer\":{\"text\":\"DeathBackup\"}"
                + "}],\"allowed_mentions\":{\"parse\":[]}}";

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                HttpURLConnection c = (HttpURLConnection) URI.create(url.trim()).toURL().openConnection();
                c.setRequestMethod("POST");
                c.setConnectTimeout(5000);
                c.setReadTimeout(10000);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.setRequestProperty("User-Agent", "DeathBackup");
                try (OutputStream os = c.getOutputStream()) {
                    os.write(json.getBytes(StandardCharsets.UTF_8));
                }
                int code = c.getResponseCode();
                if (code < 200 || code >= 300) {
                    plugin.getLogger().warning("Webhook Discorda zwrocil kod " + code);
                }
                c.disconnect();
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Nie udalo sie wyslac webhooka: " + ex.getMessage());
            }
        });
    }

    private static String escape(String s) {
        StringBuilder sb = new StringBuilder();
        for (char ch : s.toCharArray()) {
            switch (ch) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (ch < 0x20) sb.append(String.format("\\u%04x", (int) ch));
                    else sb.append(ch);
                }
            }
        }
        return sb.toString();
    }
}
