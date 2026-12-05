package bms.nametags;

import java.util.*;
import me.clip.placeholderapi.PlaceholderAPI;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import com.wikmor.lpcpro.gui.ChatTagsGUI;
import com.wikmor.lpcpro.settings.PlayerSettingsManager;

/** One selected LPC tag/color is rendered consistently in chat, Tab and nametags. */
public final class CosmeticExpansion extends PlaceholderExpansion {
    private final BMSNameTags plugin;
    private static final MiniMessage MM=MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY=LegacyComponentSerializer.builder().character('§').hexColors().useUnusualXRepeatedCharacterHexFormat().build();
    CosmeticExpansion(BMSNameTags plugin){this.plugin=plugin;}
    public String getIdentifier(){return "bmscosmetics";}
    public String getAuthor(){return "BMS";}
    public String getVersion(){return "1.2.2";}
    public boolean persist(){return true;}
    static String legacy(String mini){return mini==null||mini.isEmpty()?"":LEGACY.serialize(MM.deserialize(mini));}
    static String headFormat(String color){
        if(color==null)return null;
        return switch(color){
            case "<gradient:#FF8A8A:#FFC27A:#FFF08A:#8CFFA0:#8CD8FF:#C7A3FF>" -> "<#FFC27A>";
            case "<gradient:#FFA8E0:#CDB4FF:#9BE1FF>" -> "<#CDB4FF>";
            case "<gradient:#FFB199:#FFE29A:#8DF0C8>" -> "<#FFE29A>";
            default -> color;
        };
    }
    public String onPlaceholderRequest(Player player,String parameter){
        if(player==null)return "";
        var settings=PlayerSettingsManager.getInstance();if(!settings.isReady(player.getUniqueId()))return parameter.equals("name")?player.getName():"";
        if(parameter.startsWith("tag_")){
            String format=ChatTagsGUI.getEffectiveTag(player,plugin.selected(player));String tag=legacy(format);
            if(tag.isEmpty())return "";boolean before=plugin.before(player);
            return switch(parameter){case "tag_before"->before?tag:"";case "tag_prefix"->before?tag+" ":"";case "tag_after"->before?"":" "+tag;default->"";};
        }
        String color=settings.getSettings(player.getUniqueId()).getNameColor();
        if(parameter.equals("head_color")){
            if(color==null||color.isEmpty())return PlaceholderAPI.setPlaceholders(player,"%glowplayerspro_color%");
            String code=legacy(headFormat(color)+"X");return code.substring(0,code.length()-1);
        }
        if(parameter.equals("name")){
            String animated=PlaceholderAPI.setPlaceholders(player,"%pixelprofiler_animated_title%");
            if(animated==null||animated.isBlank()||animated.contains("%pixelprofiler_"))animated=player.getName();
            if(color==null||color.isEmpty())return animated;
            String plain=org.bukkit.ChatColor.stripColor(animated).replaceAll("(?i)&(?:#[0-9a-f]{6}|[0-9a-fk-or])","");
            return legacy(color+MM.escapeTags(plain));
        }
        return "";
    }
}
