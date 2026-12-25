package net.more.weather.client;

import java.io.Reader;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleDescription;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;

import net.more.weather.MoreThanEverWeather;

/**
 * The frames listed in {@code assets/more-than-everweather/particles/<name>.json}, which resource packs can replace.
 *
 * <p>These particles are not in the particle registry: they only exist on the client, and registering them would stop players
 * from joining servers that do not have the mod.
 */
enum WindSprites {
	WIND_CURL, WIND_WAVE, WIND_DOUBLE, DUST_PUFF, DUST_MOTE, DUST_CLOUD, RAIN_SPLASH, RAIN_RIPPLE, RAIN_DROP;

	private TextureAtlasSprite loadedWith;
	private List<TextureAtlasSprite> sprites = List.of();

	/** The frames in order, or an empty list if the file is missing or broken. */
	List<TextureAtlasSprite> get() {
		TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.PARTICLES);
		// Reloading resource packs replaces every sprite, and the old ones must not be drawn any more.
		TextureAtlasSprite current = atlas.missingSprite();
		if (this.loadedWith != current) {
			this.loadedWith = current;
			this.sprites = this.readIds().stream().map(atlas::getSprite).toList();
		}
		return this.sprites;
	}

	private List<Identifier> readIds() {
		Identifier file = MoreThanEverWeather.id("particles/" + this.name().toLowerCase(Locale.ROOT) + ".json");
		try (Reader reader = Minecraft.getInstance().getResourceManager().openAsReader(file)) {
			return ParticleDescription.fromJson(GsonHelper.parse(reader)).getTextures();
		} catch (Exception e) {
			MoreThanEverWeather.LOGGER.error("Could not read {}", file, e);
			return List.of();
		}
	}
}
