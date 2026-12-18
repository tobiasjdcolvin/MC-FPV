package dev.fpvdrone.item;

import java.util.function.Function;

import dev.fpvdrone.FpvDrone;
import dev.fpvdrone.entity.HoopEntity;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public final class ModItems {
	/** Iron, copper and gold ingots and redstone: what drone gear is made of, and what repairs a drone. */
	public static final TagKey<Item> DRONE_MATERIALS = TagKey.create(Registries.ITEM, FpvDrone.id("drone_materials"));

	/** Wears down when the drone crashes, and can be repaired in an anvil with any drone material. */
	public static final Item DRONE = register("drone", DroneItem::new,
			new Item.Properties().durability(100).repairable(DRONE_MATERIALS));
	/** Right-clicking a drone with it, while wearing the goggles, starts a flight. */
	public static final Item CONTROLLER = register("controller", Item::new, new Item.Properties().stacksTo(1));
	/** Worn like a helmet. */
	public static final Item GOGGLES = register("goggles", Item::new, new Item.Properties().stacksTo(1)
			.component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD)
					.setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID, FpvDrone.id("goggles")))
					.setEquipSound(dev.fpvdrone.ModSounds.GOGGLES_EQUIP)
					.build()));
	public static final Item SMALL_HOOP = register("small_hoop",
			properties -> new HoopItem(HoopEntity.Size.SMALL, properties), new Item.Properties().stacksTo(16));
	public static final Item HOOP = register("hoop",
			properties -> new HoopItem(HoopEntity.Size.MEDIUM, properties), new Item.Properties().stacksTo(16));
	public static final Item LARGE_HOOP = register("large_hoop",
			properties -> new HoopItem(HoopEntity.Size.LARGE, properties), new Item.Properties().stacksTo(16));
	/** Puts hoops in order to make a timed course. */
	public static final Item COURSE_MARKER = register("course_marker", CourseMarkerItem::new, new Item.Properties().stacksTo(1));
	/** What a drone turns into when it breaks. Crafting it with three iron ingots makes a new drone. */
	public static final Item BROKEN_DRONE = register("broken_drone", Item::new, new Item.Properties().stacksTo(1));

	private ModItems() {
	}

	/** Loads this class, which registers the items, and adds them to the creative menu. */
	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
				.register(output -> output.insertAfter(Items.SPYGLASS, DRONE, CONTROLLER, GOGGLES, SMALL_HOOP, HOOP, LARGE_HOOP, COURSE_MARKER));
	}

	private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, FpvDrone.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}
}
