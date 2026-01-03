package cn.dsmcc.hoeweapon.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * 自定义事件基类
 */
public abstract class CoreEvent extends Event {
    private static final HandlerList handlers = new HandlerList();
    private final long timestamp;

    public CoreEvent() {
        this.timestamp = System.currentTimeMillis();
    }

    public long getTimestamp() {
        return timestamp;
    }

    @Override
    public HandlerList getHandlers() {
        return handlers;
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }
}

