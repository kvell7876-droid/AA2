package com.assetsadditions.geckolib.layer;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.util.RenderUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;

/**
 * The bone debug mode ({@code debugBones} in the config): draws the three axes of a bone at its pivot, red = +X, green = +Y, blue = +Z of the model
 * (the directions of the Blockbench axes), in front of everything so they can be seen through the armor
 */
public final class DebugGizmos extends RenderType {
	private static final float LENGTH = 0.25f;

	/** Lines that ignore depth, so a pivot buried inside the armor can be seen */
	private static final RenderType LINES = RenderType.create("assets_additions_gizmo", DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 1536, false, false,
			RenderType.CompositeState.builder()
					.setShaderState(RENDERTYPE_LINES_SHADER)
					.setLineState(new LineStateShard(OptionalDouble.of(3.0)))
					.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
					.setWriteMaskState(COLOR_WRITE)
					.setCullState(NO_CULL)
					.setDepthTestState(NO_DEPTH_TEST)
					.createCompositeState(false));

	private DebugGizmos() {
		super("assets_additions_gizmo_dummy", DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 256, false, false, () -> {}, () -> {});
	}

	/** Whether the bone is really drawn: neither it nor a parent is hidden, and no parent hides its children */
	public static boolean visible(GeoBone bone) {
		if (bone.isHidden())
			return false;

		for (GeoBone parent = bone.getParent(); parent != null; parent = parent.getParent()) {
			if (parent.isHidden() || parent.isHidingChildren())
				return false;
		}

		return true;
	}

	/**
	 * Draws the axes of the bone. {@code poseStack} is the one of the armor renderer, before its own model transformation, which is repeated here
	 * together with the transformation of every parent bone
	 */
	public static void draw(PoseStack poseStack, MultiBufferSource buffers, GeoBone bone) {
		final List<GeoBone> chain = new ArrayList<>();

		for (GeoBone parent = bone.getParent(); parent != null; parent = parent.getParent())
			chain.add(0, parent);

		poseStack.pushPose();
		poseStack.translate(0, 24 / 16f, 0);
		poseStack.scale(-1, -1, 1);

		for (GeoBone parent : chain)
			RenderUtil.prepMatrixForBone(poseStack, parent);

		RenderUtil.translateMatrixToBone(poseStack, bone);
		RenderUtil.translateToPivotPoint(poseStack, bone);
		RenderUtil.rotateMatrixAroundBone(poseStack, bone);

		final VertexConsumer consumer = buffers.getBuffer(LINES);
		final PoseStack.Pose pose = poseStack.last();

		axis(consumer, pose, LENGTH, 0, 0, 255, 60, 60);
		axis(consumer, pose, 0, LENGTH, 0, 60, 255, 60);
		axis(consumer, pose, 0, 0, LENGTH, 70, 110, 255);

		poseStack.popPose();
	}

	private static void axis(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, int r, int g, int b) {
		final Matrix4f matrix = pose.pose();
		final float length = (float)Math.sqrt(x * x + y * y + z * z);

		consumer.addVertex(matrix, 0, 0, 0).setColor(r, g, b, 255).setNormal(pose, x / length, y / length, z / length);
		consumer.addVertex(matrix, x, y, z).setColor(r, g, b, 255).setNormal(pose, x / length, y / length, z / length);
	}
}
