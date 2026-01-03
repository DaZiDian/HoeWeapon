package cn.dsmcc.hoeweapon.util;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * NBT工具类
 * 使用Bukkit 1.16.5的PersistentDataContainer API来存储和读取自定义数据
 */
public class NBTUtil {
    private static Plugin plugin;
    
    public static void initialize(Plugin pluginInstance) {
        plugin = pluginInstance;
    }
    
    private static NamespacedKey getWeaponIdKey() {
        return new NamespacedKey(plugin, "weapon_id");
    }
    private static NamespacedKey getAmmoIdKey() {
        return new NamespacedKey(plugin, "ammo_id");
    }
    private static NamespacedKey getWeaponPowerKey() {
        return new NamespacedKey(plugin, "weapon_power");
    }
    private static NamespacedKey getWeaponAmmoTypeKey() {
        return new NamespacedKey(plugin, "weapon_ammo_type");
    }
    private static NamespacedKey getWeaponRangeKey() {
        return new NamespacedKey(plugin, "weapon_range");
    }
    private static NamespacedKey getWeaponMagazineKey() {
        return new NamespacedKey(plugin, "weapon_magazine");
    }
    private static NamespacedKey getWeaponCurrentAmmoKey() {
        return new NamespacedKey(plugin, "weapon_current_ammo");
    }
    private static NamespacedKey getWeaponCooldownKey() {
        return new NamespacedKey(plugin, "weapon_cooldown");
    }
    private static NamespacedKey getWeaponReloadKey() {
        return new NamespacedKey(plugin, "weapon_reload");
    }
    private static NamespacedKey getWeaponIsMeleeKey() {
        return new NamespacedKey(plugin, "weapon_is_melee");
    }
    
    public static ItemStack setWeaponNBT(ItemStack item, String weaponId, double power, String ammoType, 
                                        double range, int magazine, int currentAmmo, double cooldown, 
                                        double reload, boolean isMelee) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        
        PersistentDataContainer container = meta.getPersistentDataContainer();
        container.set(getWeaponIdKey(), PersistentDataType.STRING, weaponId);
        container.set(getWeaponPowerKey(), PersistentDataType.DOUBLE, power);
        container.set(getWeaponAmmoTypeKey(), PersistentDataType.STRING, ammoType);
        container.set(getWeaponRangeKey(), PersistentDataType.DOUBLE, range);
        container.set(getWeaponMagazineKey(), PersistentDataType.INTEGER, magazine);
        container.set(getWeaponCurrentAmmoKey(), PersistentDataType.INTEGER, currentAmmo);
        container.set(getWeaponCooldownKey(), PersistentDataType.DOUBLE, cooldown);
        container.set(getWeaponReloadKey(), PersistentDataType.DOUBLE, reload);
        container.set(getWeaponIsMeleeKey(), PersistentDataType.INTEGER, isMelee ? 1 : 0);
        
        item.setItemMeta(meta);
        return item;
    }
    
    public static String getWeaponId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        PersistentDataContainer container = item.getItemMeta().getPersistentDataContainer();
        return container.get(getWeaponIdKey(), PersistentDataType.STRING);
    }
    
    public static Integer getWeaponCurrentAmmo(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        PersistentDataContainer container = item.getItemMeta().getPersistentDataContainer();
        return container.get(getWeaponCurrentAmmoKey(), PersistentDataType.INTEGER);
    }
    
    public static ItemStack setWeaponCurrentAmmo(ItemStack item, int currentAmmo) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        meta.getPersistentDataContainer().set(getWeaponCurrentAmmoKey(), PersistentDataType.INTEGER, currentAmmo);
        item.setItemMeta(meta);
        return item;
    }
    
    public static ItemStack setAmmoNBT(ItemStack item, String ammoId) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        meta.getPersistentDataContainer().set(getAmmoIdKey(), PersistentDataType.STRING, ammoId);
        item.setItemMeta(meta);
        return item;
    }
    
    public static String getAmmoId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        PersistentDataContainer container = item.getItemMeta().getPersistentDataContainer();
        return container.get(getAmmoIdKey(), PersistentDataType.STRING);
    }
}

