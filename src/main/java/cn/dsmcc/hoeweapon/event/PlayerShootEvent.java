package cn.dsmcc.hoeweapon.event;

import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * 玩家射击事件
 */
public class PlayerShootEvent extends CoreEvent {
    private final UUID playerId;
    private final Player player;
    private final String weaponId;

    public PlayerShootEvent(UUID playerId, String weaponId) {
        super();
        this.playerId = playerId;
        this.player = null;
        this.weaponId = weaponId;
    }

    public PlayerShootEvent(Player player, String weaponId) {
        super();
        this.player = player;
        this.playerId = player.getUniqueId();
        this.weaponId = weaponId;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public Player getPlayer() {
        return player;
    }

    public String getWeaponId() {
        return weaponId;
    }
}

