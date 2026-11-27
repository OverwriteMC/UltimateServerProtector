package ru.overwrite.protect.bukkit.commands.subcommands;

import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import ru.overwrite.protect.bukkit.ServerProtectorManager;

public class RebootSubcommand extends AbstractSubCommand {

    public RebootSubcommand(ServerProtectorManager plugin) {
        super(plugin, "reboot", "serverprotector.reboot", false);
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        plugin.getRunner().cancelTasks();
        FileConfiguration newConfig = pluginConfig.getFile(plugin.getDataFolder().getAbsolutePath(), "config.yml", "config.yml");
        plugin.reloadConfigs(newConfig);
        plugin.getPerPlayerTime().clear();
        api.clearCaptured();
        plugin.getPlayerManager().resetEffects();
        api.clearSaved();
        api.clearSessions();
        plugin.getPlayerManager().clearBossBars();
        passwordHandler.getAttempts().clear();
        plugin.startTasks(newConfig);
        sender.sendMessage(pluginConfig.getUspMessages().rebooted());
        return true;
    }
}
