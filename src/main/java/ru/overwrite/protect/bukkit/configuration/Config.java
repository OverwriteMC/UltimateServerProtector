package ru.overwrite.protect.bukkit.configuration;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.SneakyThrows;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import ru.overwrite.protect.bukkit.ServerProtectorManager;
import ru.overwrite.protect.bukkit.color.ColorizerProvider;
import ru.overwrite.protect.bukkit.configuration.data.*;
import ru.overwrite.protect.bukkit.logging.Logger;
import ru.overwrite.protect.bukkit.utils.Utils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;

@Getter
public final class Config {

    @Getter(AccessLevel.NONE)
    private final ServerProtectorManager plugin;
    @Getter(AccessLevel.NONE)
    private final Logger pluginLogger;

    public Config(ServerProtectorManager plugin) {
        this.plugin = plugin;
        this.pluginLogger = plugin.getPluginLogger();
    }

    private Map<String, String> perPlayerPasswords;

    public void setupPasswords(FileConfiguration dataFile) {
        ConfigurationSection data = dataFile.getConfigurationSection("data");
        boolean shouldSave = false;
        Set<String> keys = data.getKeys(false);
        Map<String, String> perPlayerPasswords = new HashMap<>(keys.size());
        for (String nick : keys) {
            String playerNick = normalizeGeyserNickname(nick);
            if (!this.encryptionSettings.enableEncryption()) {
                perPlayerPasswords.put(playerNick, data.getString(nick + ".pass"));
                continue;
            }
            if (this.encryptionSettings.autoEncryptPasswords()) {
                String plainPassword = data.getString(nick + ".pass");
                if (plainPassword != null) {
                    String encryptedPas = Utils.encryptPassword(plainPassword, Utils.generateSalt(this.encryptionSettings.saltLength()), this.encryptionSettings.encryptMethods());
                    data.set(nick + ".encrypted-pass", encryptedPas);
                    data.set(nick + ".pass", null);
                    perPlayerPasswords.put(playerNick, encryptedPas);
                    shouldSave = true;
                    plugin.setDataFile(dataFile);
                    continue;
                }
            }
            perPlayerPasswords.put(playerNick, data.getString(nick + ".encrypted-pass"));
        }
        this.perPlayerPasswords = Map.copyOf(perPlayerPasswords);
        if (shouldSave) {
            save(plugin.getDataFilePath(), dataFile, plugin.getDataFileName(), false);
        }
    }

    private MainSettings mainSettings;

    public void loadMainSettings(FileConfiguration config) {
        ConfigurationSection mainSettings = config.getConfigurationSection("main-settings");
        if (mainSettings == null) {
            pluginLogger.warn("Configuration section main-settings not found!");
            ConfigurationSection section = config.createSection("main-settings");
            section.set("serializer", "LEGACY");
            section.set("prefix", "[UltimateServerProtector]");
            section.set("pas-command", "pas");
            section.set("use-command", true);
            section.set("enable-admin-commands", false);
            section.set("check-interval", 30);
            section.set("papi-support", false);
            section.set("suppress-api-warnings", false);
            save(plugin.getDataFolder().getAbsolutePath(), config, "config.yml", false);
            pluginLogger.info("Created section main-settings");
            mainSettings = section;
        }
        this.mainSettings = new MainSettings(
                mainSettings.getString("prefix", "[UltimateServerProtector]"),
                mainSettings.getString("pas-command", "pas").toLowerCase(Locale.ENGLISH),
                mainSettings.getBoolean("use-command", true),
                mainSettings.getBoolean("enable-admin-commands", false),
                mainSettings.getLong("check-interval", 30),
                mainSettings.getBoolean("papi-support", false),
                mainSettings.getBoolean("suppress-api-warnings", false)
        );
    }

    private EncryptionSettings encryptionSettings;

    public void loadEncryptionSettings(FileConfiguration config) {
        ConfigurationSection encryptionSettings = config.getConfigurationSection("encryption-settings");
        if (encryptionSettings == null) {
            pluginLogger.warn("Configuration section encryption-settings not found!");
            ConfigurationSection section = config.createSection("encryption-settings");
            section.set("enable-encryption", false);
            section.set("encrypt-method", "BASE64;SALT;SHA256");
            section.set("old-encrypt-methods", List.of());
            section.set("salt-length", 24);
            section.set("auto-encrypt-passwords", true);
            save(plugin.getDataFolder().getAbsolutePath(), config, "config.yml", false);
            pluginLogger.info("Created section encryption-settings");
            encryptionSettings = section;
        }
        this.encryptionSettings = new EncryptionSettings(
                encryptionSettings.getBoolean("enable-encryption", false),
                getEncryptionMethods(encryptionSettings),
                encryptionSettings.getInt("salt-length", 24),
                encryptionSettings.getBoolean("auto-encrypt-passwords", true),
                getOldEncryptionMethods(encryptionSettings)
        );
    }

    private List<String> getEncryptionMethods(ConfigurationSection section) {
        String encryptionMethod = section.getString("encrypt-method", "BASE64;SALT;SHA256").trim();
        if (encryptionMethod.isEmpty()) {
            return List.of();
        }
        return parseEncryptionMethod(encryptionMethod);
    }

    private List<List<String>> getOldEncryptionMethods(ConfigurationSection section) {
        List<String> oldEncryptionMethods = section.getStringList("old-encrypt-methods");
        if (oldEncryptionMethods.isEmpty()) {
            return List.of();
        }
        List<List<String>> result = new ArrayList<>(oldEncryptionMethods.size());
        for (String encryptionMethod : oldEncryptionMethods) {
            result.add(parseEncryptionMethod(encryptionMethod));
        }
        return List.copyOf(result);
    }

    private List<String> parseEncryptionMethod(String encryptionMethod) {
        String[] parts = encryptionMethod.split(";");
        for (int i = 0; i < parts.length; i++) {
            parts[i] = parts[i].trim().toUpperCase();
        }
        return List.of(parts);
    }

    private GeyserSettings geyserSettings;

    public void loadGeyserSettings(FileConfiguration config) {
        ConfigurationSection geyserSettings = config.getConfigurationSection("geyser-settings");
        if (geyserSettings == null) {
            pluginLogger.warn("Configuration section geyser-settings not found!");
            ConfigurationSection section = config.createSection("geyser-settings");
            section.set("geyser-prefix", ".");
            section.set("geyser-nicknames", List.of("test99999"));
            save(plugin.getDataFolder().getAbsolutePath(), config, "config.yml", false);
            pluginLogger.info("Created section geyser-settings");
            geyserSettings = section;
        }
        this.geyserSettings = new GeyserSettings(
                geyserSettings.getString("geyser-prefix", "."),
                Set.copyOf(geyserSettings.getStringList("geyser-nicknames"))
        );
    }

    private BlockingSettings blockingSettings;

    public void loadAdditionalChecks(FileConfiguration config) {
        ConfigurationSection blockingSettings = config.getConfigurationSection("blocking-settings");
        if (blockingSettings == null) {
            pluginLogger.warn("Configuration section blocking-settings not found!");
            ConfigurationSection section = config.createSection("blocking-settings");
            section.set("block-item-drop", true);
            section.set("block-item-pickup", true);
            section.set("block-tab-complete", true);
            section.set("block-damage", true);
            section.set("block-damaging-entity", true);
            section.set("block-inventory-open", false);
            section.set("hide-on-entering", true);
            section.set("hide-other-on-entering", true);
            section.set("allow-orientation-change", false);
            save(plugin.getDataFolder().getAbsolutePath(), config, "config.yml", false);
            pluginLogger.info("Created section blocking-settings");
            blockingSettings = section;
        }
        this.blockingSettings = new BlockingSettings(
                blockingSettings.getBoolean("block-item-drop", true),
                blockingSettings.getBoolean("block-item-pickup", true),
                blockingSettings.getBoolean("block-tab-complete", true),
                blockingSettings.getBoolean("block-damage", true),
                blockingSettings.getBoolean("block-damaging-entity", true),
                blockingSettings.getBoolean("block-inventory-open", false),
                blockingSettings.getBoolean("hide-on-entering", true),
                blockingSettings.getBoolean("hide-other-on-entering", true),
                blockingSettings.getBoolean("allow-orientation-change", false)
        );
    }

    private SessionSettings sessionSettings;

    public void loadSessionSettings(FileConfiguration config) {
        ConfigurationSection sessionSettings = config.getConfigurationSection("session-settings");
        if (sessionSettings == null) {
            pluginLogger.warn("Configuration section session-settings not found!");
            ConfigurationSection section = config.createSection("session-settings");
            section.set("session", true);
            section.set("session-time-enabled", false);
            section.set("session-time", 21600);
            save(plugin.getDataFolder().getAbsolutePath(), config, "config.yml", false);
            pluginLogger.info("Created section session-settings");
            sessionSettings = section;
        }
        this.sessionSettings = new SessionSettings(
                sessionSettings.getBoolean("session", true),
                sessionSettings.getBoolean("session-time-enabled", false),
                sessionSettings.getInt("session-time", 21600)
        );
    }

    private PunishSettings punishSettings;

    public void loadPunishSettings(FileConfiguration config) {
        ConfigurationSection punishSettings = config.getConfigurationSection("punish-settings");
        if (punishSettings == null) {
            pluginLogger.warn("Configuration section punish-settings not found!");
            ConfigurationSection section = config.createSection("punish-settings");
            section.set("enable-attempts", true);
            section.set("max-attempts", 3);
            section.set("enable-time", true);
            section.set("time", 60);
            section.set("enable-rejoin", true);
            section.set("max-rejoins", 3);
            save(plugin.getDataFolder().getAbsolutePath(), config, "config.yml", false);
            pluginLogger.info("Created section punish-settings");
            punishSettings = section;
        }
        this.punishSettings = new PunishSettings(
                punishSettings.getBoolean("enable-attempts", true),
                punishSettings.getInt("max-attempts", 3),
                punishSettings.getBoolean("enable-time", true),
                punishSettings.getInt("time", 60),
                punishSettings.getBoolean("enable-rejoin", true),
                punishSettings.getInt("max-rejoins", 3)
        );
    }

    private SecureSettings secureSettings;

    public void loadSecureSettings(FileConfiguration config) {
        ConfigurationSection secureSettings = config.getConfigurationSection("secure-settings");
        if (secureSettings == null) {
            pluginLogger.warn("Configuration section secure-settings not found!");
            ConfigurationSection section = config.createSection("secure-settings");
            section.set("enable-op-whitelist", false);
            section.set("enable-notadmin-punish", false);
            section.set("enable-permission-blacklist", false);
            section.set("enable-ip-whitelist", false);
            section.set("only-console-usp", false);
            section.set("enable-excluded-players", false);
            section.set("use-fake-plugin", true);
            section.set("shutdown-on-disable", true);
            save(plugin.getDataFolder().getAbsolutePath(), config, "config.yml", false);
            pluginLogger.info("Created section secure-settings");
            secureSettings = section;
        }
        this.secureSettings = new SecureSettings(
                secureSettings.getBoolean("enable-op-whitelist", false),
                secureSettings.getBoolean("enable-notadmin-punish", false),
                secureSettings.getBoolean("enable-permission-blacklist", false),
                secureSettings.getBoolean("enable-ip-whitelist", false),
                secureSettings.getBoolean("only-console-usp", false),
                secureSettings.getBoolean("enable-excluded-players", false),
                secureSettings.getBoolean("use-fake-plugin", true)
        );
    }

    private ApiSettings apiSettings;

    public void loadApiSettings(FileConfiguration config) {
        ConfigurationSection apiSettings = config.getConfigurationSection("api-settings");
        if (apiSettings == null) {
            pluginLogger.warn("Configuration section api-settings not found!");
            ConfigurationSection section = config.createSection("api-settings");
            section.set("allow-cancel-capture-event", false);
            section.set("call-event-on-password-enter", false);
            section.set("allowed-auth-api-calls-packages", List.of());
            save(plugin.getDataFolder().getAbsolutePath(), config, "config.yml", false);
            pluginLogger.info("Created section api-settings");
            apiSettings = section;
        }
        this.apiSettings = new ApiSettings(
                apiSettings.getBoolean("allow-cancel-capture-event", false),
                apiSettings.getBoolean("call-event-on-password-enter", false),
                List.copyOf(apiSettings.getStringList("allowed-auth-api-calls-packages"))
        );
    }

    private MessageSettings messageSettings;

    public void loadMessageSettings(FileConfiguration config) {
        ConfigurationSection messageSettings = config.getConfigurationSection("message-settings");
        if (messageSettings == null) {
            pluginLogger.warn("Configuration section message-settings not found!");
            ConfigurationSection section = config.createSection("message-settings");
            section.set("delay", 2);
            section.set("send-titles", true);
            section.set("enable-broadcasts", true);
            section.set("enable-console-broadcasts", true);
            save(plugin.getDataFolder().getAbsolutePath(), config, "config.yml", false);
            pluginLogger.info("Created section message-settings");
            messageSettings = section;
        }
        this.messageSettings = new MessageSettings(
                messageSettings.getBoolean("send-titles", true),
                messageSettings.getBoolean("enable-broadcasts", true),
                messageSettings.getBoolean("enable-console-broadcasts", true)
        );
    }

    private BossbarSettings bossbarSettings;

    public void loadBossbarSettings(FileConfiguration config) {
        ConfigurationSection bossbarSettings = config.getConfigurationSection("bossbar-settings");
        if (bossbarSettings == null) {
            pluginLogger.warn("Configuration section bossbar-settings not found!");
            ConfigurationSection section = config.createSection("bossbar-settings");
            section.set("enable-bossbar", true);
            section.set("bar-color", "RED");
            section.set("bar-style", "SEGMENTED_12");
            save(plugin.getDataFolder().getAbsolutePath(), config, "config.yml", false);
            pluginLogger.info("Created section bossbar-settings");
            bossbarSettings = section;
        }
        ConfigurationSection bossbar = plugin.getMessageFile().getConfigurationSection("bossbar");
        String bossbarMessage = getMessage(bossbar, "message");

        this.bossbarSettings = new BossbarSettings(
                bossbarSettings.getBoolean("enable-bossbar", true),
                BarColor.valueOf(bossbarSettings.getString("bar-color", "RED")),
                BarStyle.valueOf(bossbarSettings.getString("bar-style", "SEGMENTED_12")),
                bossbarMessage
        );
    }

    private SoundSettings soundSettings;

    public void loadSoundSettings(FileConfiguration config) {
        ConfigurationSection soundSettings = config.getConfigurationSection("sound-settings");
        if (soundSettings == null) {
            pluginLogger.warn("Configuration section sound-settings not found!");
            ConfigurationSection section = config.createSection("sound-settings");
            section.set("enable-sounds", true);
            section.set("on-capture", "ENTITY_ITEM_BREAK;1.0;1.0");
            section.set("on-pas-fail", "ENTITY_VILLAGER_NO;1.0;1.0");
            section.set("on-pas-correct", "ENTITY_PLAYER_LEVELUP;1.0;1.0");
            save(plugin.getDataFolder().getAbsolutePath(), config, "config.yml", false);
            pluginLogger.info("Created section sound-settings");
            soundSettings = section;
        }
        this.soundSettings = new SoundSettings(
                soundSettings.getBoolean("enable-sounds", true),
                soundSettings.getString("on-capture", "ENTITY_ITEM_BREAK;1.0;1.0").split(";"),
                soundSettings.getString("on-pas-fail", "ENTITY_VILLAGER_NO;1.0;1.0").split(";"),
                soundSettings.getString("on-pas-correct", "ENTITY_PLAYER_LEVELUP;1.0;1.0").split(";")
        );
    }

    private EffectSettings effectSettings;

    public void loadEffects(FileConfiguration config) {
        ConfigurationSection effectSettings = config.getConfigurationSection("effect-settings");
        if (effectSettings == null) {
            pluginLogger.warn("Configuration section effect-settings not found!");
            ConfigurationSection section = config.createSection("effect-settings");
            section.set("enable-effects", true);
            section.set("effects", List.of("BLINDNESS;3"));
            save(plugin.getDataFolder().getAbsolutePath(), config, "config.yml", false);
            pluginLogger.info("Created section effect-settings");
            effectSettings = section;
        }
        List<PotionEffect> effectList = getEffectList(effectSettings.getStringList("effects"));
        this.effectSettings = new EffectSettings(
                effectSettings.getBoolean("enable-effects", true),
                effectList
        );
    }

    private List<PotionEffect> getEffectList(List<String> effects) {
        if (effects.isEmpty()) {
            return List.of();
        }
        List<PotionEffect> effectList = new ArrayList<>(effects.size());
        for (String effect : effects) {
            int separatorIndex = effect.indexOf(';');
            String effectName = separatorIndex > 0 ? effect.substring(0, separatorIndex) : effect;
            PotionEffectType type = PotionEffectType.getByName(effectName.toUpperCase());
            int level = separatorIndex > 0 ? Integer.parseInt(effect.substring(separatorIndex + 1)) - 1 : 0;
            if (type != null) {
                effectList.add(new PotionEffect(type, Integer.MAX_VALUE, level));
            }
        }
        return List.copyOf(effectList);
    }

    private LoggingSettings loggingSettings;

    public void loadLoggingSettings(FileConfiguration config) {
        ConfigurationSection loggingSettings = config.getConfigurationSection("logging-settings");
        if (loggingSettings == null) {
            pluginLogger.warn("Configuration section logging-settings not found!");
            ConfigurationSection section = config.createSection("logging-settings");
            section.set("logging-pas", true);
            section.set("logging-join", true);
            section.set("logging-enable-disable", true);
            section.set("logging-command-execution", true);
            save(plugin.getDataFolder().getAbsolutePath(), config, "config.yml", false);
            pluginLogger.info("Created section logging-settings");
            loggingSettings = section;
        }
        this.loggingSettings = new LoggingSettings(
                loggingSettings.getBoolean("logging-pas", true),
                loggingSettings.getBoolean("logging-join", true),
                loggingSettings.getBoolean("logging-enable-disable", true),
                loggingSettings.getBoolean("logging-command-execution", true)
        );
    }

    private Commands commands;

    public void loadFailCommands(FileConfiguration config) {
        ConfigurationSection commands = config.getConfigurationSection("commands");
        if (commands == null) {
            pluginLogger.warn("Configuration section commands not found!");
            commands = config.createSection("commands");
            commands.set("not-in-config", List.of("kick %player% Вас нет в списке администраторов!", "deop %player%"));
            commands.set("not-in-opwhitelist", List.of("deop %player%"));
            commands.set("have-blacklisted-perm", List.of("lp user %player% permission clear"));
            commands.set("not-admin-ip", List.of("kick %player% Ваш IP не находится в вайтлисте"));
            commands.set("failed-pass", List.of("ban %player% Вы ввели админ-пароль неверно, ваш аккаунт заморожен", "deop %player%"));
            commands.set("failed-time", List.of("kick %player% Вы не успели ввести админ-пароль за отведенный срок", "deop %player%"));
            commands.set("failed-rejoin", List.of("ban %player% Вы слишком часто перезаходили на сервер не вводя пас", "deop %player%"));
            save(plugin.getDataFolder().getAbsolutePath(), config, "config.yml", false);
            pluginLogger.info("Created section commands");
        }
        this.commands = new Commands(
                List.copyOf(commands.getStringList("not-in-config")),
                List.copyOf(commands.getStringList("not-in-opwhitelist")),
                List.copyOf(commands.getStringList("have-blacklisted-perm")),
                List.copyOf(commands.getStringList("not-admin-ip")),
                List.copyOf(commands.getStringList("failed-pass")),
                List.copyOf(commands.getStringList("failed-time")),
                List.copyOf(commands.getStringList("failed-rejoin"))
        );
    }

    private AccessData accessData;

    public void loadAccessData(FileConfiguration config) {
        Set<String> perms = Set.copyOf(config.getStringList("permissions"));
        List<String> allowedCommands = List.copyOf(config.getStringList("allowed-commands"));

        ConfigurationSection secureSettings = config.getConfigurationSection("secure-settings");

        List<String> opWhitelist = List.of();
        Set<String> blacklistedPerms = Set.of();
        Map<String, List<String>> ipWhitelist = Map.of();

        if (secureSettings.getBoolean("enable-op-whitelist")) {
            opWhitelist = normalizeGeyserNicknames(config.getStringList("op-whitelist"));
        }
        if (secureSettings.getBoolean("enable-permission-blacklist")) {
            blacklistedPerms = Set.copyOf(config.getStringList("blacklisted-perms"));
        }
        if (secureSettings.getBoolean("enable-ip-whitelist")) {
            ConfigurationSection ipwlSection = config.getConfigurationSection("ip-whitelist");
            Set<String> keys = ipwlSection.getKeys(false);
            Map<String, List<String>> ipWhitelistTemp = new HashMap<>(keys.size());
            for (String ipwlPlayer : keys) {
                List<String> ips = List.copyOf(ipwlSection.getStringList(ipwlPlayer));
                ipWhitelistTemp.put(normalizeGeyserNickname(ipwlPlayer), ips);
            }
            ipWhitelist = Map.copyOf(ipWhitelistTemp);
        }
        this.accessData = new AccessData(
                perms,
                allowedCommands,
                opWhitelist,
                blacklistedPerms,
                ipWhitelist);
    }

    private ExcludedPlayers excludedPlayers;

    public void setupExcluded(FileConfiguration config) {
        ConfigurationSection excludedPlayers = config.getConfigurationSection("excluded-players");
        this.excludedPlayers = new ExcludedPlayers(
                normalizeGeyserNicknames(excludedPlayers.getStringList("admin-pass")),
                normalizeGeyserNicknames(excludedPlayers.getStringList("op-whitelist")),
                normalizeGeyserNicknames(excludedPlayers.getStringList("ip-whitelist")),
                normalizeGeyserNicknames(excludedPlayers.getStringList("blacklisted-perms")),
                normalizeGeyserNicknames(excludedPlayers.getStringList("alert"))
        );
    }

    public String normalizeGeyserNickname(String nickname) {
        return !geyserSettings.prefix().isBlank() && geyserSettings.nicknames().contains(nickname)
                ? geyserSettings.prefix() + nickname
                : nickname;
    }

    public String getStoredNickname(String nickname) {
        String prefix = geyserSettings.prefix();
        if (!prefix.isBlank() && nickname.startsWith(prefix)) {
            String unprefixedNickname = nickname.substring(prefix.length());
            if (geyserSettings.nicknames().contains(unprefixedNickname)) {
                return unprefixedNickname;
            }
        }
        return nickname;
    }

    private List<String> normalizeGeyserNicknames(List<String> nicknames) {
        if (nicknames.isEmpty()) {
            return List.of();
        }
        List<String> normalizedNicknames = new ArrayList<>(nicknames.size());
        for (String nickname : nicknames) {
            normalizedNicknames.add(normalizeGeyserNickname(nickname));
        }
        return List.copyOf(normalizedNicknames);
    }

    private UspMessages uspMessages;

    public void loadUspMessages(FileConfiguration message) {
        ConfigurationSection uspmsg = message.getConfigurationSection("uspmsg");
        this.uspMessages = new UspMessages(
                getMessage(uspmsg, "consoleonly"),
                getMessage(uspmsg, "reloaded"),
                getMessage(uspmsg, "rebooted"),
                getMessage(uspmsg, "playernotfound"),
                getMessage(uspmsg, "alreadyinconfig"),
                getMessage(uspmsg, "playeronly"),
                getMessage(uspmsg, "logout"),
                getMessage(uspmsg, "notinconfig"),
                getMessage(uspmsg, "playeradded"),
                getMessage(uspmsg, "playerremoved"),
                getMessage(uspmsg, "ipadded"),
                getMessage(uspmsg, "setpassusage"),
                getMessage(uspmsg, "addopusage"),
                getMessage(uspmsg, "remopusage"),
                getMessage(uspmsg, "ipremoved"),
                getMessage(uspmsg, "remipusage"),
                getMessage(uspmsg, "addipusage"),
                getMessage(uspmsg, "rempassusage"),
                getMessage(uspmsg, "usage"),
                getMessage(uspmsg, "usage-logout"),
                getMessage(uspmsg, "usage-reload"),
                getMessage(uspmsg, "usage-reboot"),
                getMessage(uspmsg, "usage-encrypt"),
                getMessage(uspmsg, "usage-setpass"),
                getMessage(uspmsg, "usage-rempass"),
                getMessage(uspmsg, "usage-addop"),
                getMessage(uspmsg, "usage-remop"),
                getMessage(uspmsg, "usage-addip"),
                getMessage(uspmsg, "usage-remip"),
                getMessage(uspmsg, "otherdisabled")
        );
    }

    private Messages messages;

    public void loadMsgMessages(FileConfiguration message) {
        ConfigurationSection msg = message.getConfigurationSection("msg");
        this.messages = new Messages(
                getMessage(msg, "message"),
                getMessage(msg, "incorrect"),
                getMessage(msg, "correct"),
                getMessage(msg, "noneed"),
                getMessage(msg, "cantbenull"),
                getMessage(msg, "playeronly")
        );
    }

    private Titles titles;

    public void loadTitleMessages(FileConfiguration message) {
        ConfigurationSection titles = message.getConfigurationSection("titles");
        this.titles = new Titles(
                getMessage(titles, "message").split(";"),
                getMessage(titles, "incorrect").split(";"),
                getMessage(titles, "correct").split(";")
        );
    }

    private Broadcasts broadcasts;

    public void loadBroadcastMessages(FileConfiguration message) {
        ConfigurationSection broadcasts = message.getConfigurationSection("broadcasts");
        this.broadcasts = new Broadcasts(
                getMessage(broadcasts, "failed"),
                getMessage(broadcasts, "passed"),
                getMessage(broadcasts, "joined"),
                getMessage(broadcasts, "captured"),
                getMessage(broadcasts, "disabled")
        );
    }

    private LogMessages logMessages;

    public void loadLogFormats(FileConfiguration message) {
        ConfigurationSection logMessages = message.getConfigurationSection("log-format");
        this.logMessages = new LogMessages(
                getMessage(logMessages, "enabled"),
                getMessage(logMessages, "disabled"),
                getMessage(logMessages, "failed"),
                getMessage(logMessages, "passed"),
                getMessage(logMessages, "joined"),
                getMessage(logMessages, "captured"),
                getMessage(logMessages, "command")
        );
    }

    private SystemMessages systemMessages;

    public void loadSystemMessages(FileConfiguration message) {
        ConfigurationSection system = message.getConfigurationSection("system");
        this.systemMessages = new SystemMessages(
                getMessage(system, "baseline-warn"),
                getMessage(system, "baseline-default"),
                getMessage(system, "paper-1"),
                getMessage(system, "paper-2"),
                getMessage(system, "bungeecord-1"),
                getMessage(system, "bungeecord-2"),
                getMessage(system, "bungeecord-3"),
                getMessage(system, "update-latest"),
                getMessage(system, "update-success-1"),
                getMessage(system, "update-success-2"),
                getMessage(system, "update-outdated-1"),
                getMessage(system, "update-outdated-2"),
                getMessage(system, "update-outdated-3")
        );
    }

    public String getMessage(ConfigurationSection section, String key) {
        if (section == null) {
            return ColorizerProvider.COLORIZER.colorize("&4&lERROR&r: " + key + " does not exist!");
        }
        return ColorizerProvider.COLORIZER.colorize(section.getString(key, "&4&lERROR&r: " + key + " does not exist!").replace("%prefix%", mainSettings.prefix()));
    }

    @SneakyThrows(IOException.class)
    public FileConfiguration getFile(String path, String fileName, String resourceName) {
        File file = new File(path, fileName);
        if (!file.exists()) {
            File resourceFile = new File(plugin.getDataFolder(), resourceName);
            if (!resourceFile.exists()) {
                plugin.saveResource(resourceName, false);
            }
            if (!file.exists()) {
                Files.createDirectories(file.toPath().toAbsolutePath().getParent());
                Files.copy(resourceFile.toPath(), file.toPath());
            }
        }
        return YamlConfiguration.loadConfiguration(file);
    }

    public void save(String path, FileConfiguration config, String fileName, boolean async) {
        Runnable runnable = () -> {
            try {
                config.save(new File(path, fileName));
            } catch (IOException ex) {
                ex.printStackTrace();
            }
        };
        if (async) {
            plugin.getRunner().runAsync(runnable);
            return;
        }
        runnable.run();
    }
}
