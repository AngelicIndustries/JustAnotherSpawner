package jas.spawner.modern.spawner.creature.entry;

import jas.common.JASLog;
import jas.spawner.modern.spawner.creature.handler.parsing.settings.OptionalSettings.Operand;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.logging.log4j.Level;

import com.google.common.base.Optional;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * A pack's roster: config/JustAnotherSpawner/Roster.json names, per biome group, exactly what spawns there. A biome
 * group the roster lists gets those entries, and every other entity in it weight 0; groups it doesn't list keep their
 * generated or saved entries. Structure spawn lists are not touched.
 *
 * <pre>
 * {
 *   "habitats": {
 *     "Savanna": { "mobrewind.gazelle": "8 3-6", "Zombie": "100 2-4", "MoCreatures.Rat": "20 2-4 y<175" }
 *   },
 *   "biomes": {
 *     "Baobab Savanna": "Savanna",
 *     "Redwoods": [ "Boreal forest", { "mobrewind.banana_slug": "4 1-2" } ]
 *   }
 * }
 * </pre>
 *
 * An entry is "WEIGHT MIN-MAX" (the chunk pack size) and optionally conditions, which must all hold as well as the
 * entity's own spawn rules:
 * <ul>
 * <li>"y&lt;N", "y&gt;N", "y=A-B": the block height</li>
 * <li>"depth&lt;N", "depth&gt;N", "depth=A-B": blocks of solid ground above (see TagsWorld#depthAt)</li>
 * <li>"surface": less than 6 blocks of ground above; "under": 6 or more (in a cave, not under a roof or an overhang)</li>
 * <li>"sky": the sky is visible</li>
 * <li>"moon=full_moon,new_moon" or "moon=0,4": any listed phase</li>
 * <li>"weather=clear,rain,thunder": any listed global weather state</li>
 * </ul>
 * Habitats and lists merge in order, later entries replace earlier ones.
 * <p>
 * "types" moves entities to another creature type, i.e. lava dwellers to LAVACREATURE: { "mobrewind.laviathan":
 * "LAVACREATURE" }.
 */
public class Roster {
	public static final String FILE_NAME = "Roster.json";
	private static final String[] PHASES = { "full_moon", "waning_gibbous", "last_quarter", "waning_crescent",
			"new_moon", "waxing_crescent", "first_quarter", "waxing_gibbous" };
	private static final Pattern ENTRY = Pattern.compile("\\s*(\\d+)(?:\\s+(\\d+)(?:-(\\d+))?)?((?:\\s+\\S+)*)\\s*");
	private static final Pattern RANGE = Pattern.compile("(y|depth)(<|>|=)(-?\\d+)(?:-(-?\\d+))?");
	/** Ground above that makes a place underground rather than under a roof or an overhang */
	public static final int UNDER_DEPTH = 6;

	/** Biome group ID -> living group ID -> entry */
	private final Map<String, Map<String, Spec>> groups;
	/** Living group ID -> creature type ID */
	private final Map<String, String> types;

	/** The last file read, so the registries loading one after another share it */
	private static File cachedFile;
	private static long cachedStamp;
	private static Roster cached;

	public static class Spec {
		public final int weight, minPack, maxPack;
		public final String expression;

		Spec(int weight, int minPack, int maxPack, String expression) {
			this.weight = weight;
			this.minPack = minPack;
			this.maxPack = maxPack;
			this.expression = expression;
		}
	}

	private Roster(Map<String, Map<String, Spec>> groups, Map<String, String> types) {
		this.groups = groups;
		this.types = types;
	}

	public static Roster empty() {
		return new Roster(Collections.<String, Map<String, Spec>> emptyMap(), Collections.<String, String> emptyMap());
	}

	/** Reads DIR/Roster.json; an absent or broken file gives an empty roster, which changes nothing */
	public static synchronized Roster load(File configDirectory) {
		File file = new File(configDirectory, FILE_NAME);
		if (!file.isFile()) return empty();
		if (cached != null && file.equals(cachedFile) && file.lastModified() == cachedStamp) return cached;
		cached = read(file);
		cachedFile = file;
		cachedStamp = file.lastModified();
		return cached;
	}

	private static Roster read(File file) {
		Reader reader = null;
		try {
			reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8);
			JsonObject root = new JsonParser().parse(reader).getAsJsonObject();
			Map<String, Map<String, Spec>> habitats = new HashMap<String, Map<String, Spec>>();
			if (root.has("habitats")) {
				for (Entry<String, JsonElement> h : root.getAsJsonObject("habitats").entrySet()) {
					habitats.put(h.getKey(), entries(h.getValue().getAsJsonObject(), h.getKey()));
				}
			}
			Map<String, Map<String, Spec>> groups = new LinkedHashMap<String, Map<String, Spec>>();
			if (root.has("biomes")) {
				for (Entry<String, JsonElement> b : root.getAsJsonObject("biomes").entrySet()) {
					Map<String, Spec> list = new LinkedHashMap<String, Spec>();
					Iterable<JsonElement> parts = b.getValue().isJsonArray() ? b.getValue().getAsJsonArray()
							: Collections.singletonList(b.getValue());
					for (JsonElement part : parts) {
						if (part.isJsonPrimitive()) {
							Map<String, Spec> habitat = habitats.get(part.getAsString());
							if (habitat == null) {
								JASLog.log().warning("Roster: %s names habitat %s, which doesn't exist", b.getKey(),
										part.getAsString());
							} else {
								list.putAll(habitat);
							}
						} else if (part.isJsonObject()) {
							list.putAll(entries(part.getAsJsonObject(), b.getKey()));
						}
					}
					groups.put(b.getKey(), list);
				}
			}
			Map<String, String> types = new HashMap<String, String>();
			if (root.has("types")) {
				for (Entry<String, JsonElement> t : root.getAsJsonObject("types").entrySet()) {
					types.put(t.getKey(), t.getValue().getAsString());
				}
			}
			JASLog.log().info("Roster: %s biome groups and %s creature types from %s", groups.size(), types.size(), file);
			return new Roster(groups, types);
		} catch (Exception e) {
			JASLog.log().severe("Roster: can't read %s, ignoring it: %s", file, e);
			return empty();
		} finally {
			if (reader != null) {
				try {
					reader.close();
				} catch (Exception ignored) {
				}
			}
		}
	}

	private static Map<String, Spec> entries(JsonObject object, String where) {
		Map<String, Spec> map = new LinkedHashMap<String, Spec>();
		for (Entry<String, JsonElement> e : object.entrySet()) {
			Matcher m = ENTRY.matcher(e.getValue().getAsString());
			if (!m.matches()) {
				JASLog.log().warning("Roster: can't read entry %s = %s in %s", e.getKey(), e.getValue(), where);
				continue;
			}
			int weight = Integer.parseInt(m.group(1));
			int min = m.group(2) != null ? Integer.parseInt(m.group(2)) : 1;
			int max = m.group(3) != null ? Integer.parseInt(m.group(3)) : min;
			StringBuilder conditions = new StringBuilder();
			boolean valid = true;
			for (String token : m.group(4).trim().split("\\s+")) {
				if (token.isEmpty()) continue;
				String condition = condition(token);
				if (condition == null) {
					JASLog.log().warning("Roster: unknown condition %s in %s = %s in %s", token, e.getKey(), e.getValue(),
							where);
					valid = false;
					break;
				}
				conditions.append(conditions.length() > 0 ? " && " : "").append(condition);
			}
			if (!valid) continue;
			// A spawn expression that is true stops the spawn
			String expression = conditions.length() > 0 ? "!(" + conditions + ")" : "";
			map.put(e.getKey(), new Spec(weight, min, max, expression));
		}
		return map;
	}

	/** The MVEL condition a token stands for, null if it isn't one */
	static String condition(String token) {
		if (token.equals("surface")) return "obj.depth() < " + UNDER_DEPTH;
		if (token.equals("under")) return "obj.depth() >= " + UNDER_DEPTH;
		if (token.equals("sky")) return "obj.sky()";
		if (token.startsWith("moon=")) return alternatives(token.substring(5), true);
		if (token.startsWith("weather=")) return alternatives(token.substring(8), false);
		Matcher m = RANGE.matcher(token);
		if (!m.matches()) return null;
		String value = m.group(1).equals("y") ? "posY()" : "obj.depth()";
		int a = Integer.parseInt(m.group(3));
		if (m.group(2).equals("<")) return value + " < " + a;
		if (m.group(2).equals(">")) return value + " > " + a;
		int b = m.group(4) != null ? Integer.parseInt(m.group(4)) : a;
		return "(" + value + " >= " + a + " && " + value + " <= " + b + ")";
	}

	// Compile validated tokens once. Never interpolate arbitrary roster text into MVEL.
	private static String alternatives(String values, boolean moon) {
		StringBuilder result = new StringBuilder();
		for (String value : values.split(",", -1)) {
			String clause = moon ? phase(value) : weather(value);
			if (clause == null) return null;
			if (result.length() > 0) result.append(" || ");
			result.append(clause);
		}
		return "(" + result + ")";
	}

	private static String phase(String value) {
		for (int i = 0; i < PHASES.length; i++) {
			if (value.equals(PHASES[i]) || value.equals(Integer.toString(i))) return "time.moonPhase() == " + i;
		}
		return null;
	}

	private static String weather(String value) {
		if (value.equals("clear")) return "wrld.isClearWeather()";
		if (value.equals("rain")) return "(wrld.isRaining() && !wrld.isThundering())";
		if (value.equals("thunder")) return "wrld.isThundering()";
		return null;
	}

	public Map<String, String> types() {
		return types;
	}

	public boolean isEmpty() {
		return groups.isEmpty();
	}

	public boolean lists(String biomeGroupId) {
		return groups.containsKey(biomeGroupId);
	}

	public Map<String, Map<String, Spec>> groups() {
		return groups;
	}

	/** The entry as the roster has it: unchanged if its biome group isn't listed, weight 0 if the entity isn't */
	public SpawnListEntry apply(SpawnListEntry entry) {
		Map<String, Spec> group = groups.get(entry.locationGroup);
		if (group == null) return entry;
		Spec spec = group.get(entry.livingGroupID);
		SpawnListEntryBuilder builder = new SpawnListEntryBuilder(entry);
		if (spec == null) return builder.setWeight(0).build();
		return apply(builder, spec).build();
	}

	public static SpawnListEntryBuilder apply(SpawnListEntryBuilder builder, Spec spec) {
		builder.setWeight(spec.weight).setMinChunkPack(spec.minPack).setMaxChunkPack(spec.maxPack);
		builder.setPackSize(Math.max(builder.getPackSize(), spec.maxPack));
		if (spec.expression.isEmpty()) {
			builder.setSpawnExpression("", Optional.<Operand> absent());
		} else {
			builder.setSpawnExpression(spec.expression, Optional.of(Operand.AND));
		}
		return builder;
	}
}
