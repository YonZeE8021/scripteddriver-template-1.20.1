package com.dahuzhou.scripteddriver.client;

import com.dahuzhou.scripteddriver.entity.RideSkinPassengerEntity;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.util.Identifier;

/**
 * 使用玩家骨骼与皮肤（按实体同步的 UUID）渲染；不显示名称标签。
 */
public final class RideSkinPassengerRenderer extends LivingEntityRenderer<RideSkinPassengerEntity, BipedEntityModel<RideSkinPassengerEntity>> {
	public RideSkinPassengerRenderer(EntityRendererFactory.Context ctx) {
		super(ctx, new BipedEntityModel<>(ctx.getModelLoader().getModelPart(EntityModelLayers.PLAYER)), 0.5f);
	}

	@Override
	public Identifier getTexture(RideSkinPassengerEntity entity) {
		GameProfile profile = RideSkinPassengerSkinCache.get(entity.getId());
		if (profile == null) {
			profile = entity.getGameProfile();
		}
		return MinecraftClient.getInstance().getSkinProvider().loadSkin(profile);
	}

	@Override
	protected boolean hasLabel(RideSkinPassengerEntity entity) {
		return false;
	}

	@Override
	protected void scale(RideSkinPassengerEntity entity, net.minecraft.client.util.math.MatrixStack matrices, float amount) {
		matrices.scale(0.9375f, 0.9375f, 0.9375f);
	}
}
