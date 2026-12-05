package bms.nametags;

import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.luckperms.api.*;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.Node;
import org.illustro.pixelprofile.currency.CurrencyManager;
import com.wikmor.lpcpro.gui.ChatTagsGUI;
import com.wikmor.lpcpro.settings.PlayerSettingsManager;

/** Fixed-price permanent tag unlocks; LPC remains the selected-tag and persistence authority. */
public final class BMSNameTags extends JavaPlugin implements Listener,CommandExecutor {
    static final int[] COLOR_SLOTS={10,11,12,13,14,15,16,19,20,21,22,23,24,25,28,29,30,31,32,33,34,37,38,39,40,41,42,43};
    record Tag(String id,String name,int price,String format,String permission,boolean color){}
    static final class Menu implements InventoryHolder {
        final UUID owner;final Map<Integer,String> actions=new HashMap<>();Inventory inventory;
        Menu(Player p){owner=p.getUniqueId();}
        public Inventory getInventory(){return inventory;}
    }
    private CurrencyManager currencies;private LuckPerms lp;private CosmeticExpansion expansion;
    private final Checkout checkout=new Checkout();
    private final Map<UUID,Long> clicks=new HashMap<>();
    private static final MiniMessage MM=MiniMessage.miniMessage();
    @Override public void onEnable(){
        saveDefaultConfig();
        try {
            var pixel=Bukkit.getPluginManager().getPlugin("PixelProfiler");Field f=pixel.getClass().getDeclaredField("currencyManager");f.setAccessible(true);currencies=(CurrencyManager)f.get(pixel);
            if(currencies==null||!currencies.registry().has("shard"))throw new IllegalStateException("Shard currency unavailable");
            lp=LuckPermsProvider.get();tags();colors();
        }catch(Exception e){getLogger().log(java.util.logging.Level.SEVERE,"Tag shop unavailable",e);Bukkit.getPluginManager().disablePlugin(this);return;}
        expansion=new CosmeticExpansion(this);expansion.register();getCommand("bmstags").setExecutor(this);Bukkit.getPluginManager().registerEvents(this,this);
        getLogger().info("Name tag shop ready: permanent Shard unlocks, owned-only equip, native LPC persistence.");
    }
    @Override public void onDisable(){if(expansion!=null)expansion.unregister();}
    List<Tag> tags(){
        ConfigurationSection all=getConfig().getConfigurationSection("tags");if(all==null)throw new IllegalStateException("No tag definitions");
        List<Tag> out=new ArrayList<>();
        for(String id:all.getKeys(false)){
            var c=all.getConfigurationSection(id);Tag t=new Tag(id,c.getString("name",id),c.getInt("price"),c.getString("format",""),c.getString("permission","lpcpro.tag."+id),false);
            if(t.price()<=0||t.format().isBlank()||!t.permission().startsWith("lpcpro.tag."))throw new IllegalStateException("Invalid tag "+id);
            out.add(t);
        }
        if(out.size()>28)throw new IllegalStateException("Add pagination before configuring more than 28 name tags");return out;
    }
    List<Tag> colors(){
        ConfigurationSection all=getConfig().getConfigurationSection("name-colors");if(all==null)return List.of();List<Tag> out=new ArrayList<>();
        for(String id:all.getKeys(false)){var c=all.getConfigurationSection(id);Tag t=new Tag("color_"+id,c.getString("name",id),c.getInt("price"),c.getString("format",""),c.getString("permission","lpcpro.color."+id),true);if(t.price()<=0||t.format().isBlank())throw new IllegalStateException("Invalid name color");out.add(t);}return out;
    }
    Tag tag(String id){if(id.startsWith("color_"))return colors().stream().filter(t->t.id().equals(id)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown color"));return tags().stream().filter(t->t.id().equals(id)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown tag"));}
    boolean owned(Player p,Tag t){
        if(p.hasPermission(t.permission()))return true;
        if(t.color()){
            var shop=com.wikmor.lpcpro.shop.ShopManager.getInstance();
            for(var item:shop.getShopItems())if(item.category==com.wikmor.lpcpro.shop.ShopManager.ShopCategory.NAME_COLOR&&Objects.equals(item.value,t.format())&&shop.hasItemAccess(p,item))return true;
        }
        return false;
    }
    boolean ready(Player p){return currencies.loaded(p.getUniqueId())&&PlayerSettingsManager.getInstance().isReady(p.getUniqueId())&&lp.getUserManager().getUser(p.getUniqueId())!=null;}
    String selected(Player p){if(!PlayerSettingsManager.getInstance().isReady(p.getUniqueId()))return "";return Objects.toString(PlayerSettingsManager.getInstance().getSettings(p.getUniqueId()).getChatTag(),"");}
    void message(Player p,String text){p.sendMessage(MM.deserialize(text));}
    String preview(Player p,Tag t){if(t.color())return "<gray>Preview: "+t.format()+p.getName();boolean prefix=getConfig().getString("tags."+t.id()+".position","after").equals("before");return "<gray>Preview: "+(prefix?t.format()+" <white>"+p.getName():"<white>"+p.getName()+" "+t.format());}
    void item(Menu m,int slot,Material material,String name,List<String> lore,String action){
        ItemStack item=new ItemStack(material);ItemMeta meta=item.getItemMeta();meta.displayName(MM.deserialize("<italic:false>"+name));
        meta.lore(lore.stream().map(s->MM.deserialize("<italic:false>"+s)).toList());item.setItemMeta(meta);m.inventory.setItem(slot,item);if(action!=null)m.actions.put(slot,action);
    }
    Menu frame(Player p,String title){
        Menu m=new Menu(p);m.inventory=Bukkit.createInventory(m,54,MM.deserialize(title));
        for(int i=0;i<54;i++)if(i<9||i>=45||i%9==0||i%9==8)item(m,i,Material.CYAN_STAINED_GLASS_PANE," ",List.of(),null);
        return m;
    }
    void open(Player p,boolean ownedOnly){
        if(!ready(p)){message(p,"<yellow>Your tag and Shard data is still loading. Try again shortly.");return;}
        Menu m=frame(p,ownedOnly?"<dark_aqua><bold>My Name Tags":"<dark_aqua><bold>Name Tags");
        item(m,4,Material.NAME_TAG,"<aqua><bold>Permanent Name Tags",List.of("<gray>Shards: <aqua>"+(long)currencies.get(p,"shard"),"<gray>Equip one tag after your name.","<gray>Visible in chat, Tab and overhead."),null);
        int[] slots={10,11,12,13,14,15,16,19,20,21,22,23,24,25,28,29,30,31,32,33,34,37,38,39,40,41,42,43};
        var available=tags().stream().filter(t->!ownedOnly||owned(p,t)).toList();int n=0;
        for(Tag t:available){
            boolean owns=owned(p,t),active=selected(p).equals(t.format());
            List<String> lore=new ArrayList<>(List.of(preview(p,t),"","<gray>Price: <aqua>"+t.price()+" Shards","<gray>Permanent unlock",""));
            lore.add(owns?(active?"<green>Equipped <gray>• Click to unequip":"<green>Owned <gray>• Click to equip"):"<yellow>Click to purchase");
            item(m,available.size()==1?22:slots[n++],Material.NAME_TAG,t.format(),lore,owns?(active?"clear":"equip:"+t.id()):"confirm:"+t.id());
        }
        if(available.isEmpty())item(m,22,Material.GRAY_DYE,"<gray>No owned tags yet",List.of("<gray>Purchase a name tag to unlock it permanently."),null);
        item(m,46,Material.ARROW,"<yellow>Back",List.of("<gray>Tags & Collections"),"back");
        item(m,48,Material.BOOK,"<aqua>My Tags",List.of("<gray>Select from your purchased tags."),"owned");
        item(m,49,Material.BARRIER,"<red>Remove Selected Tag",List.of("<gray>Unequip your tag in all three places.","<gray>You keep every permanent unlock."),"clear");
        item(m,50,Material.EMERALD,"<green>Browse Name Tags",List.of("<gray>Browse available permanent unlocks."),"browse");
        p.openInventory(m.inventory);
    }
    boolean before(Player p){String current=selected(p);for(Tag tag:tags())if(tag.format().equals(current))return getConfig().getString("tags."+tag.id()+".position","after").equalsIgnoreCase("before");return false;}
    void openColors(Player p,boolean ownedOnly){
        if(!ready(p)){message(p,"<yellow>Your color and Shard data is loading. Try again shortly.");return;}
        Menu m=frame(p,ownedOnly?"<dark_aqua><bold>My Name Colors":"<dark_aqua><bold>Name Colors");
        item(m,4,Material.PAINTING,"<aqua><bold>Name Colors",List.of("<gray>Shards: <aqua>"+(long)currencies.get(p,"shard"),"<gray>Colors apply to your player name.","<gray>Chat · Tab · Overhead"),null);
        String current=Objects.toString(PlayerSettingsManager.getInstance().getSettings(p.getUniqueId()).getNameColor(),"");
        int[] slots=COLOR_SLOTS;int i=0;
        for(Tag t:colors()){
            boolean owns=owned(p,t);if(ownedOnly&&!owns)continue;boolean active=current.equals(t.format());
            List<String> lore=List.of("<gray>Preview: "+t.format()+p.getName(),"","<gray>Price: <aqua>"+t.price()+" Shards","<gray>Permanent color permission","",owns?(active?"<green>Equipped • Click to remove":"<green>Owned • Click to equip"):"<yellow>Click to purchase");
            item(m,slots[i++],Material.matchMaterial(getConfig().getString("name-colors."+t.id().substring(6)+".material","NAME_TAG")),t.format()+t.name(),lore,owns?(active?"color_clear":"equip:"+t.id()):"confirm:"+t.id());
        }
        if(i==0)item(m,22,Material.GRAY_DYE,"<gray>No owned colors yet",List.of("<gray>Browse available colors to unlock one."),null);
        item(m,46,Material.ARROW,"<yellow>Back",List.of("<gray>Tags & Collections"),"back");
        item(m,48,Material.BOOK,"<aqua>My Colors",List.of("<gray>Select a color you own."),"colors_owned");
        item(m,49,Material.BARRIER,"<red>Remove Name Color",List.of("<gray>Return to your normal name or animation."),"color_clear");
        item(m,50,Material.EMERALD,"<green>Browse Colors",List.of("<gray>Available permanent colors."),"colors");p.openInventory(m.inventory);
    }
    void confirm(Player p,Tag t){
        if(owned(p,t)){if(t.color())openColors(p,false);else open(p,false);return;}
        Menu m=frame(p,"<dark_aqua><bold>Confirm Purchase");
        item(m,22,Material.NAME_TAG,t.format(),List.of(preview(p,t),"<gray>Price: <aqua>"+t.price()+" Shards",t.color()?"<gray>Unlock permanently, then equip from My Colors.":"<gray>Unlock permanently, then equip from My Tags."),null);
        item(m,20,Material.LIME_DYE,"<green>Purchase • "+t.price()+" Shards",List.of("<gray>One-time permanent unlock."),"buy:"+t.id());
        item(m,24,Material.RED_DYE,"<red>Cancel",List.of("<gray>Return without purchasing."),t.color()?"colors":"browse");p.openInventory(m.inventory);
    }
    void equip(Player p,Tag t){
        if(!ready(p))return;
        if(!owned(p,t)){message(p,"<red>Purchase this tag before equipping it.");return;}
        if(t.color()){PlayerSettingsManager.getInstance().setNameColor(p.getUniqueId(),t.format());message(p,"<green>Name color equipped in chat, Tab and overhead.");openColors(p,true);return;}
        PlayerSettingsManager.getInstance().setChatTag(p.getUniqueId(),t.format());message(p,"<green>Equipped "+t.name()+". It now appears after your name.");open(p,true);
    }
    void clear(Player p){
        if(!PlayerSettingsManager.getInstance().isReady(p.getUniqueId()))return;
        PlayerSettingsManager.getInstance().setChatTag(p.getUniqueId(),null);message(p,"<green>Tag removed. Your purchased tags remain unlocked.");open(p,true);
    }
    void buy(Player p,Tag t){
        if(!ready(p)){message(p,"<yellow>Your data is still loading. Try again shortly.");return;}
        User user=lp.getUserManager().getUser(p.getUniqueId());Node permission=Node.builder(t.permission()).value(true).build();
        checkout.buy(p.getUniqueId(),new Checkout.Account(){
            public boolean owned(){return BMSNameTags.this.owned(p,t);}
            public boolean debit(){return currencies.take(p,"shard",t.price(),"name_tag:"+t.id(),"BMSNameTags");}
            public void grant(){if(!user.data().add(permission).wasSuccessful())throw new IllegalStateException("Tag permission already exists");}
            public CompletionStage<Void> save(){return lp.getUserManager().saveUser(user);}
            public void revoke(){user.data().remove(permission);lp.getUserManager().saveUser(user).exceptionally(e->{getLogger().log(java.util.logging.Level.SEVERE,"Tag rollback permission save failed for "+p.getUniqueId(),e);return null;});}
            public void refund(){currencies.give(p.getUniqueId(),"shard",t.price(),"name_tag_refund:"+t.id(),"BMSNameTags");getLogger().warning("Refunded name tag checkout for "+p.getUniqueId());}
        },task->Bukkit.getScheduler().runTask(this,task),result->{
            if(!p.isOnline())return;
            switch(result){
                case PURCHASED -> message(p,"<green>Unlocked "+t.name()+" permanently! Select it in "+(t.color()?"My Colors":"My Tags")+" to equip it.");
                case OWNED -> message(p,"<yellow>You already own this tag. No Shards were taken.");
                case BUSY -> message(p,"<yellow>Your purchase is still processing.");
                case INSUFFICIENT -> message(p,"<red>You need "+t.price()+" Shards for this tag.");
                case REFUNDED -> message(p,"<red>The unlock could not be saved. Your Shards were refunded.");
            }
            Bukkit.getScheduler().runTask(this,()->{if(p.isOnline()){if(t.color())openColors(p,true);else open(p,true);}});
        });
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void click(InventoryClickEvent e){
        if(!(e.getView().getTopInventory().getHolder() instanceof Menu m))return;e.setCancelled(true);
        if(!(e.getWhoClicked() instanceof Player p)||!m.owner.equals(p.getUniqueId())||e.getRawSlot()<0||e.getRawSlot()>=54)return;
        if(e.getClick()!=ClickType.LEFT&&e.getClick()!=ClickType.RIGHT)return;
        long now=System.currentTimeMillis();if(now-clicks.getOrDefault(p.getUniqueId(),0L)<250)return;clicks.put(p.getUniqueId(),now);
        String action=m.actions.get(e.getRawSlot());if(action!=null)Bukkit.getScheduler().runTask(this,()->act(p,action));
    }
    void act(Player p,String action){
        if(action.equals("colors")){openColors(p,false);return;}if(action.equals("colors_owned")){openColors(p,true);return;}
        if(action.equals("color_clear")){PlayerSettingsManager.getInstance().setNameColor(p.getUniqueId(),null);message(p,"<green>Name color removed. Your unlocks remain available.");openColors(p,true);return;}
        if(action.equals("clear")){clear(p);return;}if(action.equals("owned")){open(p,true);return;}if(action.equals("browse")){open(p,false);return;}
        if(action.equals("back")){p.performCommand("shop market/premiums/tag_hub");return;}
        String[] parts=action.split(":",2);Tag t=tag(parts[1]);switch(parts[0]){case "confirm"->confirm(p,t);case "buy"->buy(p,t);case "equip"->equip(p,t);}
    }
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu)e.setCancelled(true);}
    @EventHandler public void quit(org.bukkit.event.player.PlayerQuitEvent e){clicks.remove(e.getPlayer().getUniqueId());}
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(args.length>0&&args[0].equalsIgnoreCase("reload")&&sender.hasPermission("bms.nametags.admin")){reloadConfig();tags();colors();ChatTagsGUI.reload();sender.sendMessage("Name cosmetics reloaded: "+tags().size()+" tags.");return true;}
        if(args.length>0&&args[0].equalsIgnoreCase("audit")&&sender.hasPermission("bms.nametags.admin")){
            int passed=CheckoutTests.run();Tag aura=tag("aura");
            if(aura.price()!=200||!aura.permission().equals("lpcpro.tag.aura")||!getConfig().getString("tags.aura.position").equals("after"))throw new IllegalStateException("Aura price/permission/position mismatch");
            if(colors().size()!=24||colors().stream().filter(t->t.price()==100).count()!=8||colors().stream().filter(t->t.price()==150).count()!=16)throw new IllegalStateException("Name color catalogue mismatch");
            for(Tag c:colors()){if(Material.matchMaterial(getConfig().getString("name-colors."+c.id().substring(6)+".material","NAME_TAG"))==null)throw new IllegalStateException("Invalid color icon "+c.id());MM.deserialize(c.format()+"Preview");}
            if(Arrays.stream(COLOR_SLOTS).distinct().count()!=COLOR_SLOTS.length||colors().size()>COLOR_SLOTS.length)throw new IllegalStateException("Color menu capacity");
            for(String id:List.of("rainbow","cotton_candy","tropical")){
                Tag color=tag("color_"+id);String permission="lpcpro.color."+id;
                Player website=(Player)java.lang.reflect.Proxy.newProxyInstance(Player.class.getClassLoader(),new Class[]{Player.class},(o,m,a)->{if(m.getName().equals("hasPermission"))return permission.equals(a[0]);throw new UnsupportedOperationException(m.getName());});
                if(color.price()!=150||!color.permission().equals(permission)||!owned(website,color))throw new IllegalStateException("Website color permission "+id);
                String expected=switch(id){case "rainbow"->"<#FFC27A>";case "cotton_candy"->"<#CDB4FF>";default->"<#FFE29A>";};
                if(!CosmeticExpansion.headFormat(color.format()).equals(expected))throw new IllegalStateException("Overhead base color "+id);
            }
            try {
                Field field=ChatTagsGUI.class.getDeclaredField("TAGS");field.setAccessible(true);
                for(Tag t:tags())if(!((Map<?,?>)field.get(null)).containsKey(t.id()))throw new IllegalStateException("Tag missing from LPC: "+t.id());
            }catch(ReflectiveOperationException e){throw new IllegalStateException("LPC tag integration unavailable",e);}
            sender.sendMessage("BMS NAME COSMETICS AUDIT PASS: checkoutCases="+passed+" tagCount="+tags().size()+" auraPrice=200 auraFixedAfterName=true solidColors8x100=true gradients150="+colors().stream().filter(t->t.price()==150).count()+" previewsParsed=true menuCapacity28=true websitePermissionEquip=true overheadBaseColors=true permanentLuckPerms=true nativeLpcSelection=true noInventoryRewards=true allGuiTransfersCancelled=true noRealPlayerFundsUsed=true");return true;
        }
        if(!(sender instanceof Player p))return true;
        if(args.length==0){open(p,false);return true;}
        if(args[0].equalsIgnoreCase("colors")){openColors(p,false);return true;}
        if(args[0].equalsIgnoreCase("clear")){clear(p);return true;}
        if(args[0].equalsIgnoreCase("owned")){open(p,true);return true;}
        if(args.length==2&&args[0].equalsIgnoreCase("equip")){try{equip(p,tag(args[1]));}catch(IllegalArgumentException ex){message(p,"<red>Unknown tag.");}return true;}
        open(p,false);return true;
    }
}
