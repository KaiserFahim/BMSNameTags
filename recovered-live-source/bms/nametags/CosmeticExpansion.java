/*
 * Decompiled with CFR 0.152.
 */
package bms.nametags;

import bms.nametags.BMSNameTags;
import com.wikmor.lpcpro.gui.ChatTagsGUI;
import com.wikmor.lpcpro.settings.PlayerSettingsManager;
import me.clip.placeholderapi.PlaceholderAPI;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class CosmeticExpansion
extends PlaceholderExpansion {
    private final BMSNameTags plugin;
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder().character('\u00a7').hexColors().useUnusualXRepeatedCharacterHexFormat().build();

    CosmeticExpansion(BMSNameTags bMSNameTags) {
        this.plugin = bMSNameTags;
    }

    public String getIdentifier() {
        return "bmscosmetics";
    }

    public String getAuthor() {
        return "BMS";
    }

    public String getVersion() {
        return "1.2.2";
    }

    public boolean persist() {
        return true;
    }

    static String legacy(String string) {
        return string == null || string.isEmpty() ? "" : LEGACY.serialize(MM.deserialize((Object)string));
    }

    static String headFormat(String string) {
        if (string == null) {
            return null;
        }
        return switch (string) {
            case "<gradient:#FF8A8A:#FFC27A:#FFF08A:#8CFFA0:#8CD8FF:#C7A3FF>" -> "<#FFC27A>";
            case "<gradient:#FFA8E0:#CDB4FF:#9BE1FF>" -> "<#CDB4FF>";
            case "<gradient:#FFB199:#FFE29A:#8DF0C8>" -> "<#FFE29A>";
            default -> string;
        };
    }

    public String onPlaceholderRequest(Player player, String string) {
        if (player == null) {
            return "";
        }
        PlayerSettingsManager playerSettingsManager = PlayerSettingsManager.getInstance();
        if (!playerSettingsManager.isReady(player.getUniqueId())) {
            return string.equals("name") ? player.getName() : "";
        }
        if (string.startsWith("tag_")) {
            String string2 = ChatTagsGUI.getEffectiveTag((Player)player, (String)this.plugin.selected(player));
            String string3 = CosmeticExpansion.legacy(string2);
            if (string3.isEmpty()) {
                return "";
            }
            boolean bl = this.plugin.before(player);
            return switch (string) {
                case "tag_before" -> {
                    if (bl) {
                        yield string3;
                    }
                    yield "";
                }
                case "tag_prefix" -> {
                    if (bl) {
                        yield string3 + " ";
                    }
                    yield "";
                }
                case "tag_after" -> {
                    if (bl) {
                        yield "";
                    }
                    yield " " + string3;
                }
                default -> "";
            };
        }
        String string4 = playerSettingsManager.getSettings(player.getUniqueId()).getNameColor();
        if (string.equals("head_color")) {
            if (string4 == null || string4.isEmpty()) {
                return PlaceholderAPI.setPlaceholders((Player)player, (String)"%glowplayerspro_color%");
            }
            String string5 = CosmeticExpansion.legacy(CosmeticExpansion.headFormat(string4) + "X");
            return string5.substring(0, string5.length() - 1);
        }
        if (string.equals("name")) {
            String string6 = PlaceholderAPI.setPlaceholders((Player)player, (String)"%pixelprofiler_animated_title%");
            if (string6 == null || string6.isBlank() || string6.contains("%pixelprofiler_")) {
                string6 = player.getName();
            }
            if (string4 == null || string4.isEmpty()) {
                return string6;
            }
            String string7 = ChatColor.stripColor((String)string6).replaceAll("(?i)&(?:#[0-9a-f]{6}|[0-9a-fk-or])", "");
            return CosmeticExpansion.legacy(string4 + MM.escapeTags(string7));
        }
        return "";
    }
}

