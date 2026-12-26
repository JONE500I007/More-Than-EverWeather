package net.more.weather.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.OptionInstance.CaptionBasedToString;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.tabs.MenuTabBar;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.Layout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.sounds.SoundSource;

import org.jspecify.annotations.Nullable;

import net.more.weather.client.Settings.Impact;
import net.more.weather.client.Settings.Preset;
import net.more.weather.client.Settings.Setting;

/** The settings of the mod, one page for each kind of weather. Options of the game that belong here are shown as well, and stay the same in both places. */
public final class SettingsScreen extends OptionsSubScreen {
	public static final Component TITLE = Component.translatable(Settings.KEY + "title");

	private TabManager tabManager;
	private @Nullable MenuTabBar tabBar;
	private List<Page> pages = List.of();
	private int current;
	/** One for each preset. */
	private List<AbstractWidget> presets = List.of();

	public SettingsScreen(Screen lastScreen) {
		super(lastScreen, Minecraft.getInstance().options, TITLE);
	}

	@Override
	protected void init() {
		this.layout.removeChildren();
		this.tabManager = new TabManager(widget -> this.addRenderableWidget(widget), widget -> this.removeWidget(widget), this::select, tab -> {
			if (tab instanceof Page page) {
				page.list.applyUnsavedChanges();
			}
		});
		this.pages = List.of(this.general(), this.wind(), this.rain(), this.snow(), this.dust(), this.clouds(), this.fog(), this.plants());
		MenuTabBar.Builder tabs = MenuTabBar.builder(this.tabManager, this.width);
		for (Page page : this.pages) {
			tabs.addTab(Component.translatable(Settings.KEY + "page." + page.name), page);
		}
		this.tabBar = tabs.build();
		this.addRenderableWidget(this.tabBar);

		LinearLayout footer = this.layout.addToFooter(LinearLayout.horizontal().spacing(8));
		footer.addChild(Button.builder(Component.translatable(Settings.KEY + "reset"), button -> this.reset())
				.tooltip(Tooltip.create(Component.translatable(Settings.KEY + "reset.tooltip"))).build());
		footer.addChild(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose()).build());
		this.layout.visitWidgets(widget -> {
			widget.setTabOrderGroup(1);
			this.addRenderableWidget(widget);
		});
		this.tabBar.selectTab(this.current, false);
		this.repositionElements();
	}

	@Override
	protected void addOptions() {
		// Each page has a list of its own.
	}

	private void select(Tab tab) {
		this.current = this.pages.indexOf(tab);
		// The game looks for options in this one.
		this.list = ((Page) tab).list;
		// Some settings are on two pages, and may have been changed on the other one.
		((Page) tab).own.forEach(this.list::resetOption);
	}

	@Override
	protected void repositionElements() {
		if (this.tabBar != null) {
			this.tabBar.arrangeElements(this.width);
			int top = this.tabBar.getRectangle().bottom();
			this.layout.setHeaderHeight(top);
			this.layout.arrangeElements();
			this.tabManager.setTabArea(new ScreenRectangle(0, top, this.width, this.height - this.layout.getFooterHeight() - top));
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		return this.tabBar != null && this.tabBar.keyPressed(event) || super.keyPressed(event);
	}

	@Override
	public void removed() {
		super.removed();
		Settings.save();
	}

	@Override
	public void tick() {
		super.tick();
		this.markPreset();
	}

	/** The one in use cannot be pressed. After a setting is changed there may be none. */
	private void markPreset() {
		for (int i = 0; i < this.presets.size(); i++) {
			this.presets.get(i).active = !Settings.isChosen(Preset.values()[i]);
		}
	}

	private void reset() {
		this.pages.get(this.current).resets.forEach(Runnable::run);
		this.rebuildWidgets();
	}

	private Page general() {
		Page page = new Page("general");
		page.header("presets");
		List<AbstractWidget> presets = new ArrayList<>();
		for (Preset preset : Preset.values()) {
			String name = "preset." + Settings.name(preset);
			Button button = Button.builder(Component.translatable(Settings.KEY + name), pressed -> {
				Settings.choose(preset);
				this.rebuildWidgets();
			}).tooltip(Tooltip.create(Component.translatable(Settings.KEY + name + ".tooltip"))).build();
			presets.add(button);
		}
		this.presets = presets;
		this.markPreset();
		page.list.addSmall(presets);
		page.header("shared");
		page.add(page.game("particles", this.options.particles(), ParticleStatus.ALL, Impact.HIGH, (caption, value) -> value.caption()),
				page.game("weather_volume", this.options.getSoundSourceOptionInstance(SoundSource.WEATHER), null, Impact.NONE,
						(caption, value) -> Settings.percentLabel(caption, (int) Math.round(value * 100))),
				page.game("weather_distance", this.options.weatherRadius(), 10, Impact.MEDIUM,
						(caption, value) -> Options.genericValueLabel(caption, Component.translatable("options.blocks", value))),
				page.own(Settings.DISTANCE_BOOST), page.own(Settings.STORM_PARTICLES));
		return page;
	}

	private Page wind() {
		Page page = new Page("wind");
		page.header("wind");
		page.add(page.own(Settings.WIND_LINES), page.own(Settings.WIND_LINE_OPACITY), page.own(Settings.WIND_LINE_DISTANCE));
		page.header("wind_moves");
		page.add(page.own(Settings.RAIN_SLANT), page.own(Settings.SNOW_SLANT), page.own(Settings.CLOUD_SPEED), page.own(Settings.PLANT_SWAY), page.own(Settings.LEAF_SWAY));
		return page;
	}

	private Page rain() {
		Page page = new Page("rain");
		page.header("rain_falling");
		page.add(page.own(Settings.RAIN_AMOUNT), page.own(Settings.RAIN_OPACITY), page.own(Settings.RAIN_SLANT));
		page.header("rain_landing");
		page.add(page.own(Settings.SPLASHES), page.own(Settings.SPLASH_DISTANCE), page.own(Settings.DROPLETS), page.own(Settings.RIPPLES));
		return page;
	}

	private Page snow() {
		Page page = new Page("snow");
		page.header("snow_falling");
		page.add(page.own(Settings.SNOW_AMOUNT), page.own(Settings.SNOW_OPACITY), page.own(Settings.SNOW_SLANT));
		page.header("snow_landing");
		page.add(page.own(Settings.SNOWFLAKES), page.own(Settings.SNOWFLAKE_DISTANCE), page.own(Settings.SNOWFLAKE_TIME), page.own(Settings.BLOWING_SNOW));
		return page;
	}

	private Page dust() {
		Page page = new Page("dust");
		page.header("dust");
		page.add(page.own(Settings.DUST_AMOUNT), page.own(Settings.DUST_DISTANCE), page.own(Settings.DUST_SIZE), page.own(Settings.DUST_OPACITY),
				page.own(Settings.DUST_CLOUDS), page.own(Settings.DUST_STREAKS));
		return page;
	}

	private Page clouds() {
		Page page = new Page("clouds");
		page.header("clouds_shared");
		page.add(page.game("clouds", this.options.cloudStatus(), CloudStatus.FANCY, Impact.HIGH, (caption, value) -> value.caption()),
				page.game("cloud_distance", this.options.cloudRange(), 128, Impact.HIGH,
						(caption, value) -> Options.genericValueLabel(caption, Component.translatable("options.chunks", value))));
		page.header("clouds");
		page.add(page.own(Settings.NEW_CLOUDS), page.own(Settings.CLOUD_DETAIL), page.own(Settings.CLOUD_AMOUNT), page.own(Settings.CLOUD_THICKNESS),
				page.own(Settings.CLOUD_OPACITY), page.own(Settings.CLOUD_SPEED), page.own(Settings.CLOUD_HEIGHT), page.own(Settings.LOW_CLOUDS), page.own(Settings.HIGH_CLOUDS));
		return page;
	}

	private Page fog() {
		Page page = new Page("fog");
		page.header("fog");
		page.add(page.own(Settings.STORM_FOG), page.own(Settings.FOG_DISTANCE));
		page.header("fog_shared");
		page.add(page.game("improved_fog", this.options.improvedFog(), true, Impact.LOW, OptionInstance.BOOLEAN_TO_STRING));
		return page;
	}

	private Page plants() {
		Page page = new Page("plants");
		page.header("plants");
		page.add(page.own(Settings.PLANT_SWAY), page.own(Settings.LEAF_SWAY), page.own(Settings.FLYING_LEAVES));
		return page;
	}

	private final class Page implements Tab {
		private final String name;
		private final OptionsList list = new OptionsList(SettingsScreen.this.minecraft, SettingsScreen.this.width, SettingsScreen.this);
		private final List<Runnable> resets = new ArrayList<>();
		private final List<OptionInstance<?>> own = new ArrayList<>();

		private Page(String name) {
			this.name = name;
		}

		private void header(String text) {
			this.list.addHeader(Component.translatable(Settings.KEY + "header." + text));
		}

		private void add(OptionInstance<?>... options) {
			this.list.addSmall(options);
		}

		private OptionInstance<?> own(Setting<?> setting) {
			this.resets.add(setting::reset);
			this.own.add(setting.option());
			return setting.option();
		}

		/**
		 * An option of the game with an explanation, which the game does not have. Every change goes straight to the game.
		 *
		 * @param usual what it is reset to, or null to leave it alone
		 */
		private <T> OptionInstance<T> game(String name, OptionInstance<T> option, @Nullable T usual, Impact impact, CaptionBasedToString<T> label) {
			if (usual != null) {
				this.resets.add(() -> option.set(usual));
			}
			Tooltip tooltip = Settings.tooltip(name, impact, "");
			return new OptionInstance<>(Settings.KEY + name, value -> tooltip, label, option.values(), option.codec(), option.get(), option::set);
		}

		@Override
		public void visitChildren(Consumer<AbstractWidget> children) {
			children.accept(this.list);
		}

		@Override
		public void doLayout(ScreenRectangle area) {
			this.list.updateSize(SettingsScreen.this.width, SettingsScreen.this.layout);
		}

		@Override
		public Layout getLayout() {
			return new FrameLayout();
		}
	}
}
