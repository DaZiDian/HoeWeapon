package cn.dsmcc.hoeweapon.handler;

import org.bukkit.plugin.Plugin;
import cn.dsmcc.hoeweapon.event.PlayerShootEvent;
import cn.dsmcc.hoeweapon.item.Ammo;
import cn.dsmcc.hoeweapon.item.ItemConfigLoader;
import cn.dsmcc.hoeweapon.item.Weapon;
import cn.dsmcc.hoeweapon.util.NBTUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 武器处理器
 * 实现武器瞄准、开火、射程、冷却、换弹逻辑
 */
public class WeaponHandler implements Listener {
    private final Plugin plugin;
    private final ItemConfigLoader itemConfigLoader;
    private boolean protocolLibAvailable = false;
    
    // 玩家武器状态
    private final Map<UUID, Map<String, WeaponState>> playerWeaponStates = new HashMap<>();
    
    // 玩家弹药数量（玩家UUID -> 弹药ID -> 弹药数量）
    private final Map<UUID, Map<String, Integer>> playerAmmo = new HashMap<>();
    
    // 玩家瞄准状态
    private final Map<UUID, Boolean> playerAiming = new HashMap<>();
    
    // 玩家当前瞄准的武器（用于获取配置）
    private final Map<UUID, Weapon> playerAimingWeapon = new HashMap<>();
    
    // 玩家换弹任务（用于取消换弹）
    private final Map<UUID, BukkitRunnable> playerReloadTasks = new HashMap<>();
    
    // 玩家正在换弹的武器ID（用于检测切换武器）
    private final Map<UUID, String> playerReloadingWeaponId = new HashMap<>();
    
    // 默认FOV（从配置或使用默认值）
    private static final float DEFAULT_FOV = 70.0f;
    
    // FOV序列化器缓存（避免重复查找）
    private static Object cachedFloatSerializer = null;
    private static boolean fovSerializerSearched = false;
    
    public WeaponHandler(Plugin plugin, ItemConfigLoader itemConfigLoader) {
        this.plugin = plugin;
        this.itemConfigLoader = itemConfigLoader;
        
        // 检查ProtocolLib是否可用
        if (Bukkit.getPluginManager().getPlugin("ProtocolLib") != null) {
            try {
                Class.forName("com.comphenix.protocol.ProtocolLibrary");
                this.protocolLibAvailable = true;
                plugin.getLogger().info("ProtocolLib 已加载，支持FOV变化功能");
            } catch (Exception e) {
                plugin.getLogger().warning("ProtocolLib 类加载失败: " + e.getMessage());
            }
        } else {
            plugin.getLogger().warning("ProtocolLib 未找到，FOV变化功能将不可用");
        }
    }
    
    /**
     * 处理玩家交互事件（左键瞄准，右键开火）
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        
        ItemStack item = event.getItem();
        if (item == null) return;
        
        Weapon weapon = getWeaponFromItem(item);
        if (weapon == null) {
            // 如果切换到非武器物品，检查是否需要取消换弹
            String reloadingWeaponId = playerReloadingWeaponId.get(uuid);
            if (reloadingWeaponId != null) {
                cancelReload(player);
            }
            return;
        }
        
        // 检查是否切换了武器（如果正在换弹且武器ID不同，取消换弹）
        String reloadingWeaponId = playerReloadingWeaponId.get(uuid);
        if (reloadingWeaponId != null && !reloadingWeaponId.equals(weapon.getWeaponId())) {
            cancelReload(player);
        }
        
        // 左键开镜（瞄准）
        if (event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK) {
            event.setCancelled(true);
            
            // 检查武器是否支持瞄准（近战武器不支持）
            if (weapon.isMelee() || !weapon.isAimingEnabled()) {
                player.sendMessage("§c该武器不支持瞄准！");
                return;
            }
            
            // 切换瞄准状态
            boolean isAiming = playerAiming.getOrDefault(uuid, false);
            playerAiming.put(uuid, !isAiming);
            
            if (!isAiming) {
                // 开始瞄准
                startAiming(player, weapon);
            } else {
                // 停止瞄准
                stopAiming(player);
            }
            return;
        }
        
        // 右键开火
        if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            event.setCancelled(true);
            
            // 近战武器特殊处理
            if (weapon.isMelee()) {
                handleMeleeAttack(player, weapon);
                return;
            }
            
            // 检查是否可以射击
            WeaponState weaponState = getWeaponState(uuid, weapon);
            if (!canShoot(player, weapon, weaponState)) {
                return;
            }
            
            // 执行射击
            shoot(player, weapon, weaponState);
        }
    }
    
    /**
     * 处理蹲下换弹
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        
        if (event.isSneaking()) {
            // 开始蹲下，开始换弹
            ItemStack item = player.getInventory().getItemInMainHand();
            if (item == null) return;
            
            Weapon weapon = getWeaponFromItem(item);
            if (weapon == null || weapon.isMelee()) return; // 匕首不算
            
            // 执行换弹
            reload(player, weapon);
        } else {
            // 停止蹲下，取消换弹
            cancelReload(player);
        }
    }
    
    /**
     * 取消换弹
     */
    private void cancelReload(Player player) {
        UUID uuid = player.getUniqueId();
        BukkitRunnable task = playerReloadTasks.remove(uuid);
        if (task != null) {
            task.cancel();
            
            // 获取武器状态并取消换弹
            ItemStack item = player.getInventory().getItemInMainHand();
            if (item != null) {
                Weapon weapon = getWeaponFromItem(item);
                if (weapon != null) {
                    WeaponState weaponState = getWeaponState(uuid, weapon);
                    if (weaponState.isReloading()) {
                        weaponState.setReloading(false);
                        playerReloadingWeaponId.remove(uuid);
                        updateWeaponItem(player, weapon, weaponState);
                        player.sendMessage("§c换弹已取消！");
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.5f);
                    }
                }
            } else {
                // 如果物品为空，清除换弹状态
                playerReloadingWeaponId.remove(uuid);
            }
        } else {
            // 即使没有任务，也清除换弹状态
            playerReloadingWeaponId.remove(uuid);
        }
    }
    
    /**
     * 检查是否可以射击
     */
    private boolean canShoot(Player player, Weapon weapon, WeaponState weaponState) {
        UUID uuid = player.getUniqueId();
        
        // 检查是否在冷却中
        if (weaponState.isOnCooldown()) {
            return false;
        }
        
        // 检查是否在换弹中
        if (weaponState.isReloading()) {
            return false;
        }
        
        // 检查弹夹是否为空
        if (weaponState.getCurrentAmmo() <= 0) {
            player.sendMessage("§c弹夹已空！按Shift换弹");
            return false;
        }
        
        // 检查是否有弹药
        int totalAmmo = getPlayerAmmo(uuid, weapon.getAmmoType());
        if (totalAmmo <= 0 && weaponState.getCurrentAmmo() <= 0) {
            player.sendMessage("§c没有弹药了！");
            // 播放空弹夹音效
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.5f);
            return false;
        }
        
        // 检查冷却时间（使用武器自己的冷却时间）
        long lastShoot = weaponState.getLastShootTime();
        long now = System.currentTimeMillis();
        double minInterval = weapon.getCooldown() * 1000.0;
        if (now - lastShoot < minInterval) {
            return false; // 还在冷却中
        }
        
        return true;
    }
    
    /**
     * 执行射击
     */
    private void shoot(Player player, Weapon weapon, WeaponState weaponState) {
        UUID uuid = player.getUniqueId();
        
        // 减少弹夹弹药
        weaponState.setCurrentAmmo(weaponState.getCurrentAmmo() - 1);
        updateWeaponItem(player, weapon, weaponState);
        
        // 播放射击音效（根据武器类型选择不同音效）
        Sound shootSound = getShootSound(weapon);
        float volume = 1.0f;
        float pitch = getShootPitch(weapon);
        player.playSound(player.getLocation(), shootSound, volume, pitch);
        
        // 显示射击粒子效果
        showShootParticle(player, weapon);
        
        // 设置冷却
        weaponState.setLastShootTime(System.currentTimeMillis());
        
        // 发射子弹（射线检测）
        performRaycast(player, weapon);
        
        // 触发射击事件
        Bukkit.getPluginManager().callEvent(new PlayerShootEvent(uuid, weapon.getWeaponId()));
        
        // 如果弹夹空了，播放空弹夹音效
        if (weaponState.getCurrentAmmo() <= 0) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.3f);
            int totalAmmo = getPlayerAmmo(uuid, weapon.getAmmoType());
            if (totalAmmo > 0) {
                // 延迟自动换弹
                new BukkitRunnable() {
                    @Override
                    public void run() {
                        reload(player, weapon);
                    }
                }.runTaskLater(plugin, 10L); // 延迟0.5秒后自动换弹
            }
        }
    }
    
    /**
     * 执行射线检测（子弹飞行和命中判定）
     * 参考Zombies插件的实现，支持精确的子弹轨迹和命中判定
     */
    private void performRaycast(Player player, Weapon weapon) {
        Location startLoc = player.getEyeLocation();
        Vector direction = startLoc.getDirection();
        double range = weapon.getRange();
        
        // 霰弹枪特殊处理：多发子弹
        boolean isShotgun = weapon.getWeaponType() == Weapon.WeaponType.SHOTGUN;
        int bulletCount = isShotgun ? 8 : 1; // 霰弹枪8发，其他1发
        
        // 获取武器弹道散布（弧度制）
        double weaponSpread = weapon.getSpread();
        if (weaponSpread < 0) {
            weaponSpread = 0; // 确保非负
        }
        
        java.util.List<Vector> bulletVectors = new java.util.ArrayList<>();
        java.util.List<Location> startLocations = new java.util.ArrayList<>();
        
        for (int i = 0; i < bulletCount; i++) {
            Vector bulletDir = direction.clone();
            
            // 为所有武器添加随机弹道散布
            if (weaponSpread > 0) {
                // 生成随机偏移（在垂直于原始方向的平面上）
                // 使用高斯分布或均匀分布生成随机偏移
                double randomAngle = Math.random() * weaponSpread;
                double randomAzimuth = Math.random() * 2 * Math.PI;
                
                // 计算垂直于方向的平面上的两个正交向量
                Vector perpendicular1;
                if (Math.abs(direction.getX()) < 0.9) {
                    perpendicular1 = new Vector(1, 0, 0).crossProduct(direction).normalize();
                } else {
                    perpendicular1 = new Vector(0, 1, 0).crossProduct(direction).normalize();
                }
                Vector perpendicular2 = direction.clone().crossProduct(perpendicular1).normalize();
                
                // 在垂直于方向的平面上生成随机偏移
                double offsetX = Math.sin(randomAngle) * Math.cos(randomAzimuth);
                double offsetY = Math.sin(randomAngle) * Math.sin(randomAzimuth);
                
                Vector offset = perpendicular1.clone().multiply(offsetX)
                    .add(perpendicular2.clone().multiply(offsetY));
                
                bulletDir.add(offset);
            }
            
            bulletVectors.add(bulletDir.normalize());
            startLocations.add(startLoc.clone());
        }
        
        // 逐步检测子弹轨迹（每0.1方块检测一次）
        double stepSize = 0.1;
        double maxDistance = range;
        java.util.Set<Entity> hitEntities = new java.util.HashSet<>(); // 记录已击中的实体，避免重复击中
        
        for (double distance = 0; distance <= maxDistance; distance += stepSize) {
            boolean hitBlock = false;
            
            for (int i = 0; i < bulletCount; i++) {
                Location checkLoc = startLocations.get(i).clone().add(
                    bulletVectors.get(i).clone().multiply(distance)
                );
                
                // 检查是否击中方块
                if (checkLoc.getBlock().getType().isSolid()) {
                    // 击中方块，显示粒子效果
                    showHitParticle(checkLoc);
                    hitBlock = true;
                    break;
                }
                
                // 检查是否击中实体（每个子弹只击中一个实体）
                if (!hitBlock) {
                    for (Entity entity : player.getWorld().getNearbyEntities(checkLoc, 0.3, 0.3, 0.3)) {
                        if (entity != player && entity instanceof LivingEntity && !hitEntities.contains(entity)) {
                            LivingEntity target = (LivingEntity) entity;
                            hitEntities.add(entity); // 标记为已击中
                            
                            // 计算伤害（武器伤害 * 弹药倍率）
                            Ammo ammo = getAmmo(weapon.getAmmoType());
                            double baseDamage = weapon.getPower();
                            double finalDamage = ammo != null ? ammo.calculateDamage(baseDamage) : baseDamage;
                            
                            // 霰弹枪伤害衰减（距离越远伤害越低）
                            if (isShotgun) {
                                double distanceFactor = Math.max(0.3, 1.0 - (distance / maxDistance));
                                finalDamage *= distanceFactor;
                            }
                            
                            // [修改原版行为] 应用伤害（保留两位小数）
                            // 注意：这里直接对实体造成伤害，Vulcan/Matrix等反作弊需要配置白名单
                            finalDamage = Math.round(finalDamage * 100.0) / 100.0;
                            target.damage(finalDamage, player);
                            
                            // 播放命中音效
                            player.playSound(target.getLocation(), Sound.ENTITY_ARROW_HIT, 1.0f, 1.2f);
                            
                            // 显示命中粒子
                            showHitParticle(checkLoc);
                            
                            // 对于非霰弹枪，击中一个目标后停止检测
                            if (!isShotgun) {
                                hitBlock = true;
                                break;
                            }
                        }
                    }
                }
                
                if (hitBlock && !isShotgun) break;
            }
            
            // 如果击中方块或非霰弹枪击中目标，停止检测
            if (hitBlock && !isShotgun) break;
        }
        
        // 显示子弹轨迹粒子（可选，用于调试）
        // showBulletTrail(startLoc, direction, range);
    }
    
    /**
     * 显示命中粒子效果
     */
    private void showHitParticle(Location loc) {
        // 使用Bukkit API显示粒子效果
        loc.getWorld().spawnParticle(
            org.bukkit.Particle.CRIT,
            loc,
            5,
            0.1, 0.1, 0.1,
            0.05
        );
    }
    
    /**
     * 处理近战攻击
     */
    private void handleMeleeAttack(Player player, Weapon weapon) {
        UUID uuid = player.getUniqueId();
        WeaponState weaponState = getWeaponState(uuid, weapon);
        
        // 检查冷却
        if (weaponState.isOnCooldown()) {
            return;
        }
        
        // 设置冷却
        weaponState.setLastShootTime(System.currentTimeMillis());
        
        // 近战攻击范围检测
        Location playerLoc = player.getLocation();
        double attackRange = 2.0; // 近战攻击范围（方块）
        
        for (Entity entity : player.getNearbyEntities(attackRange, attackRange, attackRange)) {
            if (entity instanceof LivingEntity && entity != player) {
                LivingEntity target = (LivingEntity) entity;
                
                // 检查是否在攻击范围内
                if (playerLoc.distance(target.getLocation()) <= attackRange) {
                    // 应用伤害
                    target.damage(weapon.getPower(), player);
                    
                    // 播放攻击音效
                    player.playSound(target.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 1.0f, 1.0f);
                    break; // 只攻击第一个目标
                }
            }
        }
    }
    
    /**
     * 执行换弹
     */
    private void reload(Player player, Weapon weapon) {
        UUID uuid = player.getUniqueId();
        WeaponState weaponState = getWeaponState(uuid, weapon);
        
        // 检查是否已经在换弹
        if (weaponState.isReloading()) {
            return;
        }
        
        // 检查是否有弹药
        int totalAmmo = getPlayerAmmo(uuid, weapon.getAmmoType());
        if (totalAmmo <= 0) {
            player.sendMessage("§c没有弹药了！");
            return;
        }
        
        // 检查弹夹是否已满
        if (weaponState.getCurrentAmmo() >= weapon.getMagazine()) {
            return;
        }
        
        // 开始换弹
        weaponState.setReloading(true);
        weaponState.setReloadStartTime(System.currentTimeMillis());
        playerReloadingWeaponId.put(uuid, weapon.getWeaponId()); // 记录正在换弹的武器ID
        
        player.sendMessage("§e换弹中...");
        // 播放换弹开始音效
        player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 0.8f, 0.8f);
        
        // 计算需要装填的弹药数
        int needed = weapon.getMagazine() - weaponState.getCurrentAmmo();
        int available = getPlayerAmmo(uuid, weapon.getAmmoType());
        int toReload = Math.min(needed, available);
        
        // 换弹进度更新任务（每0.1秒更新一次耐久度显示）
        long reloadTicks = (long) (weapon.getReload() * 20); // 转换为tick
        final int finalToReload = toReload;
        
        // 创建进度更新任务
        BukkitRunnable progressTask = new BukkitRunnable() {
            int tickCount = 0;
            @Override
            public void run() {
                // 检查玩家是否还在潜行
                if (!player.isSneaking()) {
                    // 玩家停止潜行，取消换弹
                    weaponState.setReloading(false);
                    playerReloadingWeaponId.remove(uuid);
                    updateWeaponItem(player, weapon, weaponState);
                    player.sendMessage("§c换弹已取消（需要持续潜行）！");
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.5f);
                    playerReloadTasks.remove(uuid);
                    cancel();
                    return;
                }
                
                // 检查是否切换了武器
                ItemStack currentItem = player.getInventory().getItemInMainHand();
                if (currentItem == null || currentItem.getType() != weapon.getMaterial()) {
                    // 武器已切换，取消换弹
                    weaponState.setReloading(false);
                    playerReloadingWeaponId.remove(uuid);
                    playerReloadTasks.remove(uuid);
                    cancel();
                    return;
                }
                
                if (!weaponState.isReloading()) {
                    playerReloadingWeaponId.remove(uuid);
                    playerReloadTasks.remove(uuid);
                    cancel();
                    return; // 换弹被中断
                }
                
                tickCount++;
                
                // 如果换弹时间到了
                if (tickCount >= reloadTicks) {
                    // 装填弹药
                    weaponState.setCurrentAmmo(weaponState.getCurrentAmmo() + finalToReload);
                    consumePlayerAmmo(uuid, weapon.getAmmoType(), finalToReload);
                    
                    // 完成换弹
                    weaponState.setReloading(false);
                    playerReloadingWeaponId.remove(uuid);
                    updateWeaponItem(player, weapon, weaponState);
                    
                    player.sendMessage("§a换弹完成！");
                    // 播放换弹完成音效
                    player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.8f);
                    player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 0.5f, 1.5f);
                    
                    playerReloadTasks.remove(uuid);
                    cancel();
                    return;
                }
                
                // 更新武器显示（显示换弹进度）- 在换弹完成前持续更新
                // 调整进度计算，让耐久度修复稍微慢一点，避免提前显示满耐久
                double progress = (double) tickCount / reloadTicks;
                // 使用稍微慢一点的进度曲线（平方根曲线，让前期快后期慢）
                progress = Math.sqrt(progress);
                updateWeaponItemWithProgress(player, weapon, weaponState, progress, finalToReload);
                
                // 播放换弹进度音效（每0.5秒一次）
                if (tickCount % 10 == 0 && tickCount < reloadTicks) {
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.3f, 1.2f);
                }
            }
        };
        progressTask.runTaskTimer(plugin, 0L, 2L); // 每0.1秒（2 tick）更新一次
        playerReloadTasks.put(uuid, progressTask); // 保存任务引用以便取消
    }
    
    /**
     * 更新武器ItemStack显示（带换弹进度）
     */
    private void updateWeaponItemWithProgress(Player player, Weapon weapon, WeaponState weaponState, double progress, int toReload) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item == null || item.getType() != weapon.getMaterial()) {
            return;
        }
        
        // 设置数量为1
        item.setAmount(1);
        
        // 更新NBT中的当前弹药数
        NBTUtil.setWeaponCurrentAmmo(item, weaponState.getCurrentAmmo());
        
        // 使用耐久度显示弹夹剩余弹药和换弹进度
        int maxDurability = item.getType().getMaxDurability();
        if (maxDurability > 0 && !weapon.isMelee()) {
            // 计算当前弹药比例
            double ammoRatio = (double) weaponState.getCurrentAmmo() / weapon.getMagazine();
            
            // 如果正在换弹，显示换弹进度
            if (weaponState.isReloading() && progress < 1.0) {
                // 换弹进度：从当前耐久度逐渐增加到满耐久度
                // 使用平方根曲线，让进度更平滑，避免提前显示满耐久
                double finalAmmoRatio = (double) (weaponState.getCurrentAmmo() + toReload) / weapon.getMagazine();
                double reloadDurabilityRatio = ammoRatio + (finalAmmoRatio - ammoRatio) * progress;
                int reloadDurability = (int) (maxDurability * reloadDurabilityRatio);
                // 确保不超过最大耐久度
                int finalDurability = Math.min(maxDurability, Math.max(0, reloadDurability));
                int damage = maxDurability - finalDurability;
                
                ItemMeta meta = item.getItemMeta();
                if (meta != null) {
                    try {
                        org.bukkit.inventory.meta.Damageable damageable = (org.bukkit.inventory.meta.Damageable) meta;
                        damageable.setDamage(Math.max(0, Math.min(maxDurability, damage)));
                    } catch (Exception e) {
                        // 忽略
                    }
                    item.setItemMeta(meta);
                }
            }
        }
    }
    
    /**
     * 更新武器ItemStack显示
     * 使用耐久度显示弹夹剩余弹药和换弹进度
     */
    private void updateWeaponItem(Player player, Weapon weapon, WeaponState weaponState) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item == null || item.getType() != weapon.getMaterial()) {
            return;
        }
        
        // 设置数量为1（不再使用堆叠显示）
        item.setAmount(1);
        
        // 更新NBT中的当前弹药数
        NBTUtil.setWeaponCurrentAmmo(item, weaponState.getCurrentAmmo());
        
        // 使用耐久度显示弹夹剩余弹药
        // 耐久度 = 最大耐久度 * (当前弹药数 / 最大弹夹容量)
        int maxDurability = item.getType().getMaxDurability();
        if (maxDurability > 0 && !weapon.isMelee()) {
            // 计算耐久度：满弹夹时耐久度最高，空弹夹时耐久度最低
            double ammoRatio = (double) weaponState.getCurrentAmmo() / weapon.getMagazine();
            int currentDurability = (int) (maxDurability * ammoRatio);
            
            // 如果正在换弹，显示换弹进度
            if (weaponState.isReloading()) {
                long reloadStartTime = weaponState.getReloadStartTime();
                long now = System.currentTimeMillis();
                double reloadTime = weapon.getReload() * 1000.0; // 转换为毫秒
                double progress = Math.min(1.0, (now - reloadStartTime) / reloadTime);
                
                // 换弹进度：从当前耐久度逐渐增加到满耐久度
                int reloadDurability = (int) (maxDurability * (ammoRatio + (1.0 - ammoRatio) * progress));
                currentDurability = Math.min(maxDurability, reloadDurability);
            }
            
            // 设置耐久度（使用反射或直接设置，但Bukkit API可能不支持直接设置）
            // 由于Bukkit API限制，我们使用ItemMeta的damage值来显示
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                // 计算damage值：damage = maxDurability - currentDurability
                int damage = maxDurability - currentDurability;
                if (damage < 0) damage = 0;
                if (damage > maxDurability) damage = maxDurability;
                
                // 使用setDamage方法（如果可用）
                try {
                    org.bukkit.inventory.meta.Damageable damageable = (org.bukkit.inventory.meta.Damageable) meta;
                    damageable.setDamage(damage);
                } catch (Exception e) {
                    // 如果不可用，忽略
                }
                
                // 更新Lore显示弹药数
                if (meta.hasLore()) {
                    List<String> lore = meta.getLore();
                    if (lore != null && !lore.isEmpty()) {
                        // 更新弹夹信息行
                        for (int i = 0; i < lore.size(); i++) {
                            if (lore.get(i).contains("弹夹:")) {
                                String reloadStatus = weaponState.isReloading() ? " §e[换弹中]" : "";
                                lore.set(i, "§7弹夹: " + weaponState.getCurrentAmmo() + " / " + weapon.getMagazine() + reloadStatus);
                                break;
                            }
                        }
                        meta.setLore(lore);
                    }
                }
                
                item.setItemMeta(meta);
            }
        }
    }
    
    /**
     * 获取武器状态
     */
    private WeaponState getWeaponState(UUID uuid, Weapon weapon) {
        Map<String, WeaponState> playerStates = playerWeaponStates.computeIfAbsent(uuid, k -> new HashMap<>());
        return playerStates.computeIfAbsent(weapon.getWeaponId(), k -> {
            WeaponState state = new WeaponState();
            // 从ItemStack读取当前弹药数，如果没有则使用满弹夹
            ItemStack item = plugin.getServer().getPlayer(uuid) != null ? 
                plugin.getServer().getPlayer(uuid).getInventory().getItemInMainHand() : null;
            if (item != null) {
                Integer currentAmmo = NBTUtil.getWeaponCurrentAmmo(item);
                if (currentAmmo != null) {
                    state.setCurrentAmmo(currentAmmo);
                } else {
                    state.setCurrentAmmo(weapon.getMagazine()); // 初始满弹夹
                }
            } else {
                state.setCurrentAmmo(weapon.getMagazine()); // 初始满弹夹
            }
            return state;
        });
    }
    
    /**
     * 从ItemStack获取武器（通过NBT识别）
     */
    private Weapon getWeaponFromItem(ItemStack item) {
        if (item == null) return null;
        String weaponId = Weapon.getWeaponIdFromItem(item);
        if (weaponId == null) return null;
        return itemConfigLoader.getWeapon(weaponId);
    }
    
    /**
     * 获取弹药
     */
    private Ammo getAmmo(String ammoType) {
        if (ammoType == null) return null;
        return itemConfigLoader.getAmmo(ammoType);
    }
    
    /**
     * 获取玩家拥有的弹药数量（从背包中读取）
     */
    private int getPlayerAmmo(UUID uuid, String ammoType) {
        Player player = plugin.getServer().getPlayer(uuid);
        if (player == null) {
            // 如果玩家不在线，从内存中读取
            return playerAmmo.getOrDefault(uuid, new HashMap<>()).getOrDefault(ammoType, 0);
        }
        
        // 从玩家背包中统计弹药数量
        int totalAmmo = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (item == null || item.getType() == org.bukkit.Material.AIR) continue;
            
            String ammoId = Ammo.getAmmoIdFromItem(item);
            if (ammoId != null && ammoId.equals(ammoType)) {
                totalAmmo += item.getAmount();
            }
        }
        
        return totalAmmo;
    }
    
    /**
     * 消耗玩家弹药（从背包中消耗）
     */
    private void consumePlayerAmmo(UUID uuid, String ammoType, int amount) {
        Player player = plugin.getServer().getPlayer(uuid);
        if (player == null) {
            // 如果玩家不在线，从内存中消耗
            Map<String, Integer> ammoMap = playerAmmo.computeIfAbsent(uuid, k -> new HashMap<>());
            int current = ammoMap.getOrDefault(ammoType, 0);
            ammoMap.put(ammoType, Math.max(0, current - amount));
            return;
        }
        
        // 从玩家背包中消耗弹药
        int remaining = amount;
        for (int i = 0; i < player.getInventory().getSize() && remaining > 0; i++) {
            ItemStack item = player.getInventory().getItem(i);
            if (item == null || item.getType() == org.bukkit.Material.AIR) continue;
            
            String ammoId = Ammo.getAmmoIdFromItem(item);
            if (ammoId != null && ammoId.equals(ammoType)) {
                int itemAmount = item.getAmount();
                if (itemAmount <= remaining) {
                    // 完全消耗这个物品
                    player.getInventory().setItem(i, null);
                    remaining -= itemAmount;
                } else {
                    // 部分消耗
                    item.setAmount(itemAmount - remaining);
                    remaining = 0;
                }
            }
        }
    }
    
    /**
     * 武器状态类
     */
    private static class WeaponState {
        private int currentAmmo;           // 当前弹夹弹药数
        private long lastShootTime;        // 上次射击时间
        private boolean reloading;          // 是否在换弹
        private long reloadStartTime;      // 换弹开始时间
        
        public boolean isOnCooldown() {
            // 冷却检查由武器自己的冷却时间处理
            return false;
        }
        
        public int getCurrentAmmo() { return currentAmmo; }
        public void setCurrentAmmo(int currentAmmo) { this.currentAmmo = currentAmmo; }
        
        public long getLastShootTime() { return lastShootTime; }
        public void setLastShootTime(long lastShootTime) { this.lastShootTime = lastShootTime; }
        
        public boolean isReloading() { return reloading; }
        public void setReloading(boolean reloading) { this.reloading = reloading; }
        
        public long getReloadStartTime() { return reloadStartTime; }
        public void setReloadStartTime(long reloadStartTime) { this.reloadStartTime = reloadStartTime; }
    }
    
    /**
     * 获取武器射击音效
     */
    private Sound getShootSound(Weapon weapon) {
        switch (weapon.getWeaponType()) {
            case PISTOL:
                return Sound.ENTITY_FIREWORK_ROCKET_LAUNCH;
            case SUBMACHINE:
            case FULL_AUTO:
                return Sound.ENTITY_FIREWORK_ROCKET_LAUNCH;
            case SHOTGUN:
                return Sound.ENTITY_GENERIC_EXPLODE;
            case SNIPER:
                return Sound.ENTITY_FIREWORK_ROCKET_LAUNCH;
            default:
                return Sound.ENTITY_FIREWORK_ROCKET_LAUNCH;
        }
    }
    
    /**
     * 获取武器射击音效音调
     */
    private float getShootPitch(Weapon weapon) {
        switch (weapon.getWeaponType()) {
            case PISTOL:
                return 1.5f;
            case SUBMACHINE:
                return 1.8f;
            case FULL_AUTO:
                return 1.6f;
            case SHOTGUN:
                return 0.8f;
            case SNIPER:
                return 1.2f;
            default:
                return 1.5f;
        }
    }
    
    /**
     * 开始瞄准（使用武器配置）
     */
    private void startAiming(Player player, Weapon weapon) {
        UUID uuid = player.getUniqueId();
        playerAiming.put(uuid, true);
        playerAimingWeapon.put(uuid, weapon);
        
        // 使用配置的缓慢等级
        int slowLevel = weapon.getAimingSlowLevel();
        if (slowLevel > 0) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW, 32767, slowLevel, false, false));
        }
        
        // 使用配置的FOV（如果ProtocolLib可用）
        if (protocolLibAvailable) {
            float aimingFOV = (float) weapon.getAimingFOV();
            setPlayerFOV(player, aimingFOV);
        }
        
        // 使用配置的移动速度倍率（通过缓慢效果实现）
        // 注意：移动速度倍率通过缓慢效果等级间接控制，更精确的控制需要额外的速度效果
        
        player.playSound(player.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, 0.5f, 1.2f);
        player.sendMessage("§7[瞄准模式]");
    }

    /**
     * 停止瞄准（恢复默认状态）
     */
    private void stopAiming(Player player) {
        UUID uuid = player.getUniqueId();
        playerAiming.put(uuid, false);
        // 移除存储的武器引用（不再需要）
        playerAimingWeapon.remove(uuid);
        
        // 移除缓慢效果
        player.removePotionEffect(PotionEffectType.SLOW);
        
        // 恢复默认FOV（如果ProtocolLib可用）
        if (protocolLibAvailable) {
            setPlayerFOV(player, DEFAULT_FOV);
        }
        
        player.playSound(player.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 0.3f, 1.0f);
        player.sendMessage("§7[恢复默认视角]");
    }
    
    /**
     * 使用ProtocolLib或NMS设置玩家FOV
     */
    private void setPlayerFOV(Player player, float fov) {
        // 直接使用NMS方法，因为ProtocolLib的API比较复杂且容易出错
        setPlayerFOVNMS(player, fov);
    }
    
    /**
     * 使用NMS反射设置玩家FOV
     */
    private void setPlayerFOVNMS(Player player, float fov) {
        try {
            // 获取NMS EntityPlayer
            Object craftPlayer = player.getClass().getMethod("getHandle").invoke(player);
            
            // 获取DataWatcher
            Method getDataWatcher = craftPlayer.getClass().getMethod("getDataWatcher");
            Object dataWatcher = getDataWatcher.invoke(craftPlayer);
            
            // 创建DataWatcherObject (索引5是FOV)
            Class<?> dataWatcherObjectClass = Class.forName("net.minecraft.server.v1_16_R3.DataWatcherObject");
            Class<?> serializerClass = Class.forName("net.minecraft.server.v1_16_R3.DataWatcherSerializer");
            
            // 获取FLOAT序列化器（使用缓存避免重复查找）
            Object floatSerializer = cachedFloatSerializer;
            
            if (floatSerializer == null && !fovSerializerSearched) {
                // 只在第一次查找
                fovSerializerSearched = true;
                Class<?> dataWatcherSerializerClass = Class.forName("net.minecraft.server.v1_16_R3.DataWatcherSerializer");
                
                // 方法1: 尝试通过已知的字段名获取
                String[] possibleFieldNames = {"c", "FLOAT", "a", "b", "d", "e", "f", "g"};
                for (String fieldName : possibleFieldNames) {
                    try {
                        // 先尝试公共字段
                        java.lang.reflect.Field field = dataWatcherSerializerClass.getField(fieldName);
                        if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                            Object value = field.get(null);
                            if (value != null && serializerClass.isInstance(value)) {
                                floatSerializer = value;
                                break;
                            }
                        }
                    } catch (NoSuchFieldException ignored) {
                        // 尝试私有字段
                        try {
                            java.lang.reflect.Field field = dataWatcherSerializerClass.getDeclaredField(fieldName);
                            field.setAccessible(true);
                            if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                                Object value = field.get(null);
                                if (value != null && serializerClass.isInstance(value)) {
                                    floatSerializer = value;
                                    break;
                                }
                            }
                        } catch (NoSuchFieldException | IllegalAccessException ignored2) {
                            // 继续尝试下一个字段
                        }
                    } catch (IllegalAccessException ignored) {
                        // 继续尝试下一个字段
                    }
                }
                
                // 方法2: 遍历所有静态字段
                if (floatSerializer == null) {
                    try {
                        java.lang.reflect.Field[] allFields = dataWatcherSerializerClass.getDeclaredFields();
                        for (java.lang.reflect.Field field : allFields) {
                            if (java.lang.reflect.Modifier.isStatic(field.getModifiers()) && 
                                serializerClass.isAssignableFrom(field.getType())) {
                                try {
                                    field.setAccessible(true);
                                    Object value = field.get(null);
                                    if (value != null) {
                                        floatSerializer = value;
                                        break;
                                    }
                                } catch (IllegalAccessException ignored) {
                                }
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
                
                // 方法3: 尝试通过方法获取
                if (floatSerializer == null) {
                    try {
                        // 尝试所有无参数静态方法
                        Method[] methods = dataWatcherSerializerClass.getMethods();
                        for (Method method : methods) {
                            if (java.lang.reflect.Modifier.isStatic(method.getModifiers()) && 
                                method.getParameterCount() == 0 &&
                                serializerClass.isAssignableFrom(method.getReturnType())) {
                                try {
                                    Object result = method.invoke(null);
                                    if (result != null) {
                                        floatSerializer = result;
                                        break;
                                    }
                                } catch (Exception ignored) {
                                }
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
                
                // 方法4: 尝试从EntityPlayer的DataWatcher中获取现有的FOV DataWatcherObject
                if (floatSerializer == null) {
                    try {
                        // 获取玩家现有的DataWatcher
                        Method getAll = dataWatcher.getClass().getMethod("getAll");
                        Object allData = getAll.invoke(dataWatcher);
                        if (allData instanceof java.util.List) {
                            @SuppressWarnings("unchecked")
                            java.util.List<Object> dataList = (java.util.List<Object>) allData;
                            for (Object dataItem : dataList) {
                                try {
                                    // 获取DataWatcherObject
                                    Method getObject = dataItem.getClass().getMethod("a");
                                    Object watcherObject = getObject.invoke(dataItem);
                                    if (watcherObject != null) {
                                        // 获取索引
                                        Method getIndex = watcherObject.getClass().getMethod("a");
                                        int index = (Integer) getIndex.invoke(watcherObject);
                                        if (index == 5) { // FOV的索引是5
                                            // 获取序列化器
                                            Method getSerializer = watcherObject.getClass().getMethod("b");
                                            Object serializer = getSerializer.invoke(watcherObject);
                                            if (serializer != null) {
                                                floatSerializer = serializer;
                                                break;
                                            }
                                        }
                                    }
                                } catch (Exception ignored) {
                                }
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
                
                // 缓存结果
                cachedFloatSerializer = floatSerializer;
                
                // 只在第一次失败时输出警告
                if (floatSerializer == null) {
                    plugin.getLogger().warning("无法找到FLOAT序列化器，FOV设置功能将不可用。瞄准功能仍可通过缓慢效果实现。");
                } else {
                    plugin.getLogger().info("成功找到FLOAT序列化器，FOV设置功能已启用");
                }
            }
            
            // 如果找不到序列化器，直接返回（不设置FOV，但其他瞄准效果仍然有效）
            if (floatSerializer == null) {
                return;
            }
            
            // 创建DataWatcherObject
            Object fovWatcherObject = dataWatcherObjectClass.getConstructor(int.class, serializerClass).newInstance(5, floatSerializer);
            
            // 设置FOV值
            Method setMethod = dataWatcher.getClass().getMethod("set", dataWatcherObjectClass, Object.class);
            setMethod.invoke(dataWatcher, fovWatcherObject, fov);
            
            // 获取PlayerConnection
            Method getPlayerConnection = craftPlayer.getClass().getMethod("getPlayerConnection");
            Object playerConnection = getPlayerConnection.invoke(craftPlayer);
            
            // 创建并发送数据包
            Class<?> packetClass = Class.forName("net.minecraft.server.v1_16_R3.PacketPlayOutEntityMetadata");
            // 获取DataWatcher的所有数据
            Method getAll = dataWatcher.getClass().getMethod("getAll");
            Object allData = getAll.invoke(dataWatcher);
            
            // 创建数据包
            Object packet = packetClass.getConstructor(int.class, java.util.List.class, boolean.class)
                .newInstance(player.getEntityId(), allData, true);
            
            // 发送数据包
            Method sendPacketMethod = playerConnection.getClass().getMethod("sendPacket", 
                Class.forName("net.minecraft.server.v1_16_R3.Packet"));
            sendPacketMethod.invoke(playerConnection, packet);
        } catch (Exception e) {
            plugin.getLogger().warning("无法设置FOV（NMS方法失败）: " + e.getMessage());
            // 打印堆栈跟踪以便调试
            e.printStackTrace();
        }
    }
    
    /**
     * 检查玩家是否在瞄准
     */
    public boolean isAiming(UUID uuid) {
        return playerAiming.getOrDefault(uuid, false);
    }
    
    /**
     * 显示射击粒子效果（枪口闪光和子弹轨迹）
     */
    private void showShootParticle(Player player, Weapon weapon) {
        Location eyeLoc = player.getEyeLocation();
        Vector direction = eyeLoc.getDirection();
        
        // 在枪口位置显示粒子
        Location muzzleLoc = eyeLoc.clone().add(direction.clone().multiply(0.5));
        
        // 根据武器类型显示不同粒子
        org.bukkit.Particle muzzleFlash = org.bukkit.Particle.FLAME;
        
        switch (weapon.getWeaponType()) {
            case PISTOL:
                muzzleFlash = org.bukkit.Particle.FLAME;
                break;
            case SUBMACHINE:
            case FULL_AUTO:
                muzzleFlash = org.bukkit.Particle.FLAME;
                break;
            case SHOTGUN:
                muzzleFlash = org.bukkit.Particle.EXPLOSION_NORMAL;
                break;
            case SNIPER:
                muzzleFlash = org.bukkit.Particle.FLAME;
                break;
            default:
                muzzleFlash = org.bukkit.Particle.FLAME;
        }
        
        // 枪口闪光
        player.getWorld().spawnParticle(
            muzzleFlash,
            muzzleLoc,
            5,
            0.1, 0.1, 0.1,
            0.05
        );
        
        // 显示子弹轨迹（沿着射击方向）
        showBulletTrail(player, eyeLoc, direction, weapon.getRange());
    }
    
    /**
     * 显示子弹轨迹粒子效果
     */
    private void showBulletTrail(Player player, Location startLoc, Vector direction, double range) {
        // 沿着子弹轨迹每隔一定距离显示粒子
        double stepSize = 2.0; // 每2方块显示一次粒子
        int particleCount = (int) (range / stepSize);
        
        for (int i = 1; i <= particleCount; i++) {
            final int step = i;
            new BukkitRunnable() {
                @Override
                public void run() {
                    Location particleLoc = startLoc.clone().add(direction.clone().multiply(step * stepSize));
                    
                    // 检查是否击中方块（如果击中则不显示后续粒子）
                    if (particleLoc.getBlock().getType().isSolid()) {
                        cancel();
                        return;
                    }
                    
                    // 显示轨迹粒子
                    player.getWorld().spawnParticle(
                        org.bukkit.Particle.SMOKE_NORMAL,
                        particleLoc,
                        1,
                        0.05, 0.05, 0.05,
                        0.01
                    );
                }
            }.runTaskLater(plugin, step); // 延迟显示，形成轨迹效果
        }
    }
}

