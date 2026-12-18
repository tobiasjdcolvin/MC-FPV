package dev.fpvdrone.mixin;

import java.util.List;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.fpvdrone.entity.HoopEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Makes hoop rings solid for players and mobs. */
@Mixin(Entity.class)
abstract class EntityMixin {
	@WrapOperation(method = "collide", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getEntityCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
	private List<VoxelShape> fpvdrone$bumpIntoHoops(Level level, Entity entity, AABB area, Operation<List<VoxelShape>> original) {
		return HoopEntity.addCollisions(level, entity, area, original.call(level, entity, area));
	}
}
