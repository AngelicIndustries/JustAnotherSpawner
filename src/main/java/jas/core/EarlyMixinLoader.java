package jas.core;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.gtnewhorizon.gtnhmixins.IEarlyMixinLoader;

import cpw.mods.fml.relauncher.IFMLLoadingPlugin;

@IFMLLoadingPlugin.Name("Just Another Spawner")
@IFMLLoadingPlugin.MCVersion("1.7.10")
@IFMLLoadingPlugin.TransformerExclusions("jas.core")
public class EarlyMixinLoader implements IFMLLoadingPlugin, IEarlyMixinLoader {

	@Override
	public String getMixinConfig() {
		return "mixins.JustAnotherSpawner.early.json";
	}

	@Override
	public List<String> getMixins(Set<String> loadedCoreMods) {
		return Collections.singletonList("minecraft.MixinEntityLivingDespawn");
	}

	@Override
	public String[] getASMTransformerClass() {
		return new String[0];
	}

	@Override
	public String getModContainerClass() {
		return null;
	}

	@Override
	public String getSetupClass() {
		return null;
	}

	@Override
	public void injectData(Map<String, Object> data) {
	}

	@Override
	public String getAccessTransformerClass() {
		return null;
	}
}
