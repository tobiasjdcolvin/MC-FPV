package dev.fpvdrone.entity;

import dev.fpvdrone.FpvDrone;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
	private static final ResourceKey<EntityType<?>> DRONE_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, FpvDrone.id("drone"));

	public static final EntityType<DroneEntity> DRONE = Registry.register(BuiltInRegistries.ENTITY_TYPE, DRONE_KEY,
			EntityType.Builder.<DroneEntity>of(DroneEntity::new, MobCategory.MISC)
					.sized(0.4f, 0.16f).eyeHeight(0.1f)
					.noSummon().noLootTable().fireImmune()
					.clientTrackingRange(32).updateInterval(1)
					.build(DRONE_KEY));

	private static final ResourceKey<EntityType<?>> HOOP_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, FpvDrone.id("hoop"));

	public static final EntityType<HoopEntity> HOOP = Registry.register(BuiltInRegistries.ENTITY_TYPE, HOOP_KEY,
			EntityType.Builder.<HoopEntity>of(HoopEntity::new, MobCategory.MISC)
					.sized(1, 1).noLootTable().fireImmune()
					.clientTrackingRange(16).updateInterval(5)
					.build(HOOP_KEY));

	private ModEntities() {
	}

	/** Loads this class, which registers the entities. */
	public static void init() {
	}
}
