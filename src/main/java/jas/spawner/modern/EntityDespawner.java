package jas.spawner.modern;

import jas.spawner.modern.spawner.CountInfo;
import jas.spawner.modern.spawner.CustomSpawner;
import jas.spawner.modern.spawner.creature.handler.LivingHandler;
import jas.spawner.modern.spawner.creature.handler.LivingHandlerRegistry;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import jas.common.JustAnotherSpawner;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.event.entity.EntityEvent.EntityConstructing;
import net.minecraftforge.event.entity.living.LivingEvent.LivingUpdateEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent.AllowDespawn;
import net.minecraftforge.event.world.WorldEvent;
import cpw.mods.fml.common.eventhandler.Event.Result;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent.Phase;
import cpw.mods.fml.common.gameevent.TickEvent.ServerTickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.WorldTickEvent;
import cpw.mods.fml.relauncher.Side;

public class EntityDespawner {

	CountInfo countInfo = null;

	@SubscribeEvent
	public void countUpdater(WorldTickEvent event) {
		if (event.side != Side.SERVER || event.phase == Phase.END) {
			return;
		}
		World world = event.world;
		updateCountInfo(world);
	}

	private void updateCountInfo(World world) {
		countInfo = CustomSpawner.spawnCounter.countEntities(world);
	}

	/** When each mob's despawn rules last ran, in world ticks. */
	private final Map<EntityLivingBase, Long> lastChecked = new WeakHashMap<EntityLivingBase, Long>();

	@SubscribeEvent
	public void despawner(LivingUpdateEvent event) {
		if (!JustAnotherSpawner.globalSettings().naturalDespawning) {
			return;
		}
		if (event.entityLiving instanceof EntityLiving && !event.entityLiving.worldObj.isRemote && dueForCheck(event.entityLiving)) {
			LivingHandlerRegistry livingHandlerRegistry = MVELProfile.worldSettings().livingHandlerRegistry();
			if (countInfo == null) {
				updateCountInfo(event.entityLiving.worldObj);
			}
			@SuppressWarnings("unchecked")
			List<LivingHandler> livingHandlers = livingHandlerRegistry
					.getLivingHandlers((Class<? extends EntityLiving>) event.entityLiving.getClass());
			for (LivingHandler livingHandler : livingHandlers) {
				if (livingHandler != null && livingHandler.getDespawning() != null
						&& livingHandler.getDespawning().isPresent()) {
					livingHandler.despawnEntity((EntityLiving) event.entityLiving, countInfo);
				}
			}
		}
	}

	/**
	 * Every 60 world ticks, counted from when the mob was first seen. A mob that skips updates, as Behavioral's sleeping
	 * mobs do, would rarely land its update on a tick its own age divides by 60.
	 */
	private boolean dueForCheck(EntityLivingBase entity) {
		long now = entity.worldObj.getTotalWorldTime();
		Long last = lastChecked.get(entity);
		if (last != null && now - last < 60) {
			return false;
		}
		lastChecked.put(entity, now);
		return last != null;
	}

	@SubscribeEvent
	public void entityPersistance(AllowDespawn event) {
		if (!event.entity.worldObj.isRemote) {
			LivingHandlerRegistry livingHandlerRegistry = MVELProfile.worldSettings().livingHandlerRegistry();
			@SuppressWarnings("unchecked")
			List<LivingHandler> livingHandlers = livingHandlerRegistry
					.getLivingHandlers((Class<? extends EntityLiving>) event.entityLiving.getClass());
			for (LivingHandler livingHandler : livingHandlers) {
				if (livingHandler != null && livingHandler.getDespawning() != null
						&& livingHandler.getDespawning().isPresent()) {
					event.setResult(Result.DENY);
				}
			}
		}
	}

	@SubscribeEvent
	public void entityConstructed(EntityConstructing event) {
		if (event.entity instanceof EntityLivingBase) {
			event.entity.registerExtendedProperties(EntityProperties.JAS_PROPERTIES, new EntityProperties());
		}
	}
}
