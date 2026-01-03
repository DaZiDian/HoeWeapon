package cn.dsmcc.hoeweapon.item;

import cn.dsmcc.hoeweapon.util.NBTUtil;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * 武器类
 */
public class Weapon {
    private String weaponId;
    private String weaponName;
    private Material material;
    private String displayName;
    
    private double power;
    private String ammoType;
    private double range;
    private double value;
    private double speed;
    private int magazine;
    private double cooldown;
    private double reload;
    private double spread;
    
    private boolean aimingEnabled;
    private double aimingFOV;
    private double aimingSpeed;
    private int aimingSlowLevel;
    
    private WeaponType weaponType;
    private boolean isMelee;
    
    public Weapon(String weaponId, String weaponName, Material material) {
        this.weaponId = weaponId;
        this.weaponName = weaponName;
        this.material = material;
        this.isMelee = false;
        this.aimingEnabled = true;
        this.aimingFOV = 20.0;
        this.aimingSpeed = 0.3;
        this.aimingSlowLevel = 2;
    }
    
    public ItemStack createItemStack() {
        int currentAmmo = isMelee ? 0 : magazine;
        ItemStack item = new ItemStack(material, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(displayName != null ? displayName : weaponName);
            
            List<String> lore = new ArrayList<>();
            lore.add("§7武器ID: " + weaponId);
            lore.add("§7伤害: " + String.format("%.2f", power));
            if (!isMelee) {
                lore.add("§7射程: " + String.format("%.2f", range) + " 方块");
                lore.add("§7弹夹: " + currentAmmo + " / " + magazine);
                lore.add("§7冷却: " + String.format("%.2f", cooldown) + " 秒");
                lore.add("§7换弹: " + String.format("%.2f", reload) + " 秒");
                lore.add("§7弹药: " + ammoType);
            } else {
                lore.add("§7冷却: " + String.format("%.2f", cooldown) + " 秒");
            }
            lore.add("§7价值: " + String.format("%.2f", value));
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        
        item = NBTUtil.setWeaponNBT(item, weaponId, power, ammoType != null ? ammoType : "", 
                                    range, magazine, currentAmmo, cooldown, reload, isMelee);
        
        if (!isMelee && item.getType().getMaxDurability() > 0) {
            int maxDurability = item.getType().getMaxDurability();
            double ammoRatio = (double) currentAmmo / magazine;
            int currentDurability = (int) (maxDurability * ammoRatio);
            int damage = maxDurability - currentDurability;
            
            try {
                org.bukkit.inventory.meta.Damageable damageable = (org.bukkit.inventory.meta.Damageable) item.getItemMeta();
                if (damageable != null) {
                    damageable.setDamage(damage);
                    item.setItemMeta((ItemMeta) damageable);
                }
            } catch (Exception e) {
            }
        }
        
        return item;
    }
    
    public static String getWeaponIdFromItem(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) {
            return null;
        }
        return NBTUtil.getWeaponId(item);
    }
    
    public String getWeaponId() { return weaponId; }
    public void setWeaponId(String weaponId) { this.weaponId = weaponId; }
    
    public String getWeaponName() { return weaponName; }
    public void setWeaponName(String weaponName) { this.weaponName = weaponName; }
    
    public Material getMaterial() { return material; }
    public void setMaterial(Material material) { this.material = material; }
    
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    
    public double getPower() { return power; }
    public void setPower(double power) { this.power = power; }
    
    public String getAmmoType() { return ammoType; }
    public void setAmmoType(String ammoType) { this.ammoType = ammoType; }
    
    public double getRange() { return range; }
    public void setRange(double range) { this.range = range; }
    
    public double getValue() { return value; }
    public void setValue(double value) { this.value = value; }
    
    public double getSpeed() { return speed; }
    public void setSpeed(double speed) { this.speed = speed; }
    
    public int getMagazine() { return magazine; }
    public void setMagazine(int magazine) { this.magazine = magazine; }
    
    public double getCooldown() { return cooldown; }
    public void setCooldown(double cooldown) { this.cooldown = cooldown; }
    
    public double getReload() { return reload; }
    public void setReload(double reload) { this.reload = reload; }
    
    public WeaponType getWeaponType() { return weaponType; }
    public void setWeaponType(WeaponType weaponType) { this.weaponType = weaponType; }
    
    public boolean isMelee() { return isMelee; }
    public void setMelee(boolean melee) { isMelee = melee; }
    
    public double getSpread() { return spread; }
    public void setSpread(double spread) { this.spread = spread; }
    
    public boolean isAimingEnabled() { return aimingEnabled; }
    public void setAimingEnabled(boolean aimingEnabled) { this.aimingEnabled = aimingEnabled; }
    
    public double getAimingFOV() { return aimingFOV; }
    public void setAimingFOV(double aimingFOV) { this.aimingFOV = aimingFOV; }
    
    public double getAimingSpeed() { return aimingSpeed; }
    public void setAimingSpeed(double aimingSpeed) { this.aimingSpeed = aimingSpeed; }
    
    public int getAimingSlowLevel() { return aimingSlowLevel; }
    public void setAimingSlowLevel(int aimingSlowLevel) { this.aimingSlowLevel = aimingSlowLevel; }
    
    public enum WeaponType {
        PISTOL,
        SUBMACHINE,
        FULL_AUTO,
        SHOTGUN,
        SNIPER,
        DAGGER
    }
}

