package dev.cosmo.imagedisplay.chat;

import dev.cosmo.imagedisplay.api.ImageDisplayApi;
import dev.cosmo.imagedisplay.i18n.MessageService;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

public final class ChatPlaceholderPermissionListener implements Listener {
    private static final Pattern IMAGE_PLACEHOLDER_PATTERN = Pattern.compile("(?i)[%{]imagedisplay_([^%{}]*)([%{}])");
    private static final Pattern LEGACY_COLOR_PATTERN = Pattern.compile("(?i)[&\\u00a7](?:#[0-9a-f]{6}|[0-9a-fk-orx])");

    private final ImageDisplayApi api;
    private final MessageService messages;

    public ChatPlaceholderPermissionListener(ImageDisplayApi api, MessageService messages) {
        this.api = api;
        this.messages = messages;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAsyncChat(AsyncChatEvent event) {
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());
        if (!canSend(event.getPlayer(), message)) {
            event.setCancelled(true);
            sendNoPermission(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onLegacyAsyncChat(AsyncPlayerChatEvent event) {
        if (!canSend(event.getPlayer(), event.getMessage())) {
            event.setCancelled(true);
            sendNoPermission(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!canSend(event.getPlayer(), event.getMessage())) {
            event.setCancelled(true);
            sendNoPermission(event.getPlayer());
        }
    }

    @EventHandler
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        if (event.getView().getPlayer() instanceof Player player && !canSend(player, event.getView().getRenameText())) {
            event.setResult(null);
        }
    }

    private void sendNoPermission(Player player) {
        player.sendMessage(messages.component("commands.no-permission"));
    }

    private boolean canSend(Player player, String message) {
        if (message == null || message.isBlank()) {
            return true;
        }

        // Removing a color can leave another one behind it, so this goes on until nothing changes.
        String text = message;
        String previous;
        do {
            if (!canUseTextures(player, text)) {
                return false;
            }
            previous = text;
            text = MiniMessage.miniMessage().stripTags(LEGACY_COLOR_PATTERN.matcher(text).replaceAll(""));
        } while (!text.equals(previous));
        return true;
    }

    private boolean canUseTextures(Player player, String text) {
        if (api.containsBridgeToken(text)) {
            return false;
        }

        // One character further each time, because two placeholders can share a "%".
        Matcher matcher = IMAGE_PLACEHOLDER_PATTERN.matcher(text);
        for (int from = 0; matcher.find(from); from = matcher.start() + 1) {
            // With another placeholder inside, the image is not known yet.
            boolean allowed = matcher.group(2).equals("{")
                    ? player.isOp() || player.hasPermission("*")
                    : api.canUseTextureInChat(player, matcher.group(1));
            if (!allowed) {
                return false;
            }
        }
        return true;
    }
}
