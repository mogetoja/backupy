package pl.deathbackup;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.TextComponent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class DeathBackupPlugin extends JavaPlugin implements TabExecutor {

    public static final String PREFIX = "§8[§cBackup§8] §r";

    // --- komendy ---
    /** /backup <nick> - otwarcie menu backupow gracza. */
    public static final String PERM_GIVE = "komendy.backup.give";
    /** Nadawanie backupu (LPM w menu /backup). */
    public static final String PERM_GIVE_GRANT = "komendy.backup.give.grant";
    /** Cofanie nadania (Shift+LPM w menu /backup). */
    public static final String PERM_GIVE_REVOKE = "komendy.backup.give.revoke";
    /** Podglad zawartosci w menu /backup. */
    public static final String PERM_GIVE_PREVIEW = "komendy.backup.give.preview";

    /** /backup-odbierz - odbieranie nadanych backupow. */
    public static final String PERM_CLAIM = "komendy.backup.claim";
    /** Podglad zawartosci w menu /backup-odbierz. */
    public static final String PERM_CLAIM_PREVIEW = "komendy.backup.claim.preview";

    /** /backup-verify - otwarcie okienka weryfikacji. */
    public static final String PERM_VERIFY = "komendy.backup.verify";
    /** Potwierdzanie backupow w /backup-verify. */
    public static final String PERM_VERIFY_APPROVE = "komendy.backup.verify.approve";
    /** Odrzucanie backupow w /backup-verify. */
    public static final String PERM_VERIFY_REJECT = "komendy.backup.verify.reject";
    /** Podglad zawartosci w /backup-verify. */
    public static final String PERM_VERIFY_PREVIEW = "komendy.backup.verify.preview";
    /** Backupy nadawane przez te osobe nie wymagaja weryfikacji. */
    public static final String PERM_BYPASS = "komendy.backup.verify.bypass";
    /** Klikalne powiadomienia i przypomnienie po wejsciu o backupach do weryfikacji. */
    public static final String PERM_VERIFY_NOTIFY = "komendy.backup.verify.notify";

    /** /backup-history <nick> - historia backupow gracza (kto nadal, zweryfikowal, wyslal do weryfikacji). */
    public static final String PERM_HISTORY = "komendy.backup.history";

    // --- powiadomienia na czacie (komendy.backup.alerts = wszystkie trzy) ---
    public static final String PERM_ALERTS_GRANT = "komendy.backup.alerts.grant";
    public static final String PERM_ALERTS_CLAIM = "komendy.backup.alerts.claim";
    public static final String PERM_ALERTS_VERIFY = "komendy.backup.alerts.verify";

    // --- gracz ---
    /** Boss bar "Masz do odebrania backup". */
    public static final String PERM_BAR = "komendy.backup.bar";
    /** Smierci gracza sa zapisywane jako backupy. */
    public static final String PERM_RECORD = "komendy.backup.record";
    /** Wiadomosc o usunieciu przedmiotow z ekwipunku po odebraniu backupu przez gracza. */
    public static final String PERM_REMOVAL_NOTICE = "komendy.backup.removalnotice";

    private BackupManager manager;
    private BarManager bars;
    private ItemCleaner cleaner;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        manager = new BackupManager(this);
        bars = new BarManager(this);
        cleaner = new ItemCleaner(this);

        Bukkit.getPluginManager().registerEvents(new DeathListener(this), this);
        Bukkit.getPluginManager().registerEvents(new MenuListener(this), this);
        Bukkit.getPluginManager().registerEvents(bars, this);
        Bukkit.getPluginManager().registerEvents(new CleanupListener(this), this);
        Bukkit.getPluginManager().registerEvents(new VerifyListener(this), this);

        // gracze online przy /reload
        for (Player p : Bukkit.getOnlinePlayers()) {
            bars.refresh(p.getUniqueId());
        }

        getCommand("backup").setExecutor(this);
        getCommand("backup").setTabCompleter(this);
        getCommand("backup-odbierz").setExecutor(this);
        getCommand("backup-verify").setExecutor(this);
        getCommand("backup-history").setExecutor(this);
        getCommand("backup-history").setTabCompleter(this);

        getLogger().info("DeathBackup wlaczony (limit " + BackupManager.MAX + " smierci na gracza).");
    }

    @Override
    public void onDisable() {
        if (bars != null) bars.removeAll();
    }

    public BackupManager manager() {
        return manager;
    }

    public BarManager bars() {
        return bars;
    }

    public ItemCleaner cleaner() {
        return cleaner;
    }

    // ------------------------------------------------------------ nadawanie / weryfikacja

    /** Nadaje backup od razu (admin z bypass albo po potwierdzeniu). */
    public void grantNow(UUID target, String targetName, BackupEntry entry, String requester, String verifier) {
        entry.granted = true;
        entry.claimed = false;
        entry.pendingVerify = false;
        entry.grantedBy = requester == null ? "" : requester;
        entry.verifiedBy = verifier == null ? "" : verifier;
        if (!entry.verifiedBy.isBlank()) entry.log(BackupEntry.VERIFIED, entry.verifiedBy);
        entry.log(BackupEntry.GRANTED, entry.grantedBy);
        manager.save(target);

        Player online = Bukkit.getPlayer(target);
        if (online != null) {
            online.sendMessage(PREFIX + "§fAdministrator §c" + entry.grantedBy
                    + " §fnadal Ci backup. Wpisz §e/backup-odbierz §faby go odebrac.");
        }
        bars.refresh(target);
        announceGrant(entry.grantedBy, targetName, entry.verifiedBy);
    }

    /** Admin bez bypass: backup czeka na potwierdzenie, gracz jeszcze nie moze go odebrac. */
    public void requestVerification(UUID target, String targetName, BackupEntry entry, String requester) {
        entry.pendingVerify = true;
        entry.granted = false;
        entry.claimed = false;
        entry.grantedBy = requester;
        entry.verifiedBy = "";
        entry.log(BackupEntry.SENT, requester);
        manager.save(target);
        bars.refresh(target);
        announcePending(requester, targetName, entry);
    }

    /** Odrzucenie backupu czekajacego na weryfikacje. */
    public void rejectRequest(UUID target, String targetName, BackupEntry entry, String verifier) {
        String requester = entry.grantedBy;
        entry.log(BackupEntry.REJECTED, verifier);
        entry.pendingVerify = false;
        entry.granted = false;
        entry.grantedBy = "";
        entry.verifiedBy = "";
        manager.save(target);

        alerts(PERM_ALERTS_VERIFY, PREFIX + "§c" + verifier + " §fodrzucil backup gracza §a" + targetName
                + " §7(wystawil: §f" + (requester == null || requester.isBlank() ? "?" : requester) + "§7)§f.");

        if (requester != null && !requester.isBlank() && !requester.equalsIgnoreCase(verifier)) {
            Player r = Bukkit.getPlayerExact(requester);
            if (r != null && !r.hasPermission(PERM_ALERTS_VERIFY)) {
                r.sendMessage(PREFIX + "§cTwoj backup dla gracza §a" + targetName + " §czostal odrzucony przez §f"
                        + verifier + "§c.");
            }
        }
        DiscordLog.rejected(this, targetName, requester, verifier);
    }

    // ------------------------------------------------------------ powiadomienia

    /** Wiadomosc tylko dla osob z podanym uprawnieniem (i konsoli). */
    private void alerts(String perm, String msg) {
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (pl.hasPermission(perm)) pl.sendMessage(msg);
        }
        Bukkit.getConsoleSender().sendMessage(msg);
    }

    public void announceGrant(String admin, String player, String verifier) {
        String extra = verifier == null || verifier.isBlank() ? "" : " §7(zweryfikowal: §f" + verifier + "§7)";
        alerts(PERM_ALERTS_GRANT, PREFIX + "§fAdministrator §c" + admin + " §fnadal backupa dla gracza §a" + player + "§f." + extra);
        if (verifier == null || verifier.isBlank()) DiscordLog.grant(this, player, admin);
        else DiscordLog.verified(this, player, admin, verifier);
    }

    public void announceClaim(String player, String admin, BackupEntry entry) {
        String by = (admin == null || admin.isBlank()) ? "?" : admin;
        alerts(PERM_ALERTS_CLAIM, PREFIX + "§fGracz §a" + player + " §fodebral backup nadany przez administratora §c" + by + "§f.");
        DiscordLog.claim(this, player, admin, entry.verifiedBy);
    }

    /** Backup czeka na weryfikacje: osoby z komendy.backup.verify dostaja klikalna wiadomosc. */
    public void announcePending(String requester, String player, BackupEntry entry) {
        String msg = PREFIX + "§eAdministrator §c" + requester + " §ewystawil backup dla gracza §a" + player
                + " §edo weryfikacji.";
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (pl.hasPermission(PERM_VERIFY_NOTIFY)) sendClickable(pl, msg + " ", "§a§l[OTWORZ /backup-verify]");
            else if (pl.hasPermission(PERM_ALERTS_VERIFY)) pl.sendMessage(msg);
        }
        Bukkit.getConsoleSender().sendMessage(msg);
        DiscordLog.pending(this, player, requester);
    }

    /** Wiadomosc z przyciskiem, ktory uruchamia /backup-verify. */
    public void sendClickable(Player p, String text, String button) {
        List<BaseComponent> parts = new ArrayList<>(Arrays.asList(TextComponent.fromLegacyText(text)));
        for (BaseComponent b : TextComponent.fromLegacyText(button)) {
            b.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/backup-verify"));
            parts.add(b);
        }
        p.spigot().sendMessage(parts.toArray(new BaseComponent[0]));
    }

    private record Target(UUID id, String name) {
    }

    /** Znajduje gracza po nicku (online albo ktory juz byl na serwerze / ma backupy). */
    private Target resolve(Player p, String arg) {
        Player online = Bukkit.getPlayerExact(arg);
        if (online != null) return new Target(online.getUniqueId(), online.getName());

        OfflinePlayer off = Bukkit.getOfflinePlayer(arg);
        if (!manager.hasData(off.getUniqueId()) && !off.hasPlayedBefore()) {
            p.sendMessage(PREFIX + "§cNie znaleziono gracza §f" + arg + "§c.");
            return null;
        }
        return new Target(off.getUniqueId(), off.getName() != null ? off.getName() : arg);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Tylko dla graczy.");
            return true;
        }

        String name = cmd.getName().toLowerCase(Locale.ROOT);

        switch (name) {
            case "backup-verify" -> {
                if (!p.hasPermission(PERM_VERIFY)) {
                    p.sendMessage(PREFIX + "§cBrak uprawnien.");
                    return true;
                }
                Menus.openVerify(this, p);
            }
            case "backup" -> {
                if (!p.hasPermission(PERM_GIVE)) {
                    p.sendMessage(PREFIX + "§cBrak uprawnien.");
                    return true;
                }
                if (args.length < 1) {
                    p.sendMessage(PREFIX + "§cUzycie: /backup <nick>");
                    return true;
                }
                Target t = resolve(p, args[0]);
                if (t != null) Menus.openList(this, p, t.id(), t.name(), Menus.Mode.ADMIN);
            }
            case "backup-history" -> {
                if (!p.hasPermission(PERM_HISTORY)) {
                    p.sendMessage(PREFIX + "§cBrak uprawnien.");
                    return true;
                }
                if (args.length < 1) {
                    p.sendMessage(PREFIX + "§cUzycie: /backup-history <nick>");
                    return true;
                }
                Target t = resolve(p, args[0]);
                if (t != null) Menus.openHistory(this, p, t.id(), t.name());
            }
            default -> { // backup-odbierz
                if (!p.hasPermission(PERM_CLAIM)) {
                    p.sendMessage(PREFIX + "§cBrak uprawnien.");
                    return true;
                }
                Menus.openList(this, p, p.getUniqueId(), p.getName(), Menus.Mode.CLAIM);
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        String perm = cmd.getName().equalsIgnoreCase("backup-history") ? PERM_HISTORY : PERM_GIVE;
        if (args.length != 1 || !sender.hasPermission(perm)) return out;

        String prefix = args[0].toLowerCase(Locale.ROOT);
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (pl.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(pl.getName());
        }
        for (OfflinePlayer off : Bukkit.getOfflinePlayers()) {
            String n = off.getName();
            if (n != null && out.size() < 30 && !out.contains(n)
                    && n.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                out.add(n);
            }
        }
        return out;
    }
}
