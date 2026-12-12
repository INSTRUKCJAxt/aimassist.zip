package pl.aimassist;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

public class AimAssistClient implements ClientModInitializer {
	/** Maksymalny dystans do celu (w blokach). */
	private static final double RANGE = 5.0;
	/** Polowa kata stozka "widzenia" przed graczem (w stopniach). */
	private static final double FOV_HALF = 35.0;
	/** Sila "magnesu": ulamek dystansu katowego pokonywany w jednym ticku (0-1). */
	private static final double PULL_STRENGTH = 0.35;
	/** Maksymalny obrot na tick, zeby ruch nie byl natychmiastowy (w stopniach). */
	private static final double MAX_TURN_PER_TICK = 18.0;

	private static KeyBinding toggleKey;
	private static boolean enabled = true;

	@Override
	public void onInitializeClient() {
		toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.aimassist.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, "category.aimassist"));

		ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
	}

	private void onTick(MinecraftClient client) {
		while (toggleKey.wasPressed()) {
			enabled = !enabled;
			if (client.player != null) {
				client.player.sendMessage(Text.literal("Aim Assist: " + (enabled ? "WŁĄCZONY" : "WYŁĄCZONY")), true);
			}
		}

		if (!enabled || client.player == null || client.world == null || client.currentScreen != null) return;
		if (!client.options.attackKey.isPressed()) return;

		PlayerEntity self = client.player;
		Vec3d eye = self.getCameraPosVec(1.0f);

		PlayerEntity target = null;
		double bestAngle = FOV_HALF;

		for (PlayerEntity p : client.world.getPlayers()) {
			if (p == self || !p.isAlive() || p.isSpectator()) continue;
			double dist = p.getPos().distanceTo(self.getPos());
			if (dist > RANGE) continue;

			Vec3d toTarget = p.getEyePos().subtract(eye).normalize();
			Vec3d look = self.getRotationVec(1.0f);
			double angle = Math.toDegrees(Math.acos(MathHelper.clamp(look.dotProduct(toTarget), -1.0, 1.0)));
			if (angle < bestAngle) {
				bestAngle = angle;
				target = p;
			}
		}

		if (target == null) return;

		Vec3d diff = target.getEyePos().subtract(eye);
		double distHoriz = Math.sqrt(diff.x * diff.x + diff.z * diff.z);
		double desiredYaw = Math.toDegrees(Math.atan2(diff.z, diff.x)) - 90.0;
		double desiredPitch = -Math.toDegrees(Math.atan2(diff.y, distHoriz));

		double newYaw = turnToward(self.getYaw(), (float) desiredYaw);
		double newPitch = turnToward(self.getPitch(), (float) desiredPitch);

		self.setYaw((float) newYaw);
		self.setPitch((float) MathHelper.clamp(newPitch, -90.0, 90.0));
	}

	private static double turnToward(float current, float desired) {
		double delta = MathHelper.wrapDegrees(desired - current);
		double step = delta * PULL_STRENGTH;
		step = MathHelper.clamp(step, -MAX_TURN_PER_TICK, MAX_TURN_PER_TICK);
		return current + step;
	}
}
