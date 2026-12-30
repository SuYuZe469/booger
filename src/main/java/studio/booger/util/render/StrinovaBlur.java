package studio.booger.util.render;

import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import studio.booger.util.render.strinova.Framebuffer;
import studio.booger.util.render.strinova.PostProcessRenderer;
import studio.booger.util.render.strinova.Shader;
import studio.booger.util.render.strinova.ShaderHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL30C;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class StrinovaBlur {
	private static final Minecraft MC = Minecraft.getInstance();
	private static Shader kawase;
	private static Shader copy;
	private static Shader screenCopy;
	private static Shader roundedPanel;
	private static Shader roundedPanelCorners;
	private static Shader bloomMaskShader;
	private static Shader bloomCompositeShader;
	private static Framebuffer source;
	private static Framebuffer bloomMask;
	private static BlurChain bloomChain;

	private static final Map<Integer, BlurChain> chains = new LinkedHashMap<>(8, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Integer, BlurChain> eldest) {
			if (size() <= 4) return false;
			eldest.getValue().close();
			return true;
		}
	};
	private static long capturedSourceFrame = -1L;
	private static long frameId;

	private StrinovaBlur() {
	}

	private static final class BlurChain {
		private final Framebuffer ping;
		private final Framebuffer pong;
		private long cachedFrame = -1L;

		private BlurChain() {
			ping = new Framebuffer(0.5);
			pong = new Framebuffer(0.5);
		}

		private void resize() {
			ping.resize();
			pong.resize();
		}

		private void close() {
			ping.close();
			pong.close();
		}
	}

	public static void beginFrame() {
		frameId++;
	}

	public static void drawRect(GuiGraphics graphics, int radius, int x, int y, int width, int height, int overlayColor) {
		drawRect(graphics, radius, x, y, width, height, overlayColor, 1.0f);
	}

	public static void drawRect(GuiGraphics graphics, int radius, int x, int y, int width, int height, int overlayColor, float strength) {
		if (width <= 1 || height <= 1) return;
		strength = Math.max(0.0f, Math.min(1.0f, strength));
		if (strength <= 0.0f) {
			graphics.fill(x, y, x + width, y + height, overlayColor);
			return;
		}

		int mainFramebuffer = 0;
		try {
			graphics.renderDeferredElements();
			ensure();

			mainFramebuffer = mainFramebuffer();
			if (mainFramebuffer == 0) {
				graphics.fill(x, y, x + width, y + height, overlayColor);
				return;
			}

			Framebuffer pong = captureAndBlur(mainFramebuffer, radius).pong;
			bindFramebuffer(mainFramebuffer, MC.getWindow().getWidth(), MC.getWindow().getHeight());
			drawBlurredRect(x, y, width, height, strength, pong.texture);
			graphics.fill(x, y, x + width, y + height, overlayColor);
		} catch (Throwable ignored) {
			bindFramebuffer(mainFramebufferFallback(), MC.getWindow().getWidth(), MC.getWindow().getHeight());
			graphics.fill(x, y, x + width, y + height, overlayColor);
		}
	}

	public static void drawRoundedRect(GuiGraphics graphics, int blurRadius, float x, float y,
			float width, float height, float cornerRadius, int tintColor) {
		if (width <= 1.0f || height <= 1.0f) return;

		try {
			graphics.renderDeferredElements();
			ensure();
			if (roundedPanel == null) {
				roundedPanel = new Shader("passthrough.vert", "rounded_panel.frag");
			}

			int mainFramebuffer = mainFramebuffer();
			if (mainFramebuffer == 0) {
				RoundedRect.fill(graphics, x, y, width, height, cornerRadius, tintColor);
				return;
			}

			Framebuffer pong = captureAndBlur(mainFramebuffer, blurRadius).pong;
			bindFramebuffer(mainFramebuffer, MC.getWindow().getWidth(), MC.getWindow().getHeight());
			drawRoundedPanel(x, y, width, height, cornerRadius, tintColor, pong.texture);
		} catch (Throwable ignored) {
			bindFramebuffer(mainFramebufferFallback(), MC.getWindow().getWidth(), MC.getWindow().getHeight());
			RoundedRect.fill(graphics, x, y, width, height, cornerRadius, tintColor);
		}
	}

	public static void drawRoundedRectCorners(GuiGraphics graphics, int blurRadius, float x, float y,
			float width, float height, float radiusTopLeft, float radiusTopRight,
			float radiusBottomRight, float radiusBottomLeft, int overlayColor) {
		if (width <= 1.0f || height <= 1.0f) return;

		try {
			graphics.renderDeferredElements();
			ensure();
			if (roundedPanelCorners == null) {
				roundedPanelCorners = new Shader("passthrough.vert", "rounded_panel_corners.frag");
			}

			int mainFramebuffer = mainFramebuffer();
			if (mainFramebuffer == 0) {
				RoundedRect.fill(graphics, x, y, width, height, radiusTopLeft, overlayColor);
				return;
			}

			Framebuffer pong = captureAndBlur(mainFramebuffer, blurRadius).pong;
			bindFramebuffer(mainFramebuffer, MC.getWindow().getWidth(), MC.getWindow().getHeight());
			drawRoundedPanelCorners(x, y, width, height,
					radiusTopLeft, radiusTopRight, radiusBottomRight, radiusBottomLeft,
					overlayColor, pong.texture);
		} catch (Throwable ignored) {
			bindFramebuffer(mainFramebufferFallback(), MC.getWindow().getWidth(), MC.getWindow().getHeight());
			RoundedRect.fill(graphics, x, y, width, height, radiusTopLeft, overlayColor);
		}
	}

	public static void drawBloom(GuiGraphics graphics, int blurRadius, int argb, List<BloomRect> rects) {
		if (rects == null || rects.isEmpty() || (argb >>> 24) == 0) return;

		try {
			graphics.renderDeferredElements();
			ensure();
			ensureBloom();

			Window window = MC.getWindow();
			int halfWidth = Math.max(1, window.getWidth() / 2);
			int halfHeight = Math.max(1, window.getHeight() / 2);
			if (bloomMask.width != halfWidth || bloomMask.height != halfHeight) {
				bloomMask.resize();
				bloomChain.resize();
			}

			bloomMask.bind();
			bloomMask.setViewport();
			GlStateManager._disableDepthTest();
			GlStateManager._disableBlend();
			GL11C.glClearColor(0.0f, 0.0f, 0.0f, 0.0f);
			GL11C.glClear(GL11C.GL_COLOR_BUFFER_BIT);

			float scaleX = bloomMask.width / (float) window.getGuiScaledWidth();
			float scaleY = bloomMask.height / (float) window.getGuiScaledHeight();
			bloomMaskShader.bind();
			for (BloomRect rect : rects) {
				float fx = rect.x() * scaleX;
				float fy = rect.y() * scaleY;
				float fw = rect.width() * scaleX;
				float fh = rect.height() * scaleY;
				float maxRadius = Math.min(rect.width(), rect.height()) * 0.5f;

				bloomMaskShader.set("uCenter", fx + fw * 0.5f, bloomMask.height - (fy + fh * 0.5f));
				bloomMaskShader.set("uHalfSize", fw * 0.5f, fh * 0.5f);
				bloomMaskShader.set("uRadii",
						Math.max(0.0f, Math.min(rect.radiusTopRight(), maxRadius)) * scaleX,
						Math.max(0.0f, Math.min(rect.radiusBottomRight(), maxRadius)) * scaleX,
						Math.max(0.0f, Math.min(rect.radiusTopLeft(), maxRadius)) * scaleX,
						Math.max(0.0f, Math.min(rect.radiusBottomLeft(), maxRadius)) * scaleX);
				PostProcessRenderer.renderRect(fx, fy, fw, fh, bloomMask.width, bloomMask.height);
			}
			GlStateManager._glUseProgram(0);

			int iterations = Math.max(2, Math.min(6, blurRadius / 3));
			renderKawase(bloomChain.pong, bloomMask.texture, bloomMask.width, bloomMask.height, 1.0f);
			for (int i = 0; i < iterations; i++) {
				float offset = i + 1.5f;
				renderKawase(bloomChain.ping, bloomChain.pong.texture, bloomChain.pong.width, bloomChain.pong.height, offset);
				renderKawase(bloomChain.pong, bloomChain.ping.texture, bloomChain.ping.width, bloomChain.ping.height, offset);
			}
			renderKawase(bloomChain.pong, bloomChain.ping.texture, bloomChain.ping.width, bloomChain.ping.height, 1.0f);
			GlStateManager._glUseProgram(0);

			bindFramebuffer(mainFramebuffer(), window.getWidth(), window.getHeight());
			GlStateManager._disableDepthTest();
			GlStateManager._enableBlend();
			GlStateManager._blendFuncSeparate(
					GL11C.GL_ONE,
					GL11C.GL_ONE_MINUS_SRC_ALPHA,
					GL11C.GL_ONE,
					GL11C.GL_ONE_MINUS_SRC_ALPHA
			);
			bloomCompositeShader.bind();
			ShaderHelper.bindTexture(bloomChain.pong.texture, 0);
			ShaderHelper.bindTexture(bloomMask.texture, 1);
			bloomCompositeShader.set("uTexture", 0);
			bloomCompositeShader.set("uOcclusion", 1);
			bloomCompositeShader.set("uColor",
					((argb >> 16) & 0xFF) / 255.0,
					((argb >> 8) & 0xFF) / 255.0,
					(argb & 0xFF) / 255.0,
					((argb >>> 24) & 0xFF) / 255.0);
			PostProcessRenderer.beginRender();
			PostProcessRenderer.render();
			PostProcessRenderer.endRender();
			GlStateManager._glUseProgram(0);
			GlStateManager._enableBlend();
			GlStateManager._blendFuncSeparate(
					GL11C.GL_SRC_ALPHA,
					GL11C.GL_ONE_MINUS_SRC_ALPHA,
					GL11C.GL_ONE,
					GL11C.GL_ONE_MINUS_SRC_ALPHA
			);
		} catch (Throwable ignored) {
			bindFramebuffer(mainFramebufferFallback(), MC.getWindow().getWidth(), MC.getWindow().getHeight());
		}
	}

	public record BloomRect(float x, float y, float width, float height,
			float radiusTopLeft, float radiusTopRight, float radiusBottomRight, float radiusBottomLeft) {
	}

	private static void ensureBloom() {
		if (bloomMaskShader != null) return;
		bloomMaskShader = new Shader("passthrough.vert", "bloom_mask.frag");
		bloomCompositeShader = new Shader("passthrough.vert", "bloom_composite.frag");
		bloomMask = new Framebuffer(0.5);
		bloomChain = new BlurChain();
	}

	private static void drawRoundedPanel(float x, float y, float width, float height,
			float cornerRadius, int tintColor, int blurTexture) {
		Window window = MC.getWindow();
		float scaleX = window.getWidth() / (float) window.getGuiScaledWidth();
		float scaleY = window.getHeight() / (float) window.getGuiScaledHeight();

		float fx = x * scaleX;
		float fy = y * scaleY;
		float fw = width * scaleX;
		float fh = height * scaleY;
		float clamped = Math.max(0.0f, Math.min(cornerRadius, Math.min(width, height) * 0.5f));

		GlStateManager._disableDepthTest();
		GlStateManager._enableBlend();
		GlStateManager._blendFuncSeparate(
			GL11C.GL_SRC_ALPHA,
			GL11C.GL_ONE_MINUS_SRC_ALPHA,
			GL11C.GL_ONE,
			GL11C.GL_ONE_MINUS_SRC_ALPHA
		);

		roundedPanel.bind();
		ShaderHelper.bindTexture(blurTexture, 0);
		roundedPanel.set("uTexture", 0);

		roundedPanel.set("uCenter", fx + fw * 0.5f, window.getHeight() - (fy + fh * 0.5f));
		roundedPanel.set("uHalfSize", fw * 0.5f, fh * 0.5f);
		roundedPanel.set("uRadius", clamped * scaleX);
		roundedPanel.set("uTint",
			((tintColor >> 16) & 0xFF) / 255.0,
			((tintColor >> 8) & 0xFF) / 255.0,
			(tintColor & 0xFF) / 255.0,
			((tintColor >>> 24) & 0xFF) / 255.0);

		PostProcessRenderer.renderRect(fx, fy, fw, fh, window.getWidth(), window.getHeight());
		GlStateManager._glUseProgram(0);
		GlStateManager._enableBlend();
	}

	private static void drawRoundedPanelCorners(float x, float y, float width, float height,
			float radiusTopLeft, float radiusTopRight, float radiusBottomRight, float radiusBottomLeft,
			int tintColor, int blurTexture) {
		Window window = MC.getWindow();
		float scaleX = window.getWidth() / (float) window.getGuiScaledWidth();
		float scaleY = window.getHeight() / (float) window.getGuiScaledHeight();

		float fx = x * scaleX;
		float fy = y * scaleY;
		float fw = width * scaleX;
		float fh = height * scaleY;
		float maxRadius = Math.min(width, height) * 0.5f;

		GlStateManager._disableDepthTest();
		GlStateManager._enableBlend();
		GlStateManager._blendFuncSeparate(
			GL11C.GL_SRC_ALPHA,
			GL11C.GL_ONE_MINUS_SRC_ALPHA,
			GL11C.GL_ONE,
			GL11C.GL_ONE_MINUS_SRC_ALPHA
		);

		roundedPanelCorners.bind();
		ShaderHelper.bindTexture(blurTexture, 0);
		roundedPanelCorners.set("uTexture", 0);

		roundedPanelCorners.set("uCenter", fx + fw * 0.5f, window.getHeight() - (fy + fh * 0.5f));
		roundedPanelCorners.set("uHalfSize", fw * 0.5f, fh * 0.5f);

		roundedPanelCorners.set("uRadii",
			Math.max(0.0f, Math.min(radiusTopRight, maxRadius)) * scaleX,
			Math.max(0.0f, Math.min(radiusBottomRight, maxRadius)) * scaleX,
			Math.max(0.0f, Math.min(radiusTopLeft, maxRadius)) * scaleX,
			Math.max(0.0f, Math.min(radiusBottomLeft, maxRadius)) * scaleX);
		roundedPanelCorners.set("uTint",
			((tintColor >> 16) & 0xFF) / 255.0,
			((tintColor >> 8) & 0xFF) / 255.0,
			(tintColor & 0xFF) / 255.0,
			((tintColor >>> 24) & 0xFF) / 255.0);

		PostProcessRenderer.renderRect(fx, fy, fw, fh, window.getWidth(), window.getHeight());
		GlStateManager._glUseProgram(0);
		GlStateManager._enableBlend();
	}

	public static void onResize() {
		if (source != null) source.resize();
		for (BlurChain chain : chains.values()) chain.resize();
		if (bloomMask != null) bloomMask.resize();
		if (bloomChain != null) bloomChain.resize();
		capturedSourceFrame = -1L;
	}

	private static void ensure() {
		if (kawase != null) return;
		kawase = new Shader("passthrough.vert", "kawase_blur.frag");
		copy = new Shader("passthrough.vert", "passthrough.frag");
		screenCopy = new Shader("passthrough.vert", "screen_passthrough.frag");
		source = new Framebuffer(1.0);
	}

	private static BlurChain captureAndBlur(int mainFramebuffer, int radius) {
		Window window = MC.getWindow();
		if (source.width != window.getWidth() || source.height != window.getHeight()) source.resize();

		if (capturedSourceFrame != frameId) {
			capturedSourceFrame = frameId;
			int mainTexture = mainTexture();

			if (mainTexture > 0) {
				copyTexture(mainTexture, source);
			} else {
				blitFramebuffer(mainFramebuffer, source);
			}
		}

		BlurChain chain = chains.computeIfAbsent(radius, ignored -> new BlurChain());
		if (chain.cachedFrame == frameId) return chain;
		chain.cachedFrame = frameId;

		if (chain.ping.width != Math.max(1, window.getWidth() / 2) || chain.ping.height != Math.max(1, window.getHeight() / 2)) {
			chain.resize();
		}

		int iterations = Math.max(2, Math.min(6, radius / 3));
		renderKawase(chain.pong, source.texture, source.width, source.height, 1.0f);
		for (int i = 0; i < iterations; i++) {
			float offset = i + 1.5f;
			renderKawase(chain.ping, chain.pong.texture, chain.pong.width, chain.pong.height, offset);
			renderKawase(chain.pong, chain.ping.texture, chain.ping.width, chain.ping.height, offset);
		}
		renderKawase(chain.pong, chain.ping.texture, chain.ping.width, chain.ping.height, 1.0f);
		GlStateManager._glUseProgram(0);
		return chain;
	}

	private static void copyTexture(int texture, Framebuffer target) {
		target.bind();
		target.setViewport();
		GlStateManager._disableDepthTest();
		GlStateManager._disableBlend();
		copy.bind();
		ShaderHelper.bindTexture(texture, 0);
		copy.set("uTexture", 0);
		PostProcessRenderer.beginRender();
		PostProcessRenderer.render();
		PostProcessRenderer.endRender();
		GlStateManager._glUseProgram(0);
	}

	private static void renderKawase(Framebuffer target, int texture, int textureWidth, int textureHeight, float offset) {
		target.bind();
		target.setViewport();
		GlStateManager._disableDepthTest();
		GlStateManager._disableBlend();
		kawase.bind();
		ShaderHelper.bindTexture(texture, 0);
		kawase.set("uTexture", 0);
		kawase.set("texelSize", 1.0 / textureWidth, 1.0 / textureHeight);
		kawase.set("offset", offset);
		PostProcessRenderer.beginRender();
		PostProcessRenderer.render();
		PostProcessRenderer.endRender();
	}

	private static void drawBlurredRect(int x, int y, int width, int height, float strength, int blurTexture) {
		Window window = MC.getWindow();
		float scaleX = window.getWidth() / (float) window.getGuiScaledWidth();
		float scaleY = window.getHeight() / (float) window.getGuiScaledHeight();

		GlStateManager._disableDepthTest();
		screenCopy.bind();
		ShaderHelper.bindTexture(blurTexture, 0);
		screenCopy.set("uTexture", 0);

		boolean partialStrength = strength < 0.999f;
		if (partialStrength) {
			GlStateManager._enableBlend();
			GL14C.glBlendColor(0.0f, 0.0f, 0.0f, strength);
			GlStateManager._blendFuncSeparate(
				GL14C.GL_CONSTANT_ALPHA,
				GL14C.GL_ONE_MINUS_CONSTANT_ALPHA,
				GL11C.GL_ZERO,
				GL11C.GL_ONE
			);
		} else {

			GlStateManager._disableBlend();
		}
		PostProcessRenderer.renderRect(x * scaleX, y * scaleY, width * scaleX, height * scaleY, window.getWidth(), window.getHeight());
		GlStateManager._glUseProgram(0);
		if (partialStrength) {
			GlStateManager._blendFuncSeparate(
				GL11C.GL_SRC_ALPHA,
				GL11C.GL_ONE_MINUS_SRC_ALPHA,
				GL11C.GL_ONE,
				GL11C.GL_ZERO
			);
			GL14C.glBlendColor(0.0f, 0.0f, 0.0f, 0.0f);
		}
		GlStateManager._enableBlend();
	}

	private static void blitFramebuffer(int sourceFramebuffer, Framebuffer target) {
		int oldRead = GL30C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
		int oldDraw = GL30C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
		GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, sourceFramebuffer);
		GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, target.id());
		GL30C.glReadBuffer(GL30C.GL_COLOR_ATTACHMENT0);
		GL30C.glDrawBuffer(GL30C.GL_COLOR_ATTACHMENT0);
		GL30C.glBlitFramebuffer(
			0, 0, MC.getWindow().getWidth(), MC.getWindow().getHeight(),
			0, 0, target.width, target.height,
			GL11C.GL_COLOR_BUFFER_BIT,
			GL11C.GL_LINEAR
		);
		GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, oldRead);
		GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, oldDraw);
	}

	private static int mainFramebuffer() {
		if (MC.getMainRenderTarget().getColorTexture() instanceof GlTexture texture) {
			return texture.getFbo(((GlDevice) RenderSystem.getDevice()).directStateAccess(), null);
		}
		return 0;
	}

	private static int mainTexture() {
		if (MC.getMainRenderTarget().getColorTexture() instanceof GlTexture texture) {
			int id = texture.glId();
			return GL11C.glIsTexture(id) ? id : 0;
		}
		return 0;
	}

	private static int mainFramebufferFallback() {
		try {
			return mainFramebuffer();
		} catch (Throwable ignored) {
			return 0;
		}
	}

	private static void bindFramebuffer(int framebuffer, int width, int height) {
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
		GlStateManager._viewport(0, 0, width, height);
		GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
	}

}
