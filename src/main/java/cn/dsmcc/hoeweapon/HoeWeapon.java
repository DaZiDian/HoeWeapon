package cn.dsmcc.hoeweapon;

import cn.dsmcc.hoeweapon.handler.WeaponHandler;
import cn.dsmcc.hoeweapon.item.ItemConfigLoader;
import cn.dsmcc.hoeweapon.util.NBTUtil;
import org.bukkit.plugin.java.JavaPlugin;

public class HoeWeapon extends JavaPlugin {
    private ItemConfigLoader itemConfigLoader;
    private WeaponHandler weaponHandler;
    
    @Override
    public void onEnable() {
        NBTUtil.initialize(this);
        
        saveDefaultConfig();
        reloadConfig();
        
        itemConfigLoader = new ItemConfigLoader(this);
        itemConfigLoader.loadAll(getConfig());
        
        weaponHandler = new WeaponHandler(this, itemConfigLoader);
        getServer().getPluginManager().registerEvents(weaponHandler, this);
        
        getLogger().info("HoeWeapon 已启用");
    }
    
    @Override
    public void onDisable() {
        getLogger().info("HoeWeapon 已禁用");
    }
    
    public ItemConfigLoader getItemConfigLoader() {
        return itemConfigLoader;
    }
}

