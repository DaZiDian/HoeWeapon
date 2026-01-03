package cn.dsmcc.hoeweapon.item;

import org.bukkit.Material;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;

/**
 * 物品配置加载器
 * 从YAML配置文件中加载武器和弹药配置
 */
public class ItemConfigLoader {
    private final Plugin plugin;
    
    private final Map<String, Weapon> weapons = new HashMap<>();
    private final Map<String, Ammo> ammos = new HashMap<>();
    
    public ItemConfigLoader(Plugin plugin) {
        this.plugin = plugin;
    }
    
    public void loadAll(org.bukkit.configuration.file.FileConfiguration config) {
        weapons.clear();
        ammos.clear();
        
        if (config == null) {
            plugin.getLogger().warning("配置文件为空，无法加载物品配置");
            return;
        }
        
        plugin.getLogger().info("开始加载物品配置...");
        
        loadWeapons(config);
        loadAmmos(config);
        
        plugin.getLogger().info("物品配置加载完成: " + 
            weapons.size() + " 武器, " + 
            ammos.size() + " 弹药");
    }
    
    private void loadWeapons(org.bukkit.configuration.file.FileConfiguration config) {
        if (!config.contains("weapons")) {
            plugin.getLogger().warning("武器配置不存在");
            return;
        }
        
        org.bukkit.configuration.ConfigurationSection weaponsSection = config.getConfigurationSection("weapons");
        if (weaponsSection == null) {
            plugin.getLogger().warning("武器配置格式错误");
            return;
        }
        
        if (weaponsSection.contains("guns")) {
            org.bukkit.configuration.ConfigurationSection gunsSection = weaponsSection.getConfigurationSection("guns");
            if (gunsSection != null) {
                loadGunsCategory(gunsSection);
            }
        }
        
        if (weaponsSection.contains("dagger")) {
            org.bukkit.configuration.ConfigurationSection daggerSection = weaponsSection.getConfigurationSection("dagger");
            if (daggerSection != null) {
                loadDaggerCategory(daggerSection);
            }
        }
    }
    
    private void loadGunsCategory(org.bukkit.configuration.ConfigurationSection gunsSection) {
        for (String type : gunsSection.getKeys(false)) {
            org.bukkit.configuration.ConfigurationSection typeSection = gunsSection.getConfigurationSection(type);
            if (typeSection == null) continue;
            
            for (String weaponId : typeSection.getKeys(false)) {
                org.bukkit.configuration.ConfigurationSection weaponSection = typeSection.getConfigurationSection(weaponId);
                if (weaponSection == null) continue;
                
                Weapon weapon = new Weapon(weaponId, weaponId, parseMaterial(weaponSection.getString("material")));
                
                weapon.setPower(weaponSection.getDouble("power", 0.0));
                weapon.setAmmoType(weaponSection.getString("ammo", ""));
                weapon.setRange(weaponSection.getDouble("range", 0.0));
                weapon.setValue(weaponSection.getDouble("value", 0.0));
                weapon.setSpeed(weaponSection.getDouble("speed", 0.5));
                weapon.setMagazine(weaponSection.getInt("magazine", 0));
                weapon.setCooldown(weaponSection.getDouble("cooldown", 0.5));
                weapon.setReload(weaponSection.getDouble("reload", 2.0));
                
                double defaultSpread = 0.0;
                if (type.equals("shotgun")) {
                    defaultSpread = 0.3;
                } else if (type.equals("submachine")) {
                    defaultSpread = 0.1;
                } else if (type.equals("full_auto")) {
                    defaultSpread = 0.05;
                } else if (type.equals("pistol")) {
                    defaultSpread = 0.03;
                } else if (type.equals("sniper")) {
                    defaultSpread = 0.0;
                }
                weapon.setSpread(weaponSection.getDouble("spread", defaultSpread));
                
                boolean defaultAimingEnabled = true;
                double defaultAimingFOV = 20.0;
                double defaultAimingSpeed = 0.3;
                int defaultAimingSlowLevel = 2;
                
                if (type.equals("sniper")) {
                    defaultAimingFOV = 10.0;
                    defaultAimingSpeed = 0.1;
                    defaultAimingSlowLevel = 3;
                } else if (type.equals("pistol")) {
                    defaultAimingFOV = 30.0;
                    defaultAimingSpeed = 0.5;
                    defaultAimingSlowLevel = 1;
                } else if (type.equals("submachine")) {
                    defaultAimingFOV = 40.0;
                    defaultAimingSpeed = 0.6;
                    defaultAimingSlowLevel = 1;
                }
                
                if (weaponSection.contains("aiming")) {
                    org.bukkit.configuration.ConfigurationSection aimingSection = weaponSection.getConfigurationSection("aiming");
                    if (aimingSection != null) {
                        weapon.setAimingEnabled(aimingSection.getBoolean("enabled", defaultAimingEnabled));
                        weapon.setAimingFOV(aimingSection.getDouble("fov", defaultAimingFOV));
                        weapon.setAimingSpeed(aimingSection.getDouble("speed", defaultAimingSpeed));
                        weapon.setAimingSlowLevel(aimingSection.getInt("slow_level", defaultAimingSlowLevel));
                    } else {
                        weapon.setAimingEnabled(weaponSection.getBoolean("aiming", defaultAimingEnabled));
                        weapon.setAimingFOV(defaultAimingFOV);
                        weapon.setAimingSpeed(defaultAimingSpeed);
                        weapon.setAimingSlowLevel(defaultAimingSlowLevel);
                    }
                } else {
                    weapon.setAimingEnabled(defaultAimingEnabled);
                    weapon.setAimingFOV(defaultAimingFOV);
                    weapon.setAimingSpeed(defaultAimingSpeed);
                    weapon.setAimingSlowLevel(defaultAimingSlowLevel);
                }
                
                weapon.setDisplayName(parseColorCode(weaponSection.getString("display")));
                weapon.setMelee(false);
                
                Weapon.WeaponType weaponType = parseWeaponType(type);
                weapon.setWeaponType(weaponType);
                
                weapons.put(weaponId, weapon);
                plugin.getLogger().info("加载武器: " + weaponId + " (" + type + ")");
            }
        }
    }
    
    private void loadDaggerCategory(org.bukkit.configuration.ConfigurationSection daggerSection) {
        if (!daggerSection.contains("sword")) return;
        
        org.bukkit.configuration.ConfigurationSection swordSection = daggerSection.getConfigurationSection("sword");
        if (swordSection == null) return;
        
        for (String weaponId : swordSection.getKeys(false)) {
            org.bukkit.configuration.ConfigurationSection weaponSection = swordSection.getConfigurationSection(weaponId);
            if (weaponSection == null) continue;
            
            Weapon weapon = new Weapon(weaponId, weaponId, parseMaterial(weaponSection.getString("material")));
            
            weapon.setPower(weaponSection.getDouble("power", 0.0));
            weapon.setValue(weaponSection.getDouble("value", 0.0));
            weapon.setCooldown(weaponSection.getDouble("cooldown", 0.625));
            weapon.setDisplayName(parseColorCode(weaponSection.getString("display")));
            weapon.setMelee(true);
            weapon.setWeaponType(Weapon.WeaponType.DAGGER);
            
            weapons.put(weaponId, weapon);
            plugin.getLogger().info("加载武器: " + weaponId + " (dagger)");
        }
    }
    
    private void loadAmmos(org.bukkit.configuration.file.FileConfiguration config) {
        if (!config.contains("weapons.ammo")) {
            return;
        }
        
        org.bukkit.configuration.ConfigurationSection ammoSection = config.getConfigurationSection("weapons.ammo");
        if (ammoSection == null) {
            return;
        }
        
        for (String ammoId : ammoSection.getKeys(false)) {
            org.bukkit.configuration.ConfigurationSection ammoData = ammoSection.getConfigurationSection(ammoId);
            if (ammoData == null) continue;
            
            Ammo ammo = new Ammo(ammoId, ammoId, parseMaterial(ammoData.getString("material")));
            ammo.setValue(ammoData.getDouble("value", 0.0));
            ammo.setDisplayName(parseColorCode(ammoData.getString("display")));
            ammo.setMultiple(ammoData.getDouble("multiple", 1.0));
            
            ammos.put(ammoId, ammo);
            plugin.getLogger().info("加载弹药: " + ammoId);
        }
    }
    
    private Material parseMaterial(String materialStr) {
        if (materialStr == null) return Material.AIR;
        try {
            return Material.valueOf(materialStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("未知的材料类型: " + materialStr);
            return Material.AIR;
        }
    }
    
    private String parseColorCode(String str) {
        if (str == null) return null;
        return str.replace('&', '§');
    }
    
    private Weapon.WeaponType parseWeaponType(String type) {
        switch (type.toLowerCase()) {
            case "pistol": return Weapon.WeaponType.PISTOL;
            case "submachine": return Weapon.WeaponType.SUBMACHINE;
            case "full_auto": return Weapon.WeaponType.FULL_AUTO;
            case "shotgun": return Weapon.WeaponType.SHOTGUN;
            case "sniper": return Weapon.WeaponType.SNIPER;
            default: return Weapon.WeaponType.PISTOL;
        }
    }
    
    public Map<String, Weapon> getWeapons() { return weapons; }
    public Map<String, Ammo> getAmmos() { return ammos; }
    
    public Weapon getWeapon(String weaponId) { return weapons.get(weaponId); }
    public Ammo getAmmo(String ammoId) { return ammos.get(ammoId); }
}

