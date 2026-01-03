package cn.dsmcc.hoeweapon.item;

import cn.dsmcc.hoeweapon.util.NBTUtil;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * 弹药类
 */
public class Ammo {
    private String ammoId;
    private String ammoName;
    private Material material;
    private String displayName;
    
    private double value;
    private double multiple;
    
    public Ammo(String ammoId, String ammoName, Material material) {
        this.ammoId = ammoId;
        this.ammoName = ammoName;
        this.material = material;
    }
    
    public ItemStack createItemStack(int amount) {
        ItemStack item = new ItemStack(material, amount);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(displayName != null ? displayName : ammoName);
            
            List<String> lore = new ArrayList<>();
            lore.add("§7弹药ID: " + ammoId);
            lore.add("§7伤害倍率: " + String.format("%.2f", multiple));
            lore.add("§7价值: " + String.format("%.2f", value) + " / 发");
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        
        item = NBTUtil.setAmmoNBT(item, ammoId);
        return item;
    }
    
    public static String getAmmoIdFromItem(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) {
            return null;
        }
        return NBTUtil.getAmmoId(item);
    }
    
    public double calculateDamage(double weaponPower) {
        return Math.round((weaponPower * multiple) * 100.0) / 100.0;
    }
    
    public String getAmmoId() { return ammoId; }
    public void setAmmoId(String ammoId) { this.ammoId = ammoId; }
    
    public String getAmmoName() { return ammoName; }
    public void setAmmoName(String ammoName) { this.ammoName = ammoName; }
    
    public Material getMaterial() { return material; }
    public void setMaterial(Material material) { this.material = material; }
    
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    
    public double getValue() { return value; }
    public void setValue(double value) { this.value = value; }
    
    public double getMultiple() { return multiple; }
    public void setMultiple(double multiple) { this.multiple = multiple; }
}

