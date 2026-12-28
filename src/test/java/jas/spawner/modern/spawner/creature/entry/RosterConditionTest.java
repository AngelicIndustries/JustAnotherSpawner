package jas.spawner.modern.spawner.creature.entry;

import static org.junit.Assert.*;

import org.junit.Test;
import org.mvel2.MVEL;

public class RosterConditionTest {
	public final RosterConditionTest wrld = this, time = this;
	private int phase, weather;

	public int moonPhase() { return phase; }
	public boolean isRaining() { return weather > 0; }
	public boolean isThundering() { return weather == 2; }
	public boolean isClearWeather() { return weather == 0; }

	@Test
	public void conditions() {
		String[] phases = "full_moon waning_gibbous last_quarter waning_crescent new_moon waxing_crescent first_quarter waxing_gibbous".split(" ");
		String moon = Roster.condition("moon=full_moon,4");
		String wet = Roster.condition("weather=rain,thunder");
		for (phase = 0; phase < 8; phase++) {
			assertEquals(Roster.condition("moon=" + phase), Roster.condition("moon=" + phases[phase]));
			for (weather = 0; weather < 3; weather++) {
				assertEquals((phase == 0 || phase == 4) && weather != 0, MVEL.eval(moon + " && " + wet, this));
				assertEquals(weather == 1, MVEL.eval(Roster.condition("weather=rain"), this));
				assertEquals(weather == 0, MVEL.eval(Roster.condition("weather=clear"), this));
			}
		}
		for (String bad : new String[] { "moon=", "moon=8", "moon=full_moon,", "weather=rain,fog", "weather=,clear" })
			assertNull(Roster.condition(bad));
	}
}
