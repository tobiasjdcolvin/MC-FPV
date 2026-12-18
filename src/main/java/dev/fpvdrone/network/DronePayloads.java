package dev.fpvdrone.network;

import dev.fpvdrone.FpvDrone;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionfc;

/** What the pilot's game tells the server. */
public final class DronePayloads {
	private DronePayloads() {
	}

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(Launch.TYPE, Launch.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Move.TYPE, Move.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Recall.TYPE, Recall.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Crash.TYPE, Crash.CODEC);
	}

	/** Start flying a drone that rests in the world. */
	public record Launch(int drone) implements CustomPacketPayload {
		public static final Type<Launch> TYPE = new Type<>(FpvDrone.id("launch"));
		static final StreamCodec<RegistryFriendlyByteBuf, Launch> CODEC =
				StreamCodec.composite(ByteBufCodecs.VAR_INT, Launch::drone, Launch::new);

		@Override
		public Type<Launch> type() {
			return TYPE;
		}
	}

	/** Where the player's drone is now. */
	public record Move(Vec3 position, Quaternionfc orientation) implements CustomPacketPayload {
		public static final Type<Move> TYPE = new Type<>(FpvDrone.id("move"));
		static final StreamCodec<RegistryFriendlyByteBuf, Move> CODEC = StreamCodec.composite(
				Vec3.STREAM_CODEC, Move::position,
				ByteBufCodecs.QUATERNIONF, Move::orientation,
				Move::new);

		@Override
		public Type<Move> type() {
			return TYPE;
		}
	}

	/** The drone hit something hard, or landed in water or lava. Wears down the drone item. */
	public record Crash(int damage, Into into) implements CustomPacketPayload {
		public static final Type<Crash> TYPE = new Type<>(FpvDrone.id("crash"));
		static final StreamCodec<RegistryFriendlyByteBuf, Crash> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, Crash::damage,
				ByteBufCodecs.idMapper(index -> Into.values()[Math.clamp(index, 0, Into.values().length - 1)], Into::ordinal),
				Crash::into,
				Crash::new);

		public enum Into {
			SOMETHING, WATER, LAVA
		}

		@Override
		public Type<Crash> type() {
			return TYPE;
		}
	}

	/** End the flight. */
	public record Recall() implements CustomPacketPayload {
		public static final Type<Recall> TYPE = new Type<>(FpvDrone.id("recall"));
		static final StreamCodec<RegistryFriendlyByteBuf, Recall> CODEC = StreamCodec.unit(new Recall());

		@Override
		public Type<Recall> type() {
			return TYPE;
		}
	}
}
