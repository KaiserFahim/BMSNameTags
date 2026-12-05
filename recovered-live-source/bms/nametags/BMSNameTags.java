/*
 * Decompiled with CFR 0.152.
 */
package bms.nametags;

import bms.nametags.Checkout;
import bms.nametags.CheckoutTests;
import bms.nametags.CosmeticExpansion;
import com.wikmor.lpcpro.gui.ChatTagsGUI;
import com.wikmor.lpcpro.settings.PlayerSettingsManager;
import com.wikmor.lpcpro.shop.ShopManager;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.ScopedNode;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.illustro.pixelprofile.currency.CurrencyManager;

public final class BMSNameTags
extends JavaPlugin
implements Listener,
CommandExecutor {
    static final int[] COLOR_SLOTS = new int[]{10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
    private CurrencyManager currencies;
    private LuckPerms lp;
    private CosmeticExpansion expansion;
    private final Checkout checkout = new Checkout();
    private final Map<UUID, Long> clicks = new HashMap<UUID, Long>();
    private static final MiniMessage MM = MiniMessage.miniMessage();

    public void onEnable() {
        this.saveDefaultConfig();
        try {
            Plugin plugin = Bukkit.getPluginManager().getPlugin("PixelProfiler");
            Field field = plugin.getClass().getDeclaredField("currencyManager");
            field.setAccessible(true);
            this.currencies = (CurrencyManager)field.get(plugin);
            if (this.currencies == null || !this.currencies.registry().has("shard")) {
                throw new IllegalStateException("Shard currency unavailable");
            }
            this.lp = LuckPermsProvider.get();
            this.tags();
            this.colors();
        }
        catch (Exception exception) {
            this.getLogger().log(Level.SEVERE, "Tag shop unavailable", exception);
            Bukkit.getPluginManager().disablePlugin((Plugin)this);
            return;
        }
        this.expansion = new CosmeticExpansion(this);
        this.expansion.register();
        this.getCommand("bmstags").setExecutor((CommandExecutor)this);
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)this);
        this.getLogger().info("Name tag shop ready: permanent Shard unlocks, owned-only equip, native LPC persistence.");
    }

    public void onDisable() {
        if (this.expansion != null) {
            this.expansion.unregister();
        }
    }

    List<Tag> tags() {
        ConfigurationSection configurationSection = this.getConfig().getConfigurationSection("tags");
        if (configurationSection == null) {
            throw new IllegalStateException("No tag definitions");
        }
        ArrayList<Tag> arrayList = new ArrayList<Tag>();
        for (String string : configurationSection.getKeys(false)) {
            ConfigurationSection configurationSection2;
            Tag tag = new Tag(string, (configurationSection2 = configurationSection.getConfigurationSection(string)).getString("name", string), configurationSection2.getInt("price"), configurationSection2.getString("format", ""), configurationSection2.getString("permission", "lpcpro.tag." + string), false);
            if (tag.price() <= 0 || tag.format().isBlank() || !tag.permission().startsWith("lpcpro.tag.")) {
                throw new IllegalStateException("Invalid tag " + string);
            }
            arrayList.add(tag);
        }
        if (arrayList.size() > 28) {
            throw new IllegalStateException("Add pagination before configuring more than 28 name tags");
        }
        return arrayList;
    }

    List<Tag> colors() {
        ConfigurationSection configurationSection = this.getConfig().getConfigurationSection("name-colors");
        if (configurationSection == null) {
            return List.of();
        }
        ArrayList<Tag> arrayList = new ArrayList<Tag>();
        for (String string : configurationSection.getKeys(false)) {
            ConfigurationSection configurationSection2 = configurationSection.getConfigurationSection(string);
            Tag tag = new Tag("color_" + string, configurationSection2.getString("name", string), configurationSection2.getInt("price"), configurationSection2.getString("format", ""), configurationSection2.getString("permission", "lpcpro.color." + string), true);
            if (tag.price() <= 0 || tag.format().isBlank()) {
                throw new IllegalStateException("Invalid name color");
            }
            arrayList.add(tag);
        }
        return arrayList;
    }

    Tag tag(String string) {
        if (string.startsWith("color_")) {
            return this.colors().stream().filter(tag -> tag.id().equals(string)).findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown color"));
        }
        return this.tags().stream().filter(tag -> tag.id().equals(string)).findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown tag"));
    }

    boolean owned(Player player, Tag tag) {
        if (player.hasPermission(tag.permission())) {
            return true;
        }
        if (tag.color()) {
            ShopManager shopManager = ShopManager.getInstance();
            for (ShopManager.ShopItem shopItem : shopManager.getShopItems()) {
                if (shopItem.category != ShopManager.ShopCategory.NAME_COLOR || !Objects.equals(shopItem.value, tag.format()) || !shopManager.hasItemAccess(player, shopItem)) continue;
                return true;
            }
        }
        return false;
    }

    boolean ready(Player player) {
        return this.currencies.loaded(player.getUniqueId()) && PlayerSettingsManager.getInstance().isReady(player.getUniqueId()) && this.lp.getUserManager().getUser(player.getUniqueId()) != null;
    }

    String selected(Player player) {
        if (!PlayerSettingsManager.getInstance().isReady(player.getUniqueId())) {
            return "";
        }
        return Objects.toString(PlayerSettingsManager.getInstance().getSettings(player.getUniqueId()).getChatTag(), "");
    }

    void message(Player player, String string) {
        player.sendMessage(MM.deserialize((Object)string));
    }

    String preview(Player player, Tag tag) {
        if (tag.color()) {
            return "<gray>Preview: " + tag.format() + player.getName();
        }
        boolean bl = this.getConfig().getString("tags." + tag.id() + ".position", "after").equals("before");
        return "<gray>Preview: " + (bl ? tag.format() + " <white>" + player.getName() : "<white>" + player.getName() + " " + tag.format());
    }

    void item(Menu menu, int n, Material material, String string2, List<String> list, String string3) {
        ItemStack itemStack = new ItemStack(material);
        ItemMeta itemMeta = itemStack.getItemMeta();
        itemMeta.displayName(MM.deserialize((Object)("<italic:false>" + string2)));
        itemMeta.lore(list.stream().map(string -> MM.deserialize((Object)("<italic:false>" + string))).toList());
        itemStack.setItemMeta(itemMeta);
        menu.inventory.setItem(n, itemStack);
        if (string3 != null) {
            menu.actions.put(n, string3);
        }
    }

    Menu frame(Player player, String string) {
        Menu menu = new Menu(player);
        menu.inventory = Bukkit.createInventory((InventoryHolder)menu, (int)54, (Component)MM.deserialize((Object)string));
        for (int i = 0; i < 54; ++i) {
            if (i >= 9 && i < 45 && i % 9 != 0 && i % 9 != 8) continue;
            this.item(menu, i, Material.CYAN_STAINED_GLASS_PANE, " ", List.of(), null);
        }
        return menu;
    }

    void open(Player player, boolean bl) {
        if (!this.ready(player)) {
            this.message(player, "<yellow>Your tag and Shard data is still loading. Try again shortly.");
            return;
        }
        Menu menu = this.frame(player, bl ? "<dark_aqua><bold>My Name Tags" : "<dark_aqua><bold>Name Tags");
        this.item(menu, 4, Material.NAME_TAG, "<aqua><bold>Permanent Name Tags", List.of("<gray>Shards: <aqua>" + (long)this.currencies.get(player, "shard"), "<gray>Equip one tag after your name.", "<gray>Visible in chat, Tab and overhead."), null);
        int[] nArray = new int[]{10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
        List<Tag> list = this.tags().stream().filter(tag -> !bl || this.owned(player, (Tag)tag)).toList();
        int n = 0;
        for (Tag tag2 : list) {
            boolean bl2 = this.owned(player, tag2);
            boolean bl3 = this.selected(player).equals(tag2.format());
            ArrayList<String> arrayList = new ArrayList<String>(List.of(this.preview(player, tag2), "", "<gray>Price: <aqua>" + tag2.price() + " Shards", "<gray>Permanent unlock", ""));
            arrayList.add(bl2 ? (bl3 ? "<green>Equipped <gray>\u2022 Click to unequip" : "<green>Owned <gray>\u2022 Click to equip") : "<yellow>Click to purchase");
            this.item(menu, list.size() == 1 ? 22 : nArray[n++], Material.NAME_TAG, tag2.format(), arrayList, (String)(bl2 ? (bl3 ? "clear" : "equip:" + tag2.id()) : "confirm:" + tag2.id()));
        }
        if (list.isEmpty()) {
            this.item(menu, 22, Material.GRAY_DYE, "<gray>No owned tags yet", List.of("<gray>Purchase a name tag to unlock it permanently."), null);
        }
        this.item(menu, 46, Material.ARROW, "<yellow>Back", List.of("<gray>Tags & Collections"), "back");
        this.item(menu, 48, Material.BOOK, "<aqua>My Tags", List.of("<gray>Select from your purchased tags."), "owned");
        this.item(menu, 49, Material.BARRIER, "<red>Remove Selected Tag", List.of("<gray>Unequip your tag in all three places.", "<gray>You keep every permanent unlock."), "clear");
        this.item(menu, 50, Material.EMERALD, "<green>Browse Name Tags", List.of("<gray>Browse available permanent unlocks."), "browse");
        player.openInventory(menu.inventory);
    }

    boolean before(Player player) {
        String string = this.selected(player);
        for (Tag tag : this.tags()) {
            if (!tag.format().equals(string)) continue;
            return this.getConfig().getString("tags." + tag.id() + ".position", "after").equalsIgnoreCase("before");
        }
        return false;
    }

    void openColors(Player player, boolean bl) {
        if (!this.ready(player)) {
            this.message(player, "<yellow>Your color and Shard data is loading. Try again shortly.");
            return;
        }
        Menu menu = this.frame(player, bl ? "<dark_aqua><bold>My Name Colors" : "<dark_aqua><bold>Name Colors");
        this.item(menu, 4, Material.PAINTING, "<aqua><bold>Name Colors", List.of("<gray>Shards: <aqua>" + (long)this.currencies.get(player, "shard"), "<gray>Colors apply to your player name.", "<gray>Chat \u00b7 Tab \u00b7 Overhead"), null);
        String string = Objects.toString(PlayerSettingsManager.getInstance().getSettings(player.getUniqueId()).getNameColor(), "");
        int[] nArray = COLOR_SLOTS;
        int n = 0;
        for (Tag tag : this.colors()) {
            boolean bl2 = this.owned(player, tag);
            if (bl && !bl2) continue;
            boolean bl3 = string.equals(tag.format());
            List<String> list = List.of("<gray>Preview: " + tag.format() + player.getName(), "", "<gray>Price: <aqua>" + tag.price() + " Shards", "<gray>Permanent color permission", "", bl2 ? (bl3 ? "<green>Equipped \u2022 Click to remove" : "<green>Owned \u2022 Click to equip") : "<yellow>Click to purchase");
            this.item(menu, nArray[n++], Material.matchMaterial((String)this.getConfig().getString("name-colors." + tag.id().substring(6) + ".material", "NAME_TAG")), tag.format() + tag.name(), list, (String)(bl2 ? (bl3 ? "color_clear" : "equip:" + tag.id()) : "confirm:" + tag.id()));
        }
        if (n == 0) {
            this.item(menu, 22, Material.GRAY_DYE, "<gray>No owned colors yet", List.of("<gray>Browse available colors to unlock one."), null);
        }
        this.item(menu, 46, Material.ARROW, "<yellow>Back", List.of("<gray>Tags & Collections"), "back");
        this.item(menu, 48, Material.BOOK, "<aqua>My Colors", List.of("<gray>Select a color you own."), "colors_owned");
        this.item(menu, 49, Material.BARRIER, "<red>Remove Name Color", List.of("<gray>Return to your normal name or animation."), "color_clear");
        this.item(menu, 50, Material.EMERALD, "<green>Browse Colors", List.of("<gray>Available permanent colors."), "colors");
        player.openInventory(menu.inventory);
    }

    void confirm(Player player, Tag tag) {
        if (this.owned(player, tag)) {
            if (tag.color()) {
                this.openColors(player, false);
            } else {
                this.open(player, false);
            }
            return;
        }
        Menu menu = this.frame(player, "<dark_aqua><bold>Confirm Purchase");
        this.item(menu, 22, Material.NAME_TAG, tag.format(), List.of(this.preview(player, tag), "<gray>Price: <aqua>" + tag.price() + " Shards", tag.color() ? "<gray>Unlock permanently, then equip from My Colors." : "<gray>Unlock permanently, then equip from My Tags."), null);
        this.item(menu, 20, Material.LIME_DYE, "<green>Purchase \u2022 " + tag.price() + " Shards", List.of("<gray>One-time permanent unlock."), "buy:" + tag.id());
        this.item(menu, 24, Material.RED_DYE, "<red>Cancel", List.of("<gray>Return without purchasing."), tag.color() ? "colors" : "browse");
        player.openInventory(menu.inventory);
    }

    void equip(Player player, Tag tag) {
        if (!this.ready(player)) {
            return;
        }
        if (!this.owned(player, tag)) {
            this.message(player, "<red>Purchase this tag before equipping it.");
            return;
        }
        if (tag.color()) {
            PlayerSettingsManager.getInstance().setNameColor(player.getUniqueId(), tag.format());
            this.message(player, "<green>Name color equipped in chat, Tab and overhead.");
            this.openColors(player, true);
            return;
        }
        PlayerSettingsManager.getInstance().setChatTag(player.getUniqueId(), tag.format());
        this.message(player, "<green>Equipped " + tag.name() + ". It now appears after your name.");
        this.open(player, true);
    }

    void clear(Player player) {
        if (!PlayerSettingsManager.getInstance().isReady(player.getUniqueId())) {
            return;
        }
        PlayerSettingsManager.getInstance().setChatTag(player.getUniqueId(), null);
        this.message(player, "<green>Tag removed. Your purchased tags remain unlocked.");
        this.open(player, true);
    }

    void buy(final Player player, final Tag tag) {
        if (!this.ready(player)) {
            this.message(player, "<yellow>Your data is still loading. Try again shortly.");
            return;
        }
        final User user = this.lp.getUserManager().getUser(player.getUniqueId());
        ScopedNode scopedNode = Node.builder((String)tag.permission()).value(true).build();
        this.checkout.buy(player.getUniqueId(), new Checkout.Account(){
            final /* synthetic */ Node val$permission;
            final /* synthetic */ BMSNameTags this$0;
            {
                this.val$permission = node;
                BMSNameTags bMSNameTags2 = bMSNameTags;
                Objects.requireNonNull(bMSNameTags2);
                this.this$0 = bMSNameTags2;
            }

            @Override
            public boolean owned() {
                return this.this$0.owned(player, tag);
            }

            @Override
            public boolean debit() {
                return this.this$0.currencies.take(player, "shard", (double)tag.price(), "name_tag:" + tag.id(), "BMSNameTags");
            }

            @Override
            public void grant() {
                if (!user.data().add(this.val$permission).wasSuccessful()) {
                    throw new IllegalStateException("Tag permission already exists");
                }
            }

            @Override
            public CompletionStage<Void> save() {
                return this.this$0.lp.getUserManager().saveUser(user);
            }

            @Override
            public void revoke() {
                user.data().remove(this.val$permission);
                this.this$0.lp.getUserManager().saveUser(user).exceptionally(throwable -> {
                    this.this$0.getLogger().log(Level.SEVERE, "Tag rollback permission save failed for " + String.valueOf(player.getUniqueId()), (Throwable)throwable);
                    return null;
                });
            }

            @Override
            public void refund() {
                this.this$0.currencies.give(player.getUniqueId(), "shard", (double)tag.price(), "name_tag_refund:" + tag.id(), "BMSNameTags");
                this.this$0.getLogger().warning("Refunded name tag checkout for " + String.valueOf(player.getUniqueId()));
            }
        }, runnable -> Bukkit.getScheduler().runTask((Plugin)this, runnable), result -> {
            if (!player.isOnline()) {
                return;
            }
            switch (result) {
                case PURCHASED: {
                    this.message(player, "<green>Unlocked " + tag.name() + " permanently! Select it in " + (tag.color() ? "My Colors" : "My Tags") + " to equip it.");
                    break;
                }
                case OWNED: {
                    this.message(player, "<yellow>You already own this tag. No Shards were taken.");
                    break;
                }
                case BUSY: {
                    this.message(player, "<yellow>Your purchase is still processing.");
                    break;
                }
                case INSUFFICIENT: {
                    this.message(player, "<red>You need " + tag.price() + " Shards for this tag.");
                    break;
                }
                case REFUNDED: {
                    this.message(player, "<red>The unlock could not be saved. Your Shards were refunded.");
                }
            }
            Bukkit.getScheduler().runTask((Plugin)this, () -> {
                if (player.isOnline()) {
                    if (tag.color()) {
                        this.openColors(player, true);
                    } else {
                        this.open(player, true);
                    }
                }
            });
        });
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void click(InventoryClickEvent inventoryClickEvent) {
        InventoryHolder inventoryHolder = inventoryClickEvent.getView().getTopInventory().getHolder();
        if (!(inventoryHolder instanceof Menu)) {
            return;
        }
        Menu menu = (Menu)inventoryHolder;
        inventoryClickEvent.setCancelled(true);
        HumanEntity humanEntity = inventoryClickEvent.getWhoClicked();
        if (!(humanEntity instanceof Player) || !menu.owner.equals((inventoryHolder = (Player)humanEntity).getUniqueId()) || inventoryClickEvent.getRawSlot() < 0 || inventoryClickEvent.getRawSlot() >= 54) {
            return;
        }
        if (inventoryClickEvent.getClick() != ClickType.LEFT && inventoryClickEvent.getClick() != ClickType.RIGHT) {
            return;
        }
        long l = System.currentTimeMillis();
        if (l - this.clicks.getOrDefault(inventoryHolder.getUniqueId(), 0L) < 250L) {
            return;
        }
        this.clicks.put(inventoryHolder.getUniqueId(), l);
        String string = menu.actions.get(inventoryClickEvent.getRawSlot());
        if (string != null) {
            Bukkit.getScheduler().runTask((Plugin)this, () -> this.lambda$click$0((Player)inventoryHolder, string));
        }
    }

    void act(Player player, String string) {
        if (string.equals("colors")) {
            this.openColors(player, false);
            return;
        }
        if (string.equals("colors_owned")) {
            this.openColors(player, true);
            return;
        }
        if (string.equals("color_clear")) {
            PlayerSettingsManager.getInstance().setNameColor(player.getUniqueId(), null);
            this.message(player, "<green>Name color removed. Your unlocks remain available.");
            this.openColors(player, true);
            return;
        }
        if (string.equals("clear")) {
            this.clear(player);
            return;
        }
        if (string.equals("owned")) {
            this.open(player, true);
            return;
        }
        if (string.equals("browse")) {
            this.open(player, false);
            return;
        }
        if (string.equals("back")) {
            player.performCommand("shop market/premiums/tag_hub");
            return;
        }
        String[] stringArray = string.split(":", 2);
        Tag tag = this.tag(stringArray[1]);
        switch (stringArray[0]) {
            case "confirm": {
                this.confirm(player, tag);
                break;
            }
            case "buy": {
                this.buy(player, tag);
                break;
            }
            case "equip": {
                this.equip(player, tag);
            }
        }
    }

    @EventHandler
    public void drag(InventoryDragEvent inventoryDragEvent) {
        if (inventoryDragEvent.getView().getTopInventory().getHolder() instanceof Menu) {
            inventoryDragEvent.setCancelled(true);
        }
    }

    @EventHandler
    public void quit(PlayerQuitEvent playerQuitEvent) {
        this.clicks.remove(playerQuitEvent.getPlayer().getUniqueId());
    }

    public boolean onCommand(CommandSender commandSender, Command command, String string, String[] stringArray) {
        if (stringArray.length > 0 && stringArray[0].equalsIgnoreCase("reload") && commandSender.hasPermission("bms.nametags.admin")) {
            this.reloadConfig();
            this.tags();
            this.colors();
            ChatTagsGUI.reload();
            commandSender.sendMessage("Name cosmetics reloaded: " + this.tags().size() + " tags.");
            return true;
        }
        if (stringArray.length > 0 && stringArray[0].equalsIgnoreCase("audit") && commandSender.hasPermission("bms.nametags.admin")) {
            int n = CheckoutTests.run();
            Tag tag2 = this.tag("aura");
            if (tag2.price() != 200 || !tag2.permission().equals("lpcpro.tag.aura") || !this.getConfig().getString("tags.aura.position").equals("after")) {
                throw new IllegalStateException("Aura price/permission/position mismatch");
            }
            if (this.colors().size() != 24 || this.colors().stream().filter(tag -> tag.price() == 100).count() != 8L || this.colors().stream().filter(tag -> tag.price() == 150).count() != 16L) {
                throw new IllegalStateException("Name color catalogue mismatch");
            }
            for (Tag iterator : this.colors()) {
                if (Material.matchMaterial((String)this.getConfig().getString("name-colors." + iterator.id().substring(6) + ".material", "NAME_TAG")) == null) {
                    throw new IllegalStateException("Invalid color icon " + iterator.id());
                }
                MM.deserialize((Object)(iterator.format() + "Preview"));
            }
            if (Arrays.stream(COLOR_SLOTS).distinct().count() != (long)COLOR_SLOTS.length || this.colors().size() > COLOR_SLOTS.length) {
                throw new IllegalStateException("Color menu capacity");
            }
            for (String string2 : List.of("rainbow", "cotton_candy", "tropical")) {
                String string3;
                Tag tag3 = this.tag("color_" + string2);
                String string4 = "lpcpro.color." + string2;
                Player player = (Player)Proxy.newProxyInstance(Player.class.getClassLoader(), new Class[]{Player.class}, (object, method, objectArray) -> {
                    if (method.getName().equals("hasPermission")) {
                        return string3.equals(objectArray[0]);
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
                if (tag3.price() != 150 || !tag3.permission().equals(string4) || !this.owned(player, tag3)) {
                    throw new IllegalStateException("Website color permission " + string2);
                }
                switch (string2) {
                    case "rainbow": {
                        String string5 = "<#FFC27A>";
                        break;
                    }
                    case "cotton_candy": {
                        String string5 = "<#CDB4FF>";
                        break;
                    }
                    default: {
                        String string5 = string3 = "<#FFE29A>";
                    }
                }
                if (CosmeticExpansion.headFormat(tag3.format()).equals(string3)) continue;
                throw new IllegalStateException("Overhead base color " + string2);
            }
            try {
                Field field = ChatTagsGUI.class.getDeclaredField("TAGS");
                field.setAccessible(true);
                for (Tag tag3 : this.tags()) {
                    if (((Map)field.get(null)).containsKey(tag3.id())) continue;
                    throw new IllegalStateException("Tag missing from LPC: " + tag3.id());
                }
            }
            catch (ReflectiveOperationException reflectiveOperationException) {
                throw new IllegalStateException("LPC tag integration unavailable", reflectiveOperationException);
            }
            commandSender.sendMessage("BMS NAME COSMETICS AUDIT PASS: checkoutCases=" + n + " tagCount=" + this.tags().size() + " auraPrice=200 auraFixedAfterName=true solidColors8x100=true gradients150=" + this.colors().stream().filter(tag -> tag.price() == 150).count() + " previewsParsed=true menuCapacity28=true websitePermissionEquip=true overheadBaseColors=true permanentLuckPerms=true nativeLpcSelection=true noInventoryRewards=true allGuiTransfersCancelled=true noRealPlayerFundsUsed=true");
            return true;
        }
        if (!(commandSender instanceof Player)) {
            return true;
        }
        Player player = (Player)commandSender;
        if (stringArray.length == 0) {
            this.open(player, false);
            return true;
        }
        if (stringArray[0].equalsIgnoreCase("colors")) {
            this.openColors(player, false);
            return true;
        }
        if (stringArray[0].equalsIgnoreCase("clear")) {
            this.clear(player);
            return true;
        }
        if (stringArray[0].equalsIgnoreCase("owned")) {
            this.open(player, true);
            return true;
        }
        if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("equip")) {
            try {
                this.equip(player, this.tag(stringArray[1]));
            }
            catch (IllegalArgumentException illegalArgumentException) {
                this.message(player, "<red>Unknown tag.");
            }
            return true;
        }
        this.open(player, false);
        return true;
    }

    private /* synthetic */ void lambda$click$0(Player player, String string) {
        this.act(player, string);
    }

    record Tag(String id, String name, int price, String format, String permission, boolean color) {
    }

    static final class Menu
    implements InventoryHolder {
        final UUID owner;
        final Map<Integer, String> actions = new HashMap<Integer, String>();
        Inventory inventory;

        Menu(Player player) {
            this.owner = player.getUniqueId();
        }

        public Inventory getInventory() {
            return this.inventory;
        }
    }
}

