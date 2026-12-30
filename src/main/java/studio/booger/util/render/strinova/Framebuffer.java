package studio.booger.util.render.strinova;

import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.Minecraft;

import static org.lwjgl.opengl.GL11C.GL_LINEAR;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_MAG_FILTER;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_MIN_FILTER;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_WRAP_S;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_WRAP_T;
import static org.lwjgl.opengl.GL12C.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL30C.GL_COLOR_ATTACHMENT0;
import static org.lwjgl.opengl.GL30C.GL_FRAMEBUFFER;

public class Framebuffer {
	private int id = -1;
	private GpuTexture gpuTexture;
	public int texture = -1;
	public double sizeMulti;
	public int width;
	public int height;

	public Framebuffer(double sizeMulti) {
		this.sizeMulti = sizeMulti;
		init();
	}

	private void init() {
		Window window = Minecraft.getInstance().getWindow();
		width = Math.max(1, (int) (window.getWidth() * sizeMulti));
		height = Math.max(1, (int) (window.getHeight() * sizeMulti));
		int usage = GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_COPY_DST;
		gpuTexture = RenderSystem.getDevice().createTexture(
			() -> "onyx blur framebuffer",
			usage,
			TextureFormat.RGBA8,
			width,
			height,
			1,
			1
		);
		if (!(gpuTexture instanceof GlTexture glTexture)) {
			throw new IllegalStateException("Blur framebuffer requires OpenGL texture backend");
		}

		texture = glTexture.glId();
		id = glTexture.getFbo(((GlDevice) RenderSystem.getDevice()).directStateAccess(), null);
		GlStateManager._glBindFramebuffer(GL_FRAMEBUFFER, id);
		GlStateManager._bindTexture(texture);
		GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
		GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
		GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
		GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);

		org.lwjgl.opengl.GL11C.glDrawBuffer(GL_COLOR_ATTACHMENT0);
		org.lwjgl.opengl.GL11C.glReadBuffer(GL_COLOR_ATTACHMENT0);
		unbind();
	}

	public void bind() {
		GlStateManager._glBindFramebuffer(GL_FRAMEBUFFER, id);
		org.lwjgl.opengl.GL11C.glDrawBuffer(GL_COLOR_ATTACHMENT0);
	}

	public int id() {
		return id;
	}

	public void setViewport() {
		GlStateManager._viewport(0, 0, width, height);
	}

	public void unbind() {
		GlStateManager._glBindFramebuffer(GL_FRAMEBUFFER, GlStateManager.getFrameBuffer(GL_FRAMEBUFFER));
	}

	public void resize() {
		if (gpuTexture != null) gpuTexture.close();
		gpuTexture = null;
		id = -1;
		texture = -1;
		init();
	}

	public void close() {
		if (gpuTexture != null) gpuTexture.close();
		gpuTexture = null;
		id = -1;
		texture = -1;
		width = 0;
		height = 0;
	}
}
