package jas.spawner.modern.spawner.biome.structure;

import jas.api.StructureInterpreter;
import jas.common.JASLog;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.EnumCreatureType;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.biome.BiomeGenBase.SpawnListEntry;
import net.minecraft.world.gen.ChunkProviderServer;

import org.apache.logging.log4j.Level;

/**
 * Twilight Forest keeps its monsters out of its biomes' spawn lists: its chunk provider hands out a list per structure
 * (hedge maze, hollow hill, labyrinth, ...) instead, which vanilla chunk spawning asks for and JAS does not. This maps
 * each of those lists to a structure key, as Twilight Forest's ChunkProviderTwilightForest.getPossibleCreatures does:
 * inside an unconquered structure's spawn area, its list for that spot. Reached by reflection; does nothing without
 * Twilight Forest.
 */
public class StructureInterpreterTwilight implements StructureInterpreter {
	private static final String PREFIX = "TwilightForest:";

	private final Map<String, Collection<SpawnListEntry>> lists = new LinkedHashMap<String, Collection<SpawnListEntry>>();
	private Class<?> providerClass;
	private Method featureForRegion, conquered, indexAt, spawnableList;
	private Field majorFeatureGenerator, featureName, nothing;

	public StructureInterpreterTwilight() {
		try {
			Class<?> feature = Class.forName("twilightforest.TFFeature");
			providerClass = Class.forName("twilightforest.world.ChunkProviderTwilightForest");
			featureForRegion = feature.getMethod("getFeatureForRegion", int.class, int.class, World.class);
			spawnableList = feature.getMethod("getSpawnableList", EnumCreatureType.class, int.class);
			featureName = feature.getField("name");
			nothing = feature.getField("nothing");
			conquered = providerClass.getMethod("isStructureConquered", int.class, int.class, int.class);
			majorFeatureGenerator = providerClass.getDeclaredField("majorFeatureGenerator");
			majorFeatureGenerator.setAccessible(true);
			indexAt = majorFeatureGenerator.getType().getMethod("getSpawnListIndexAt", int.class, int.class, int.class);
			for (Object f : (Object[]) feature.getField("featureList").get(null)) {
				if (f == null) continue;
				for (int i = 0;; i++) {
					@SuppressWarnings("unchecked")
					List<SpawnListEntry> list = (List<SpawnListEntry>) spawnableList.invoke(f, EnumCreatureType.monster, i);
					if (list == null || list.isEmpty()) break;
					lists.put(key(f, i), new ArrayList<SpawnListEntry>(list));
				}
			}
		} catch (ClassNotFoundException e) {
			providerClass = null;
		} catch (Exception e) {
			JASLog.log().log(Level.WARN, "Twilight Forest structure spawns unavailable: %s", e);
			providerClass = null;
			lists.clear();
		}
	}

	private String key(Object feature, int index) throws IllegalAccessException {
		return PREFIX + featureName.get(feature) + (index > 0 ? ":" + index : "");
	}

	@Override
	public Collection<String> getStructureKeys() {
		return Collections.unmodifiableCollection(lists.keySet());
	}

	@Override
	public Collection<SpawnListEntry> getStructureSpawnList(String structureKey) {
		Collection<SpawnListEntry> list = lists.get(structureKey);
		return list != null ? list : Collections.<SpawnListEntry> emptyList();
	}

	@Override
	public String areCoordsStructure(World world, int x, int y, int z) {
		if (providerClass == null || !(world.getChunkProvider() instanceof ChunkProviderServer)) return null;
		Object provider = ((ChunkProviderServer) world.getChunkProvider()).currentChunkProvider;
		if (!providerClass.isInstance(provider)) return null;
		try {
			Object feature = featureForRegion.invoke(null, x >> 4, z >> 4, world);
			if (feature == nothing.get(null) || (Boolean) conquered.invoke(provider, x, y, z)) return null;
			int index = (Integer) indexAt.invoke(majorFeatureGenerator.get(provider), x, y, z);
			if (index < 0) return null;
			String key = key(feature, index);
			return lists.containsKey(key) ? key : null;
		} catch (Exception e) {
			return null;
		}
	}

	@Override
	public boolean shouldUseHandler(World world, BiomeGenBase biomeGenBase) {
		return providerClass != null && world.getChunkProvider() instanceof ChunkProviderServer
				&& providerClass.isInstance(((ChunkProviderServer) world.getChunkProvider()).currentChunkProvider);
	}
}
